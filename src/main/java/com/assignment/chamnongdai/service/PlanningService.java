package com.assignment.chamnongdai.service;

import com.assignment.chamnongdai.repository.Store;
import com.assignment.chamnongdai.security.Access;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class PlanningService {
    private final Store db;
    private final WeddingService weddings;
    private final Access access;
    private final PlanningReviews reviews;
    public PlanningService(Store db,WeddingService weddings,Access access,PlanningReviews reviews) {
        this.db=db; this.weddings=weddings; this.access=access; this.reviews=reviews;
    }
    public static final List<String> CATEGORIES=List.of("Venue","Catering","Decoration","Clothing","Makeup","Media","Music","Invitations","Transport","Other");
    public record Vendor(String name,String category,String contact,String address,String notes) {}
    public record Allocation(String category,String amount,String currency,String reason,LocalDate effectiveFrom,LocalDate effectiveUntil) {}
    public record Expense(Long vendor,String category,String description,String currency,String amount,LocalDate due,String invoice,String intent,LocalDate date) {}
    public record Payment(long expense,String amount,String method,String reference,Long fundingAccount) {}
    public record Task(String title,String details,long assignee,LocalDate due,String priority,Long prerequisite,Long milestone,LocalDate start) {}
    public record Quote(long vendor,String scope,String currency,String amount,LocalDate validUntil,String terms) {}

    private void lock(long event,long actor,String...roles) {
        existing(event,actor,roles);
        PlanEntitlements.event(db,event,"planning");
    }
    private void existing(long event,long actor,String...roles) {
        weddings.state(weddings.lock(event,actor,roles),"DRAFT","PREPARING","READY","ACTIVE");
    }
    private String category(long event,String input) {
        if(!CATEGORIES.contains(input) && !db.exists("SELECT name FROM planning_category WHERE event_id=? AND name=?",event,input)) throw new IllegalArgumentException("Unknown planning category");
        return input;
    }
    private void notice(long event,long recipient,String message,String key) {
        db.update("""
            INSERT INTO user_notice(recipient,event_id,message,source_key) VALUES(?,?,?,?)
            ON CONFLICT(recipient,source_key) DO NOTHING
            """,recipient,event,message,key);
    }

    public Map<String,Object> finances(long event,long actor) {
        access.require(event,actor,"OWNER","MANAGER","FINANCE");
        Map<String,Object> model=new HashMap<>();
        model.put("event",db.one("SELECT * FROM wedding WHERE id=?",event));
        var categories=new ArrayList<>(CATEGORIES);
        db.rows("SELECT name FROM planning_category WHERE event_id=? ORDER BY name",event).forEach(r->categories.add((String)r.get("name")));
        model.put("categories",categories);
        model.put("reusableVendors",db.rows("""
            SELECT v.id,v.name,w.name AS event_name FROM plan_vendor v JOIN wedding w ON w.id=v.event_id
            JOIN wedding target ON target.workspace_id=w.workspace_id AND target.id<>w.id AND target.id=?
            WHERE (w.owner_id=? OR EXISTS(SELECT 1 FROM event_member m WHERE m.event_id=w.id AND m.user_id=? AND m.role IN ('MANAGER','FINANCE')))
              AND NOT EXISTS(SELECT 1 FROM plan_vendor used WHERE used.event_id=target.id AND used.source_vendor=v.id)
            ORDER BY v.name,w.name,v.id
            """,event,actor,actor));
        model.put("deliverables",db.rows("""
            SELECT d.* FROM contract_deliverable d JOIN vendor_quote q ON q.id=d.quote_id
            WHERE q.event_id=? ORDER BY d.due_date,d.id
            """,event).stream().collect(java.util.stream.Collectors.groupingBy(r->r.get("quote_id"))));
        model.put("vendors",db.rows("SELECT * FROM plan_vendor WHERE event_id=? ORDER BY name,id",event));
        model.put("budgets",db.rows("SELECT * FROM budget_allocation WHERE event_id=? ORDER BY id DESC",event));
        model.put("expenses",db.rows("""
            SELECT e.*,v.name AS vendor_name,coalesce(p.paid,0) AS paid,
                CASE WHEN e.status='APPROVED' AND p.paid=e.amount THEN 'PAID'
                     WHEN e.status='APPROVED' AND p.paid>0 THEN 'PARTIALLY_PAID' ELSE e.status END AS display_status FROM plan_expense e
            LEFT JOIN plan_vendor v ON v.id=e.vendor_id
            LEFT JOIN (SELECT expense_id,sum(amount) AS paid FROM expense_net_payment WHERE event_id=? GROUP BY expense_id) p ON p.expense_id=e.id
            WHERE e.event_id=? ORDER BY e.due_date NULLS LAST,e.id DESC
            """,event,event));
        model.put("summary",summary(event));
        model.put("net",net(event));
        model.put("postings",db.rows("SELECT * FROM expense_net_payment WHERE event_id=? ORDER BY posted_at DESC,expense_id",event));
        model.put("quotes",db.rows("""
            SELECT q.*,v.name FROM vendor_quote q JOIN plan_vendor v ON v.id=q.vendor_id WHERE q.event_id=? ORDER BY v.category,q.valid_until,q.id
            """,event));
        model.put("fundingAccounts",db.rows("SELECT id,name,usd,khr FROM custody_balance WHERE event_id=? AND custodian_id=? ORDER BY name",event,actor));
        model.put("actor",actor);
        model.putAll(reviews.view(event,actor));
        return model;
    }
    private List<Map<String,Object>> summary(long event) {
        return db.rows("""
            SELECT category,currency,sum(planned) AS planned,sum(committed) AS committed,sum(paid) AS paid,
                   sum(planned)-sum(committed) AS available,round(100*sum(committed)/nullif(sum(planned),0),1) AS utilization FROM (
                SELECT category,currency,amount AS planned,0 AS committed,0 AS paid FROM
                (SELECT DISTINCT ON(category,currency) * FROM budget_allocation WHERE event_id=? AND status='APPROVED'
                    AND (effective_from IS NULL OR effective_from<=(now() AT TIME ZONE 'Asia/Phnom_Penh')::date)
                    AND (effective_until IS NULL OR effective_until>=(now() AT TIME ZONE 'Asia/Phnom_Penh')::date)
                 ORDER BY category,currency,id DESC) approved
                UNION ALL SELECT category,currency,0,amount,0 FROM plan_expense WHERE event_id=? AND status='APPROVED'
                UNION ALL SELECT e.category,e.currency,0,0,p.amount FROM expense_net_payment p JOIN plan_expense e ON e.id=p.expense_id WHERE p.event_id=?
            ) t GROUP BY category,currency ORDER BY category,currency
            """,event,event,event);
    }
    private List<Map<String,Object>> net(long event) {
        return db.rows("""
            SELECT amounts.currency,sum(gifts) AS gifts,sum(paid) AS paid,sum(gifts)-sum(paid) AS net FROM (
                SELECT currency,sum(amount) AS gifts,0 AS paid FROM ledger_entry WHERE event_id=? GROUP BY currency
                UNION ALL SELECT e.currency,0,sum(p.amount) FROM expense_net_payment p JOIN plan_expense e ON e.id=p.expense_id
                    WHERE p.event_id=? GROUP BY e.currency
            ) amounts GROUP BY amounts.currency ORDER BY amounts.currency
            """,event,event);
    }
    @Transactional(rollbackFor=java.io.IOException.class)
    public byte[] budgetWorkbook(long event,long actor) throws java.io.IOException {
        byte[] bytes=WorkbookExport.bytes(planningReport(event,actor));
        access.require(event,actor,"OWNER","MANAGER","FINANCE");
        return bytes;
    }
    @Transactional(rollbackFor=java.io.IOException.class)
    public byte[] expenseWorkbook(long event,long actor,String status,String category,Long vendor,LocalDate start,LocalDate end) throws java.io.IOException {
        var report=expenseReport(event,actor,status,category,vendor,start,end);
        byte[] bytes=WorkbookExport.bytes(List.of(
            new WorkbookExport.Sheet("Expenses",List.of("ID","Description","Category","Vendor",
                "Status","Due","Currency","Amount","Paid","Outstanding","Expense date","Recorded KHR per USD","Paid USD estimate"),report.rows()),
            new WorkbookExport.Sheet("Totals",List.of("Currency","Original amount","Paid","Outstanding","Paid USD estimate (known rates)","Paid lines without rate"),report.totals())));
        weddings.audit(event,actor,PlanEntitlements.exportAction(db,event,"planning","EXPENSES"),ExportAudit.detail("EXPENSES","XLSX",report.rows().size()+report.totals().size(),new ExportAudit.Expenses(status,category,vendor,start,end)));
        access.require(event,actor,"OWNER","MANAGER","FINANCE");
        return bytes;
    }
    public List<WorkbookExport.Sheet> planningReport(long event,long actor) {
        access.require(event,actor,"OWNER","MANAGER","FINANCE");
        List<String> budgetColumns=List.of("category","currency","planned","committed","paid","available","utilization");
        List<String> netColumns=List.of("currency","gifts","paid","net");
        var budget=summary(event).stream().map(r->budgetColumns.stream().map(r::get).toList()).toList();
        var totals=net(event).stream().map(r->netColumns.stream().map(r::get).toList()).toList();
        weddings.audit(event,actor,PlanEntitlements.exportAction(db,event,"planning","BUDGET"),ExportAudit.detail("BUDGET","XLSX",budget.size()+totals.size(),Map.of()));
        return List.of(new WorkbookExport.Sheet("Budget",budgetColumns,budget),
            new WorkbookExport.Sheet("Gifts and expenses",netColumns,totals));
    }
    public void vendor(long event,long actor,Vendor v) {
        lock(event,actor,"OWNER","MANAGER");
        long id=db.insert("INSERT INTO plan_vendor(event_id,name,category,contact,address,notes) VALUES(?,?,?,?,?,?)",
            event,Rules.text(v.name,160),category(event,v.category),Rules.optional(v.contact,240),Rules.optional(v.address,240),Rules.optional(v.notes,400));
        weddings.auditTarget(event,actor,"VENDOR_ADDED",Long.toString(id),"VENDOR",id);
    }
    public void categorySetting(long event,long actor,String name) {
        lock(event,actor,"OWNER","MANAGER");
        name=Rules.text(name,80);
        if(CATEGORIES.stream().anyMatch(name::equalsIgnoreCase) ||
            db.exists("SELECT name FROM planning_category WHERE event_id=? AND lower(name)=lower(?)",event,name))
            throw new IllegalArgumentException("Category already exists");
        db.update("INSERT INTO planning_category(event_id,name) VALUES(?,?)",event,name);
        weddings.auditTarget(event,actor,"PLANNING_CATEGORY_ADDED","Planning categories changed","EVENT",event);
    }
    public void budgetPolicy(long event,long actor,boolean block) {
        lock(event,actor,"OWNER");
        db.update("UPDATE wedding SET block_over_budget=? WHERE id=?",block,event);
        weddings.auditTarget(event,actor,"BUDGET_POLICY_UPDATED",Boolean.toString(block),"EVENT",event);
    }
    public void reuseVendor(long event,long actor,long vendor) {
        lock(event,actor,"OWNER","MANAGER");
        var row=db.one("""
            SELECT v.id,v.event_id FROM plan_vendor v JOIN wedding w ON w.id=v.event_id
            JOIN wedding t ON t.workspace_id=w.workspace_id AND t.id<>w.id WHERE t.id=? AND v.id=?
            """,event,vendor);
        access.require(((Number)row.get("event_id")).longValue(),actor,"OWNER","MANAGER","FINANCE");
        db.update("""
            INSERT INTO plan_vendor(event_id,name,category,contact,address,notes,source_vendor)
            SELECT ?,name,category,contact,address,notes,id FROM plan_vendor WHERE id=?
            ON CONFLICT(event_id,source_vendor) WHERE source_vendor IS NOT NULL DO NOTHING
            """,event,vendor);
        weddings.auditTarget(event,actor,"VENDOR_REUSED",Long.toString(vendor),"VENDOR",vendor);
    }
    public void contract(long event,long actor,long quote,LocalDate signed,String deposit) {
        lock(event,actor,"OWNER","MANAGER");
        var row=db.one("SELECT currency,amount FROM vendor_quote WHERE event_id=? AND id=? AND selected_by IS NOT NULL",event,quote);
        var value=Rules.money(deposit,(String)row.get("currency"),false);
        if(signed==null || value.compareTo((BigDecimal)row.get("amount"))>0) throw new IllegalArgumentException("Invalid contract terms");
        db.update("UPDATE vendor_quote SET signed_date=?,deposit=? WHERE id=?",signed,value,quote);
        weddings.auditTarget(event,actor,"CONTRACT_TERMS_UPDATED",Long.toString(quote),"VENDOR_QUOTE",quote);
    }
    public void deliverable(long event,long actor,long quote,Long id,String description,LocalDate due,String evidence) {
        lock(event,actor,"OWNER","MANAGER");
        db.one("SELECT id FROM vendor_quote WHERE event_id=? AND id=? AND selected_by IS NOT NULL",event,quote);
        if(id==null) {
            if(due==null) throw new IllegalArgumentException("A deliverable due date is required");
            id=db.insert("INSERT INTO contract_deliverable(quote_id,description,due_date) VALUES(?,?,?)",quote,Rules.text(description,240),due);
        } else if(db.update("UPDATE contract_deliverable SET accepted_by=?,accepted_at=now(),evidence=? WHERE quote_id=? AND id=? AND accepted_at IS NULL",
            actor,Rules.text(evidence,400),quote,id)!=1) throw new IllegalArgumentException("Choose an open deliverable");
        weddings.auditTarget(event,actor,"CONTRACT_DELIVERABLE_UPDATED",Long.toString(id),"CONTRACT_DELIVERABLE",id);
    }
    public void quote(long event,long actor,Quote quote) {
        lock(event,actor,"OWNER","MANAGER");
        db.one("SELECT id FROM plan_vendor WHERE event_id=? AND id=?",event,quote.vendor);
        if(quote.validUntil==null) throw new IllegalArgumentException("Quote expiry required");
        long key=db.insert("""
            INSERT INTO vendor_quote(event_id,vendor_id,scope,currency,amount,valid_until,terms) VALUES(?,?,?,?,?,?,?)
            """,event,quote.vendor,Rules.text(quote.scope,400),quote.currency,Rules.money(quote.amount,quote.currency,true),
            quote.validUntil,Rules.optional(quote.terms,500));
        weddings.auditTarget(event,actor,"VENDOR_QUOTED",Long.toString(key),"VENDOR_QUOTE",key);
    }
    public void selectQuote(long event,long actor,long id,String reason,String contract) {
        lock(event,actor,"OWNER","MANAGER");
        if(db.update("""
            UPDATE vendor_quote SET selected_by=?,selection_reason=?,contract_ref=? WHERE event_id=? AND id=?
                AND selected_by IS NULL AND valid_until>=(now() AT TIME ZONE 'Asia/Phnom_Penh')::date
            """,actor,Rules.text(reason,400),Rules.optional(contract,160),event,id)!=1) throw new IllegalArgumentException("A current unselected quote is required");
        weddings.auditTarget(event,actor,"VENDOR_SELECTED",Long.toString(id),"VENDOR_QUOTE",id);
    }
    public void acceptDelivery(long event,long actor,long id,String evidence) {
        lock(event,actor,"OWNER","MANAGER");
        if(db.exists("SELECT id FROM contract_deliverable WHERE quote_id=? AND accepted_at IS NULL",id))throw new IllegalArgumentException("Confirm the contract deliverables first.");
        if(db.update("""
            UPDATE vendor_quote SET accepted_by=?,delivery_note=? WHERE event_id=? AND id=? AND selected_by IS NOT NULL AND accepted_by IS NULL
            """,actor,Rules.text(evidence,400),event,id)!=1) throw new IllegalArgumentException("Select the quote before confirming delivery");
        weddings.auditTarget(event,actor,"DELIVERY_ACCEPTED",Long.toString(id),"VENDOR_QUOTE",id);
    }
    public long budget(long event,long actor,Allocation b) {
        lock(event,actor,"OWNER","MANAGER","FINANCE");
        if(db.exists("SELECT id FROM budget_allocation WHERE event_id=? AND category=? AND currency=? AND status='PENDING'",
            event,b.category,b.currency)) throw new IllegalArgumentException("Review the pending revision first");
        if(b.effectiveFrom!=null && b.effectiveUntil!=null && b.effectiveUntil.isBefore(b.effectiveFrom))
            throw new IllegalArgumentException("Budget end date precedes start date");
        long id=db.insert("""
            INSERT INTO budget_allocation(event_id,category,currency,amount,reason,requested_by,effective_from,effective_until)
            VALUES(?,?,?,?,?,?,?,?)
            """,event,category(event,b.category),b.currency,Rules.money(b.amount,b.currency,true),Rules.text(b.reason,400),actor,b.effectiveFrom,b.effectiveUntil);
        reviews.snapshot(event,actor,"budget",id,false);
        weddings.auditTarget(event,actor,"BUDGET_SUBMITTED",Long.toString(id),"BUDGET",id);return id;
    }
    public void expense(long event,long actor,Expense e) {
        createExpense(event,actor,e);
    }
    long createExpense(long event,long actor,Expense e){
        lock(event,actor,"OWNER","MANAGER","FINANCE");
        if(e.vendor!=null) db.one("SELECT id FROM plan_vendor WHERE event_id=? AND id=?",event,e.vendor);
        long id=db.insert("""
            INSERT INTO plan_expense(event_id,vendor_id,category,description,currency,amount,due_date,invoice,requested_by,status,expense_date,recorded_fx)
            VALUES(?,?,?,?,?,?,?,?,?,?,coalesce(?,(now() AT TIME ZONE 'Asia/Phnom_Penh')::date),event_fx_at(?,now()))
            """,event,e.vendor,category(event,e.category),Rules.text(e.description,240),e.currency,
            Rules.money(e.amount,e.currency,true),e.due,Rules.optional(e.invoice,120),actor,"DRAFT".equals(e.intent)?"DRAFT":"PENDING",e.date,event);
        if (!"DRAFT".equals(e.intent)) reviews.snapshot(event,actor,"expense",id,false);
        weddings.auditTarget(event,actor,"EXPENSE_SUBMITTED",Long.toString(id),"EXPENSE",id);
        return id;
    }
    public long contractExpense(long event,long actor,long quote,LocalDate due){
        lock(event,actor,"OWNER","MANAGER","FINANCE");
        var q=db.one("""
                SELECT q.id,q.vendor_id,v.category,v.name,q.scope,q.currency,q.amount,q.contract_ref,q.signed_date
                FROM vendor_quote q JOIN plan_vendor v ON v.id=q.vendor_id
                WHERE q.event_id=? AND q.id=? AND q.selected_by IS NOT NULL AND q.signed_date IS NOT NULL
                """,event,quote);
        var previous=db.rows("SELECT id FROM plan_expense WHERE event_id=? AND source_quote=? AND status NOT IN ('REJECTED','CANCELLED')",event,quote);
        if(!previous.isEmpty())return (Long)previous.getFirst().get("id");
        long expense=createExpense(event,actor,new Expense((Long)q.get("vendor_id"),(String)q.get("category"),(String)q.get("name"),
                (String)q.get("currency"),((BigDecimal)q.get("amount")).toPlainString(),due,(String)q.get("contract_ref"),"DRAFT",
                ((java.sql.Date)q.get("signed_date")).toLocalDate()));
        db.update("UPDATE plan_expense SET source_quote=? WHERE id=? AND event_id=?",quote,expense,event);
        weddings.auditTarget(event,actor,"CONTRACT_EXPENSE_LINKED",quote+" / "+expense,"EXPENSE",expense);
        return expense;
    }
    public void expenseState(long event,long actor,long id,String next) {
        existing(event,actor,"OWNER","MANAGER","FINANCE");
        if(!"CANCELLED".equals(next)) PlanEntitlements.event(db,event,"planning");
        Rules.choice(next,"PENDING","CANCELLED");
        if(db.update("""
            UPDATE plan_expense SET status=? WHERE event_id=? AND id=? AND requested_by=?
            AND (status='DRAFT' OR (status='PENDING' AND ?='CANCELLED'))
            """,next,event,id,actor,next)!=1) throw new IllegalArgumentException("Only the maker can change an undecided expense");
        if ("PENDING".equals(next)) reviews.snapshot(event,actor,"expense",id,false);
        weddings.auditTarget(event,actor,"EXPENSE_"+next,Long.toString(id),"EXPENSE",id);
    }
    public void review(long event,long actor,String type,long id,boolean approve,String note) {
        lock(event,actor,"OWNER","MANAGER","FINANCE");
        boolean budget=Rules.choice(type,"budget","expense").equals("budget");
        String table=budget?"budget_allocation":"plan_expense";
        var row=db.one("SELECT * FROM "+table+" WHERE id=? AND event_id=?",id,event);
        long maker=((Number)row.get("requested_by")).longValue();
        note=Rules.optional(note,400);
        if (!reviews.record(event,actor,maker,type,id,(String)row.get("status"),approve,note)) return;
        String status=approve?"APPROVED":"REJECTED";
        if(budget) {
            db.update("UPDATE budget_allocation SET status=?,reviewed_by=? WHERE event_id=? AND id=?",status,actor,event,id);
        } else {
            if(approve) {
                var balance=db.one("""
                    SELECT coalesce((SELECT amount FROM budget_allocation WHERE event_id=? AND category=? AND currency=?
                        AND status='APPROVED' AND (effective_from IS NULL OR effective_from<=?)
                        AND (effective_until IS NULL OR effective_until>=?) ORDER BY id DESC LIMIT 1),0)
                        -coalesce((SELECT sum(amount) FROM plan_expense WHERE event_id=? AND category=? AND currency=? AND status='APPROVED'),0) AS available
                    """,event,row.get("category"),row.get("currency"),row.get("expense_date"),row.get("expense_date"),event,row.get("category"),row.get("currency"));
                boolean exceeded=((BigDecimal)balance.get("available")).compareTo((BigDecimal)row.get("amount"))<0;
                if(exceeded && db.exists("SELECT id FROM wedding WHERE id=? AND block_over_budget",event))
                    throw new IllegalArgumentException("Budget policy blocks expenses above the available allocation");
                if(exceeded && note==null)
                    throw new IllegalArgumentException("Explain the exception to approve an expense above its available allocation");
            }
            db.update("UPDATE plan_expense SET status=?,reviewed_by=?,decision_note=? WHERE event_id=? AND id=?",status,actor,note,event,id);
        }
        AuditTrail.record(db,event,actor,type.toUpperCase(Locale.ROOT)+"_"+status,Long.toString(id),budget?"BUDGET":"EXPENSE",id,approve?"SUCCESS":"REJECTED",Map.of("status","PENDING"),Map.of("status",status),note);
        notice(event,maker,"A planning request has been reviewed.",type+"-decision-"+id);
    }
    public void pay(long event,long actor,Payment p) {
        lock(event,actor,"OWNER","FINANCE");
        var expense=db.one("SELECT * FROM plan_expense WHERE id=? AND event_id=? AND status='APPROVED'",p.expense,event);
        String ref=Rules.text(p.reference,120);
        String method=Rules.choice(p.method,"CASH","BANK","QR");
        var amount=Rules.money(p.amount,(String)expense.get("currency"),true);
        var prior=db.rows("SELECT * FROM expense_payment WHERE expense_id=? AND reference=?",p.expense,ref);
        if(!prior.isEmpty()) {
            var old=prior.getFirst();
            if(((BigDecimal)old.get("amount")).compareTo(amount)!=0 || !method.equals(old.get("method")) ||
                ((Number)old.get("paid_by")).longValue()!=actor || !Objects.equals(old.get("funding_account"),p.fundingAccount)) throw new IllegalArgumentException("Payment reference already used");
            return;
        }
        var paid=(BigDecimal)db.one("SELECT coalesce(sum(amount),0) AS paid FROM expense_net_payment WHERE expense_id=?",p.expense).get("paid");
        if(paid.add(amount).compareTo((BigDecimal)expense.get("amount"))>0) throw new IllegalArgumentException("Payment exceeds the outstanding balance");
        var sources=db.rows("SELECT funding_account FROM expense_payment WHERE expense_id=? LIMIT 1",p.expense);
        if(!sources.isEmpty() && !Objects.equals(sources.getFirst().get("funding_account"),p.fundingAccount))
            throw new IllegalArgumentException("Use the same funding source for this invoice");
        if(p.fundingAccount!=null) {
            if(!method.equals("CASH")) throw new IllegalArgumentException("Central cash funding requires a cash payment");
            var balance=db.one("""
                SELECT b.usd,b.khr,coalesce((SELECT sum(amount) FROM handover WHERE source_account=b.id AND currency=? AND status='PENDING'),0) reserved
                FROM custody_balance b WHERE b.event_id=? AND b.id=? AND b.custodian_id=?
                """,expense.get("currency"),event,p.fundingAccount,actor);
            var available=((BigDecimal)balance.get("USD".equals(expense.get("currency"))?"usd":"khr")).subtract((BigDecimal)balance.get("reserved"));
            if(available.compareTo(amount)<0) throw new IllegalArgumentException("Insufficient unreserved central cash");
        }
        long id=db.insert("INSERT INTO expense_payment(event_id,expense_id,amount,method,reference,paid_by,funding_account) VALUES(?,?,?,?,?,?,?)",
            event,p.expense,amount,method,ref,actor,p.fundingAccount);
        weddings.auditTarget(event,actor,"EXPENSE_PAYMENT_RECORDED",Long.toString(id),"EXPENSE_PAYMENT",id);
    }

    public void returned(long event,long actor,long expense,String value,String reference,String reason) {
        existing(event,actor,"OWNER","FINANCE");
        var row=db.one("SELECT currency FROM plan_expense WHERE id=? AND event_id=? AND status='APPROVED'",expense,event);
        var amount=Rules.money(value,(String)row.get("currency"),true);
        reference=Rules.text(reference,120);
        reason=Rules.text(reason,400);
        var existing=db.rows("SELECT amount,reason,recorded_by FROM expense_return WHERE expense_id=? AND reference=?",expense,reference);
        if(!existing.isEmpty()) {
            var r=existing.getFirst();
            if(amount.compareTo((BigDecimal)r.get("amount"))!=0 || !reason.equals(r.get("reason")) || actor!=((Number)r.get("recorded_by")).longValue())
                throw new IllegalArgumentException("Return reference already used");
            return;
        }
        var paid=(BigDecimal)db.one("SELECT coalesce(sum(amount),0) AS paid FROM expense_net_payment WHERE expense_id=?",expense).get("paid");
        if(paid.compareTo(amount)<0) throw new IllegalArgumentException("Return exceeds actual net payments");
        var source=db.one("SELECT funding_account FROM expense_payment WHERE expense_id=? ORDER BY id LIMIT 1",expense);
        if(source.get("funding_account")!=null) db.one("SELECT id FROM custody_account WHERE event_id=? AND id=? AND custodian_id=?",
            event,source.get("funding_account"),actor);
        long id=db.insert("INSERT INTO expense_return(event_id,expense_id,amount,reference,reason,recorded_by,funding_account) VALUES(?,?,?,?,?,?,?)",
            event,expense,amount,reference,reason,actor,source.get("funding_account"));
        weddings.auditTarget(event,actor,"VENDOR_PAYMENT_RETURNED",Long.toString(id),"EXPENSE_RETURN",id);
    }

    public record ExpenseReport(List<List<Object>> rows,List<List<Object>> totals) {}
    public ExpenseReport expenseReport(long event,long actor,String status,String category,Long vendor,LocalDate start,LocalDate end){
        var rows=filteredExpenses(event,actor,status,category,vendor,start,end);
        var totals=new ArrayList<List<Object>>();
        for(String currency:List.of("USD","KHR")){
            var selected=rows.stream().filter(r->currency.equals(r.get(6))).toList();
            if(selected.isEmpty())continue;
            BigDecimal amount=BigDecimal.ZERO,paid=BigDecimal.ZERO,balance=BigDecimal.ZERO,equivalent=BigDecimal.ZERO;
            int unpriced=0;
            for(var r:selected){
                amount=amount.add((BigDecimal)r.get(7));paid=paid.add((BigDecimal)r.get(8));balance=balance.add((BigDecimal)r.get(9));
                if(r.get(12) instanceof BigDecimal value)equivalent=equivalent.add(value);
                else if(((BigDecimal)r.get(8)).signum()!=0)unpriced++;
            }
            totals.add(List.of(currency,amount,paid,balance,equivalent,unpriced));
        }
        return new ExpenseReport(rows,totals);
    }
    public List<List<Object>> expenseRows(long event,long actor,String status,String category,Long vendor,LocalDate start,LocalDate end){
        var rows=filteredExpenses(event,actor,status,category,vendor,start,end);
        weddings.audit(event,actor,PlanEntitlements.exportAction(db,event,"planning","EXPENSES"),ExportAudit.detail("EXPENSES","XLSX",rows.size(),new ExportAudit.Expenses(status,category,vendor,start,end)));
        return rows;
    }
    private List<List<Object>> filteredExpenses(long event,long actor,String status,String category,Long vendor,LocalDate start,LocalDate end) {
        access.require(event,actor,"OWNER","MANAGER","FINANCE");
        if(start!=null && end!=null && start.isAfter(end))throw new IllegalArgumentException("Invalid date range");
        Rules.choice(status,"ALL","DRAFT","PENDING","APPROVED","PARTIALLY_PAID","PAID","REJECTED","CANCELLED");
        if(!"ALL".equals(category)) category(event,category);
        var rows=db.rows("""
            WITH paid AS (SELECT expense_id,sum(amount) AS amount FROM expense_net_payment WHERE event_id=? GROUP BY expense_id),
            expenses AS (SELECT e.*,v.name AS vendor,coalesce(p.amount,0) AS paid,
                CASE WHEN e.status='APPROVED' AND p.amount=e.amount THEN 'PAID'
                WHEN e.status='APPROVED' AND p.amount>0 THEN 'PARTIALLY_PAID' ELSE e.status END AS effective
                FROM plan_expense e LEFT JOIN paid p ON p.expense_id=e.id LEFT JOIN plan_vendor v ON v.id=e.vendor_id WHERE e.event_id=?)
            SELECT *,CASE WHEN currency='USD' THEN paid WHEN recorded_fx IS NOT NULL THEN round(paid/recorded_fx,2) END AS usd_estimate
            FROM expenses WHERE (?='ALL' OR effective=?) AND (?='ALL' OR category=?)
            AND (cast(? AS bigint) IS NULL OR vendor_id=?) AND (cast(? AS date) IS NULL OR expense_date>=?)
            AND (cast(? AS date) IS NULL OR expense_date<=?) ORDER BY due_date NULLS LAST,id
            """,event,event,status,status,category,category,vendor,vendor,start,start,end,end);

        return rows.stream().map(r->List.of(r.get("id"),r.get("description"),r.get("category"),Objects.toString(r.get("vendor"),""),
            r.get("effective"),Objects.toString(r.get("due_date"),""),r.get("currency"),r.get("amount"),r.get("paid"),
            ((BigDecimal)r.get("amount")).subtract((BigDecimal)r.get("paid")),r.get("expense_date").toString(),
            r.get("recorded_fx")==null?"":r.get("recorded_fx"),r.get("usd_estimate")==null?"":r.get("usd_estimate"))).toList();
    }

    public Map<String,Object> taskBoard(long event,long actor) {
        String role=access.eventRole(event,actor);
        boolean manage=Set.of("OWNER","MANAGER").contains(role);
        var tasks=db.rows("""
            SELECT t.*,u.display_name,p.title AS prerequisite_name,m.name AS milestone_name,
                t.status<>'DONE' AND t.due_date<(now() AT TIME ZONE 'Asia/Phnom_Penh')::date AS overdue FROM plan_task t JOIN app_user u ON u.id=t.assignee
            LEFT JOIN task_milestone m ON m.id=t.milestone_id LEFT JOIN plan_task p ON p.id=t.prerequisite WHERE t.event_id=? AND NOT t.archived AND (? OR t.assignee=?)
            ORDER BY t.due_date,t.id
            """,event,manage,actor);
        var staff=manage?db.rows("""
            SELECT u.id,u.display_name FROM app_user u WHERE u.enabled AND (u.id=(SELECT owner_id FROM wedding WHERE id=?)
            OR EXISTS(SELECT 1 FROM event_member m WHERE m.event_id=? AND m.user_id=u.id)) ORDER BY u.display_name,u.id
            """,event,event):List.of();
        var milestones=db.rows("""
            SELECT m.*,count(t.id) AS total,count(t.id) FILTER(WHERE t.status='DONE') AS finished FROM task_milestone m
            LEFT JOIN plan_task t ON t.milestone_id=m.id AND NOT t.archived WHERE m.event_id=? AND NOT m.archived AND (? OR m.owner_id=?) GROUP BY m.id ORDER BY m.due_date,m.id
            """,event,manage,actor);
        var comments=db.rows("""
            SELECT c.*,u.display_name FROM task_comment c JOIN app_user u ON u.id=c.actor_id
            JOIN plan_task t ON t.id=c.task_id WHERE c.event_id=? AND (? OR t.assignee=?) ORDER BY c.id
            """,event,manage,actor).stream().collect(java.util.stream.Collectors.groupingBy(c->c.get("task_id")));
        var assignments=db.rows("""
                SELECT h.*,u.display_name FROM task_assignment_history h JOIN app_user u ON u.id=h.assignee_id
                JOIN plan_task t ON t.id=h.task_id WHERE h.event_id=? AND NOT t.archived AND (? OR t.assignee=?)
                ORDER BY h.id
                """,event,manage,actor).stream().collect(java.util.stream.Collectors.groupingBy(h->h.get("task_id")));
        return Map.of("assignments",assignments,"event",db.one("SELECT * FROM wedding WHERE id=?",event),"tasks",tasks,"staff",staff,
            "manage",manage,"milestones",milestones,"comments",comments,"checks",db.rows("""
                SELECT c.* FROM task_check c JOIN plan_task t ON t.id=c.task_id WHERE c.event_id=? AND NOT t.archived AND (? OR t.assignee=?)
                ORDER BY c.id
                """,event,manage,actor).stream().collect(java.util.stream.Collectors.groupingBy(c->c.get("task_id"))));
    }
    public void task(long event,long actor,Task task) {
        saveTask(event,actor,null,task);
    }
    public long saveTask(long event,long actor,Long key,Task task) {
        lock(event,actor,"OWNER","MANAGER");
        access.eventRole(event,task.assignee);
        if(task.due==null) throw new IllegalArgumentException("Due date required");
        if(task.start!=null && task.start.isAfter(task.due)) throw new IllegalArgumentException("Start date follows due date");
        if(task.milestone!=null) db.one("SELECT id FROM task_milestone WHERE event_id=? AND id=? AND NOT archived AND completed_at IS NULL",event,task.milestone);
        if(task.prerequisite!=null) db.one("SELECT id FROM plan_task WHERE event_id=? AND id=? AND NOT archived",event,task.prerequisite);
        String title=Rules.text(task.title,160),details=Rules.optional(task.details,500),priority=Rules.choice(task.priority,"LOW","NORMAL","HIGH");
        Long previousAssignee=key==null?null:(Long)db.one("SELECT assignee FROM plan_task WHERE event_id=? AND id=?",event,key).get("assignee");
        if(key==null) {
            key=db.insert("""
                INSERT INTO plan_task(event_id,title,details,assignee,due_date,prerequisite,priority,created_by,milestone_id,start_date)
                VALUES(?,?,?,?,?,?,?,?,?,?)
                """,event,title,details,task.assignee,task.due,task.prerequisite,priority,actor,task.milestone,task.start);
        } else {
            if(task.prerequisite!=null && db.exists("""
                WITH RECURSIVE chain AS (SELECT id,prerequisite FROM plan_task WHERE event_id=? AND id=?
                    UNION SELECT t.id,t.prerequisite FROM plan_task t JOIN chain c ON c.prerequisite=t.id WHERE t.event_id=?)
                SELECT id FROM chain WHERE id=?
                """,event,task.prerequisite,event,key)) throw new IllegalArgumentException("Task dependencies must be acyclic");
            if(db.update("""
                UPDATE plan_task SET title=?,details=?,assignee=?,due_date=?,prerequisite=?,priority=?,milestone_id=?,start_date=?
                WHERE event_id=? AND id=? AND NOT archived AND status<>'DONE'
                """,title,details,task.assignee,task.due,task.prerequisite,priority,task.milestone,task.start,event,key)!=1)
                throw new IllegalArgumentException("An open task is required");
        }
        if(!Objects.equals(previousAssignee,task.assignee)){
            long assignment=db.insert("INSERT INTO task_assignment_history(event_id,task_id,actor_id,assignee_id) VALUES(?,?,?,?)",event,key,actor,task.assignee);
            notice(event,task.assignee,"A ceremony task has been assigned to you.","task-assignment-"+assignment);
        }
        weddings.auditTarget(event,actor,"TASK_ASSIGNED",key+" / "+task.assignee,"TASK",key);
        return key;
    }
    public void archiveTask(long event,long actor,long task) {
        lock(event,actor,"OWNER","MANAGER");
        if(db.update("""
            UPDATE plan_task SET archived=true WHERE event_id=? AND id=? AND NOT archived
            AND NOT EXISTS(SELECT 1 FROM plan_task WHERE event_id=? AND prerequisite=? AND NOT archived)
            """,event,task,event,task)!=1) throw new IllegalArgumentException("Remove dependent tasks first");
        weddings.auditTarget(event,actor,"TASK_ARCHIVED",Long.toString(task),"TASK",task);
    }
    public void checklist(long event,long actor,long task,Long item,String label,boolean done) {
        String role=access.eventRole(event,actor);
        lock(event,actor,role);
        db.one("SELECT id FROM plan_task WHERE event_id=? AND id=? AND NOT archived AND status<>'DONE' AND (? OR assignee=?)",
            event,task,Set.of("OWNER","MANAGER").contains(role),actor);
        if(item==null) db.insert("INSERT INTO task_check(event_id,task_id,label,updated_by) VALUES(?,?,?,?)",event,task,Rules.text(label,160),actor);
        else if(db.update("UPDATE task_check SET complete=?,updated_by=? WHERE event_id=? AND task_id=? AND id=?",done,actor,event,task,item)!=1)
            throw new IllegalArgumentException("Checklist item unavailable");
        weddings.auditTarget(event,actor,"TASK_CHECKLIST_UPDATED",Long.toString(task),"TASK",task);
    }
    public void reviseMilestone(long event,long actor,long id,String name,LocalDate due,long owner,boolean archive) {
        lock(event,actor,"OWNER","MANAGER");
        if(archive) {
            if(db.update("""
                UPDATE task_milestone SET archived=true WHERE event_id=? AND id=? AND NOT archived
                AND completed_at IS NULL AND NOT EXISTS(SELECT 1 FROM task_milestone d WHERE d.prerequisite_id=task_milestone.id AND NOT d.archived)
                AND NOT EXISTS(SELECT 1 FROM plan_task WHERE milestone_id=? AND NOT archived)
                """,event,id,id)!=1) throw new IllegalArgumentException("Reassign milestone tasks first");
        } else {
            access.eventRole(event,owner);
            if(due==null || db.update("UPDATE task_milestone SET name=?,due_date=?,owner_id=? WHERE event_id=? AND id=? AND NOT archived AND completed_at IS NULL AND (start_date IS NULL OR start_date<=?)",
                Rules.text(name,160),due,owner,event,id,due)!=1) throw new IllegalArgumentException("A current milestone and due date are required");
        }
        weddings.auditTarget(event,actor,"MILESTONE_UPDATED",Long.toString(id),"MILESTONE",id);
    }
    public void milestone(long event,long actor,String name,LocalDate due,long owner) {
        lock(event,actor,"OWNER","MANAGER");
        access.eventRole(event,owner);
        if(due==null) throw new IllegalArgumentException("Milestone date required");
        long id=db.insert("INSERT INTO task_milestone(event_id,name,due_date,owner_id) VALUES(?,?,?,?)",event,Rules.text(name,160),due,owner);
        weddings.auditTarget(event,actor,"MILESTONE_ADDED",Long.toString(id),"MILESTONE",id);
    }
    public void scheduleMilestone(long event,long actor,long id,LocalDate start,Long prerequisite){
        lock(event,actor,"OWNER","MANAGER");
        var row=db.one("SELECT due_date FROM task_milestone WHERE event_id=? AND id=? AND NOT archived AND completed_at IS NULL",event,id);
        if(start!=null && start.isAfter(((java.sql.Date)row.get("due_date")).toLocalDate()))throw new IllegalArgumentException("Start date follows due date");
        if(prerequisite!=null){
            db.one("SELECT id FROM task_milestone WHERE event_id=? AND id=? AND NOT archived",event,prerequisite);
            if(db.exists("""
                    WITH RECURSIVE chain AS (SELECT id,prerequisite_id FROM task_milestone WHERE event_id=? AND id=?
                        UNION SELECT m.id,m.prerequisite_id FROM task_milestone m JOIN chain c ON c.prerequisite_id=m.id WHERE m.event_id=?)
                    SELECT id FROM chain WHERE id=?
                    """,event,prerequisite,event,id))throw new IllegalArgumentException("Task dependencies must be acyclic");
        }
        db.update("UPDATE task_milestone SET start_date=?,prerequisite_id=? WHERE id=?",start,prerequisite,id);
        weddings.auditTarget(event,actor,"MILESTONE_SCHEDULED",Long.toString(id),"MILESTONE",id);
    }
    public void finishMilestone(long event,long actor,long id,boolean complete){
        String role=access.eventRole(event,actor);
        lock(event,actor,role);
        var m=db.one("SELECT * FROM task_milestone WHERE event_id=? AND id=? AND NOT archived",event,id);
        if(!Set.of("OWNER","MANAGER").contains(role) && !Objects.equals(actor,m.get("owner_id")))throw new AccessDeniedException("Milestone owner required");
        if(complete==(m.get("completed_at")!=null))return;
        if(complete && (db.exists("SELECT id FROM plan_task WHERE milestone_id=? AND NOT archived AND status<>'DONE'",id)
            || db.exists("SELECT id FROM task_milestone WHERE id=? AND completed_at IS NULL",m.get("prerequisite_id"))))
            throw new IllegalArgumentException("Finish milestone tasks and prerequisites first.");
        if(!complete && db.exists("SELECT id FROM task_milestone WHERE prerequisite_id=? AND completed_at IS NOT NULL",id))
            throw new IllegalArgumentException("Reopen dependent milestones first.");
        db.update("UPDATE task_milestone SET completed_at=CASE WHEN ? THEN now() END,completed_by=? WHERE event_id=? AND id=?",complete,complete?actor:null,event,id);
        weddings.auditTarget(event,actor,complete?"MILESTONE_COMPLETED":"MILESTONE_REOPENED",Long.toString(id),"MILESTONE",id);
    }
    public void comment(long event,long actor,long task,String body) {
        String role=access.eventRole(event,actor);
        lock(event,actor,role);
        db.one("SELECT id FROM plan_task WHERE id=? AND event_id=? AND NOT archived AND (assignee=? OR ?)",task,event,actor,Set.of("OWNER","MANAGER").contains(role));
        long id=db.insert("INSERT INTO task_comment(event_id,task_id,actor_id,body) VALUES(?,?,?,?)",event,task,actor,Rules.text(body,500));
        for(var recipient:db.rows("SELECT DISTINCT uid FROM plan_task t CROSS JOIN LATERAL unnest(array[t.assignee,t.created_by]) uid WHERE t.event_id=? AND t.id=? AND uid<>?",event,task,actor))
            notice(event,((Number)recipient.get("uid")).longValue(),"A ceremony task has a new comment.","task-comment-"+id);
        weddings.auditTarget(event,actor,"TASK_COMMENTED",Long.toString(id),"TASK_COMMENT",id);
    }
    public void taskStatus(long event,long actor,long task,String status) {
        String role=access.eventRole(event,actor);
        lock(event,actor,role);
        var row=db.one("SELECT * FROM plan_task WHERE event_id=? AND id=? AND NOT archived",event,task);
        if(!Set.of("OWNER","MANAGER").contains(role) && ((Number)row.get("assignee")).longValue()!=actor)
            throw new AccessDeniedException("Only the assignee or event manager can change this task");
        Rules.choice(status,"TO_DO","IN_PROGRESS","BLOCKED","DONE");
        if(status.equals(row.get("status")))return;
        if(row.get("milestone_id")!=null && db.exists("SELECT id FROM task_milestone WHERE id=? AND completed_at IS NOT NULL",row.get("milestone_id")))
            throw new IllegalArgumentException("Reopen the milestone before changing its tasks.");
        if("DONE".equals(row.get("status")) && "BLOCKED".equals(status))throw new IllegalArgumentException("Reopen the task before marking it blocked.");
        if(status.equals("DONE") && db.exists("SELECT id FROM task_check WHERE task_id=? AND NOT complete",task))
            throw new IllegalArgumentException("Complete the task checklist first");
        if(status.equals("DONE") && row.get("prerequisite")!=null &&
            !db.exists("SELECT id FROM plan_task WHERE event_id=? AND id=? AND status='DONE'",event,row.get("prerequisite")))
            throw new IllegalArgumentException("Finish the prerequisite task first");
        if(!status.equals("DONE") && db.exists("SELECT id FROM plan_task WHERE event_id=? AND prerequisite=? AND NOT archived AND status='DONE'",event,task))
            throw new IllegalArgumentException("Reopen dependent tasks first");
        db.update("UPDATE plan_task SET status=? WHERE event_id=? AND id=?",status,event,task);
        weddings.auditTarget(event,actor,"TASK_STATUS",task+" "+status,"TASK",task);
    }
}
