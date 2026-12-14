package com.assignment.chamnongdai.service;

import com.assignment.chamnongdai.repository.Store;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDate;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class BankService {
    private final Store db;
    private final WeddingService weddings;
    private final com.assignment.chamnongdai.security.Access access;
    public BankService(Store db,WeddingService weddings,com.assignment.chamnongdai.security.Access access){this.access=access;this.db=db;this.weddings=weddings;}

    public long register(long event,long actor,String bank,String account,String currency){
        weddings.state(weddings.lock(event,actor,"OWNER"),"DRAFT","PREPARING","READY","ACTIVE","RECONCILING");
        bank=Rules.text(bank,80).replaceAll("\\s+"," ");
        account=normalizeIdentifier(account);
        String scope=accountScope(bank,account);
        long id=db.insert("""
                INSERT INTO receiving_account(event_id,bank_name,account_suffix,scope_key,currency,created_by)
                VALUES(?,?,?,?,?,?)
                """,event,bank,account.substring(account.length()-4),scope,Rules.choice(currency,"USD","KHR"),actor);
        weddings.auditTarget(event,actor,"RECEIVING_ACCOUNT_CREATED",Long.toString(id),"RECEIVING_ACCOUNT",id);
        return id;
    }

    public record Reconciliation(java.util.List<WorkbookExport.Sheet> sheets,int rowCount) {}
    @Transactional(readOnly=true,isolation=org.springframework.transaction.annotation.Isolation.REPEATABLE_READ)
    public Reconciliation reconciliation(long event,long actor){
        access.require(event,actor,"OWNER","MANAGER","FINANCE");access.permission(event,actor,"report.export");
        var payments=db.rows("""
            SELECT p.id,p.gift_id,p.method,p.currency,p.amount,p.status,a.bank_name,a.account_suffix,CASE WHEN length(p.reference)>4 THEN right(p.reference,4) ELSE '' END AS reference_suffix,
                b.id AS statement_id,b.amount AS statement_amount,b.currency AS statement_currency,
                CASE WHEN p.statement_line_id IS NOT NULL THEN 'MATCHED'
                     WHEN b.id IS NULL THEN 'NO_STATEMENT'
                     WHEN b.currency<>p.currency OR b.amount<>p.amount THEN 'DISCREPANCY'
                     WHEN p.status='PENDING' THEN 'AWAITING_REVIEW' ELSE 'UNMATCHED' END AS reconciliation,
                u.display_name AS reviewer,p.decided_at
            FROM payment p LEFT JOIN receiving_account a ON a.id=p.receiving_account_id
            LEFT JOIN bank_statement_line b ON b.account_id=a.id AND lower(b.reference)=lower(p.reference)
            LEFT JOIN app_user u ON u.id=p.verified_by WHERE p.event_id=? AND p.method<>'CASH' ORDER BY p.id
            """,event);
        var statements=db.rows("""
            SELECT b.id,b.transaction_date,a.bank_name,a.account_suffix,CASE WHEN length(b.reference)>4 THEN right(b.reference,4) ELSE '' END AS reference_suffix,b.amount,b.currency,
                p.id AS payment_id,p.status AS payment_status,p.amount AS payment_amount,u.display_name AS reviewer,
                CASE WHEN p.statement_line_id=b.id THEN 'MATCHED' WHEN p.id IS NULL THEN 'NO_PAYMENT'
                     WHEN p.currency<>b.currency OR p.amount<>b.amount THEN 'DISCREPANCY'
                     WHEN p.status='PENDING' THEN 'AWAITING_REVIEW' ELSE 'UNMATCHED' END AS reconciliation
            FROM bank_statement_line b JOIN receiving_account a ON a.id=b.account_id
            LEFT JOIN LATERAL (SELECT pp.* FROM payment pp WHERE pp.event_id=b.event_id
                AND pp.receiving_account_id=b.account_id AND lower(pp.reference)=lower(b.reference)
                ORDER BY (pp.statement_line_id=b.id) DESC NULLS LAST,(pp.status='PENDING') DESC,pp.id DESC LIMIT 1) p ON true
            LEFT JOIN app_user u ON u.id=p.verified_by WHERE b.event_id=? ORDER BY b.transaction_date,b.id
            """,event);
        return new Reconciliation(java.util.List.of(sheet("Payments",payments,"id,gift_id,method,currency,amount,status,bank_name,account_suffix,reference_suffix,statement_id,statement_amount,statement_currency,reconciliation,reviewer,decided_at"),
                sheet("Statement lines",statements,"id,transaction_date,bank_name,account_suffix,reference_suffix,amount,currency,payment_id,payment_status,payment_amount,reviewer,reconciliation")),payments.size()+statements.size());
    }

    private static WorkbookExport.Sheet sheet(String name,java.util.List<Map<String,Object>> rows,String columns){
        var keys=java.util.List.of(columns.split(","));
        var values=rows.stream().map(row->keys.stream().map(key->{
            Object value=row.get(key);
            if(value==null)return (Object)"";
            return key.endsWith("_suffix")?"••••"+value:value;
        }).toList()).toList();
        return new WorkbookExport.Sheet(name,keys,values);
    }

    static String normalizeIdentifier(String account){
        String normalized=Rules.text(account,80).replaceAll("[ -]","").toUpperCase(Locale.ROOT);
        if(!normalized.matches("[A-Z0-9]{4,40}")) throw new IllegalArgumentException("Enter a valid bank account identifier.");
        return normalized;
    }
    static String accountScope(String bank,String normalized){
        try {return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                .digest((bank.toUpperCase(Locale.ROOT)+"\n"+normalized).getBytes(StandardCharsets.UTF_8)));}
        catch(NoSuchAlgorithmException unavailable){throw new IllegalStateException(unavailable);}
    }
    public void verifyAccount(long event,long actor,long id){
        weddings.state(weddings.lock(event,actor,"MANAGER","FINANCE"),"DRAFT","PREPARING","READY","ACTIVE","RECONCILING");
        if(db.update("""
                UPDATE receiving_account SET verified_by=?,verified_at=now() WHERE event_id=? AND id=?
                AND active AND verified_by IS NULL AND created_by<>?
                """,actor,event,id,actor)!=1)throw new IllegalArgumentException("Choose an unverified account created by another team member.");
        weddings.auditTarget(event,actor,"RECEIVING_ACCOUNT_VERIFIED",Long.toString(id),"RECEIVING_ACCOUNT",id);
    }

    public void disable(long event,long actor,long id){
        weddings.state(weddings.lock(event,actor,"OWNER"),"DRAFT","PREPARING","READY","ACTIVE","RECONCILING");
        if(db.exists("SELECT id FROM payment WHERE event_id=? AND receiving_account_id=? AND status='PENDING'",event,id))
            throw new IllegalArgumentException("Resolve pending payments before disabling this account.");
        if(db.update("UPDATE receiving_account SET active=false WHERE event_id=? AND id=? AND active",event,id)!=1)
            throw new IllegalArgumentException("Receiving account unavailable.");
        weddings.auditTarget(event,actor,"RECEIVING_ACCOUNT_DISABLED",Long.toString(id),"RECEIVING_ACCOUNT",id);
    }

    Map<String,Object> destination(long event,Long requested,String currency){
        String sql="SELECT id,scope_key FROM receiving_account WHERE event_id=? AND active AND verified_by IS NOT NULL AND currency=?";
        var rows=requested==null?db.rows(sql,event,currency):db.rows(sql+" AND id=?",event,currency,requested);
        if(rows.size()!=1)throw new IllegalArgumentException("Choose a verified "+currency+" receiving account. Owners can configure accounts from Reports.");
        return rows.getFirst();
    }

    public long statement(long event,long actor,long id,String reference,String amount,LocalDate date){
        weddings.state(weddings.lock(event,actor,"OWNER","MANAGER","FINANCE"),"ACTIVE","RECONCILING");
        var a=db.one("SELECT currency FROM receiving_account WHERE event_id=? AND id=? AND active AND verified_by IS NOT NULL",event,id);
        String currency=(String)a.get("currency");
        if(date==null || date.isAfter(LocalDate.now(java.time.ZoneId.of("Asia/Phnom_Penh"))))throw new IllegalArgumentException("Choose the actual statement date.");
        long line=db.insert("""
                INSERT INTO bank_statement_line(event_id,account_id,reference,amount,currency,transaction_date,entered_by)
                VALUES(?,?,?,?,?,?,?)
                """,event,id,Rules.text(reference,160),Rules.money(amount,currency,true),currency,date,actor);
        weddings.auditTarget(event,actor,"BANK_STATEMENT_ENTERED",Long.toString(line),"BANK_STATEMENT",line);return line;
    }
}
