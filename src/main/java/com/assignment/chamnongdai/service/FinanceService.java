package com.assignment.chamnongdai.service;
import com.assignment.chamnongdai.repository.Store;
import com.assignment.chamnongdai.security.Access;
import java.math.BigDecimal;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
@Service
@Transactional
public class FinanceService {
    private final Store db;private final Access access;private final WeddingService weddings;
    private final CustodyService custody;private final BankService bank;
    public FinanceService(Store db,Access access,WeddingService weddings,CustodyService custody,BankService bank){this.bank=bank;this.custody=custody;this.db=db;this.access=access;this.weddings=weddings;}
    private long n(Map<String,Object> r,String key){return ((Number)r.get(key)).longValue();}
    private BigDecimal d(Map<String,Object> r,String key){return (BigDecimal)r.get(key);}
    private Map<String,Object> shift(long event,long id){return db.one("SELECT * FROM cashier_shift WHERE event_id=? AND id=?",event,id);}
    private Map<String,Object> payment(long event,long id){return db.one("SELECT * FROM payment WHERE event_id=? AND id=?",event,id);}
    private Map<String,Object> openShift(long event,long actor){return db.one("SELECT * FROM cashier_shift WHERE event_id=? AND user_id=? AND status='OPEN'",event,actor);}
    private void movement(long event,long shift,String cur,BigDecimal amount,String kind,long ref){db.insert("INSERT INTO cash_movement(event_id,shift_id,currency,amount,kind,reference_id) VALUES(?,?,?,?,?,?)",event,shift,cur,amount,kind,ref);}
    private void ledger(long event,long payment,Long adj,String cur,BigDecimal amount,BigDecimal fx,String kind,long actor){db.insert("INSERT INTO ledger_entry(event_id,payment_id,adjustment_id,currency,amount,fx,kind,posted_by) VALUES(?,?,?,?,?,?,?,?)",event,payment,adj,cur,amount,fx,kind,actor);}
    private BigDecimal net(long event,long payment){return d(db.one("SELECT coalesce(sum(amount),0) AS total FROM ledger_entry WHERE event_id=? AND payment_id=?",event,payment),"total");}
    private BigDecimal expected(long event, long shift, String currency) {
        var balance = db.one("SELECT expected_usd, expected_khr FROM cashier_shift_balance WHERE event_id=? AND id=?",
                event, shift);
        return d(balance, currency.equals("USD") ? "expected_usd" : "expected_khr");
    }

    public long open(long event, long actor, long station, String usd, String khr) {
        return open(event,actor,station,usd,khr,null,null);
    }
    public long open(long event,long actor,long station,String usd,String khr,String source,Long suppliedBy) {
        weddings.state(weddings.lock(event, actor, "OWNER", "MANAGER", "CASHIER"), "ACTIVE");
        // Serialize with the administrator's account-status check before creating the shift.
        if (!db.exists("SELECT id FROM app_user WHERE id=? AND enabled FOR UPDATE", actor)) {
            throw new org.springframework.security.access.AccessDeniedException("Account disabled");
        }
        db.one("SELECT id FROM station WHERE event_id=? AND id=? AND enabled", event, station);
        if(db.exists("SELECT id FROM wedding WHERE id=? AND scheduled_stations",event) &&
                !db.exists("SELECT id FROM staff_schedule WHERE event_id=? AND station_id=? AND staff_id=? AND starts_at<=now() AND ends_at>now()",
                        event,station,actor)) throw new IllegalArgumentException("Choose your scheduled station during the assigned time");
        var openingUsd=Rules.money(usd,"USD",false);var openingKhr=Rules.money(khr,"KHR",false);
        // Older clients omit provenance entirely. A current form submitting a positive float records its source.
        source=source!=null && suppliedBy==null && (openingUsd.signum()>0 || openingKhr.signum()>0)
            ? Rules.text(source,160):Rules.optional(source,160);
        if(suppliedBy!=null)access.require(event,suppliedBy,"OWNER","MANAGER","FINANCE","CASHIER");
        long id = db.insert("INSERT INTO cashier_shift(event_id,station_id,user_id,opening_usd,opening_khr,opening_source,opening_from) VALUES(?,?,?,?,?,?,?)",
                event,station,actor,openingUsd,openingKhr,source,suppliedBy);
        weddings.auditTarget(event,actor,"SHIFT_OPENED",Long.toString(id),"SHIFT",id);
        return id;
    }
    public long record(long event,long actor,long guest,String key,String cashUsd,String cashKhr,String digitalUsd,String digitalKhr,String method,String refUsd,String refKhr,String item,String note){
        return record(event,actor,guest,key,cashUsd,cashKhr,digitalUsd,digitalKhr,method,refUsd,refKhr,item,note,null,null);
    }
    public long record(long event,long actor,long guest,String key,String cashUsd,String cashKhr,String digitalUsd,String digitalKhr,String method,String refUsd,String refKhr,String item,String note,Long usdAccount,Long khrAccount){
        return record(event,actor,guest,key,cashUsd,cashKhr,digitalUsd,digitalKhr,method,refUsd,refKhr,item,note,usdAccount,khrAccount,List.of());
    }
    public long record(long event,long actor,long guest,String key,String cashUsd,String cashKhr,String digitalUsd,String digitalKhr,
                       String method,String refUsd,String refKhr,String item,String note,Long usdAccount,Long khrAccount,List<DigitalPaymentLine> extra){
        return record(event,actor,guest,key,cashUsd,cashKhr,digitalUsd,digitalKhr,method,refUsd,refKhr,item,note,usdAccount,khrAccount,extra,null,1,null);
    }
    public long record(long event,long actor,long guest,String key,String cashUsd,String cashKhr,String digitalUsd,String digitalKhr,
                       String method,String refUsd,String refKhr,String item,String note,Long usdAccount,Long khrAccount,List<DigitalPaymentLine> extra,
                       Long category,int quantity,String unit){
        var wedding=weddings.lock(event,actor,"OWNER","MANAGER","CASHIER");
        UUID request=UUID.fromString(key);
        if(extra.size()>DigitalPaymentLine.MAX_LINES)throw new IllegalArgumentException("A gift supports up to 10 digital payment lines");
        var input=GiftInput.parse(guest,cashUsd,cashKhr,digitalUsd,digitalKhr,method,refUsd,refKhr,item,note,!extra.isEmpty());
        var digital=new ArrayList<>(extra);
        if(input.digitalUsd().signum()>0)digital.add(new DigitalPaymentLine(input.method(),"USD",input.digitalUsd(),usdAccount,input.refUsd()));
        if(input.digitalKhr().signum()>0)digital.add(new DigitalPaymentLine(input.method(),"KHR",input.digitalKhr(),khrAccount,input.refKhr()));
        if(digital.size()>DigitalPaymentLine.MAX_LINES)throw new IllegalArgumentException("A gift supports up to 10 digital payment lines");
        var digest=input.fingerprint(digital);
        boolean detailed=category!=null || quantity!=1 || unit!=null;
        if(detailed) {
            if(input.item()==null || quantity<1 || quantity>10000) throw new IllegalArgumentException("Enter an item description and a quantity from 1 to 10000.");
            if(unit!=null) Rules.choice(unit,"PIECE","PAIR","SET","BOX");
            digest=IdentityService.digest(digest+"|item|"+category+"|"+quantity+"|"+unit);
        }
        var existing=db.rows("SELECT * FROM gift WHERE event_id=? AND request_key=?",event,request);
        if(!existing.isEmpty()){
            var gift=existing.getFirst();
            if(n(gift,"created_by")!=actor)throw new IllegalArgumentException("Request key already used.");
            var hash=gift.get("request_hash");
            if(hash==null)hash=originalInput(gift).fingerprint();
            if(!digest.equals(hash) && !(!detailed && extra.isEmpty() && input.fingerprint().equals(hash)))
                throw new IllegalArgumentException("The original request used different gift details.");
            if(!sameDigitalLines(n(gift,"id"),digital))
                throw new IllegalArgumentException("The original gift specified different payment lines or receiving accounts.");
            return n(gift,"id");
        }
        weddings.state(wedding,"ACTIVE");
        var offered=SettingsGovernance.paymentMethods(db,event);
        if((!offered.contains("CASH") && (input.cashUsd().signum()>0 || input.cashKhr().signum()>0)) ||
           digital.stream().anyMatch(line->!offered.contains(line.method())))
            throw new IllegalArgumentException("Payment method is unavailable for this event");
        if((!Boolean.TRUE.equals(wedding.get("accept_usd")) && (input.cashUsd().signum()>0 || digital.stream().anyMatch(line->line.currency().equals("USD")))) ||
           (!Boolean.TRUE.equals(wedding.get("accept_khr")) && (input.cashKhr().signum()>0 || digital.stream().anyMatch(line->line.currency().equals("KHR")))))
            throw new IllegalArgumentException("Choose a currency accepted by this event");
        var giver=db.one("SELECT * FROM guest WHERE event_id=? AND id=? AND NOT archived",event,guest);
        Long shift=input.cashUsd().signum()+input.cashKhr().signum()>0?n(openShift(event,actor),"id"):null;
        var station=db.rows("""
                SELECT st.cash_allowed,st.bank_allowed,st.qr_allowed FROM station st JOIN cashier_shift sh
                ON sh.station_id=st.id WHERE sh.event_id=? AND sh.user_id=? AND sh.status='OPEN'
                """,event,actor);
        if(station.isEmpty() && Boolean.TRUE.equals(wedding.get("scheduled_stations")) && !digital.isEmpty())
            throw new IllegalArgumentException("Open an assigned shift to record a station payment");
        if(!station.isEmpty()){
            var permissions=station.getFirst();
            if((shift!=null && !Boolean.TRUE.equals(permissions.get("cash_allowed"))) ||
                digital.stream().anyMatch(line->!Boolean.TRUE.equals(permissions.get("BANK".equals(line.method())?"bank_allowed":"qr_allowed"))))
                throw new IllegalArgumentException("Payment method is unavailable at this station");
        }
        long id=db.insert("""
                INSERT INTO gift(event_id,guest_id,giver_name,side,note,created_by,request_key,request_hash)
                VALUES(?,?,?,?,?,?,?,?)
                """,event,guest,giver.get("name"),giver.get("side"),input.note(),actor,request,digest);
        var fx=d(wedding,"fx");
        if(input.cashUsd().signum()>0)postPayment(event,id,actor,shift,"CASH","USD",input.cashUsd(),fx,null,null);
        if(input.cashKhr().signum()>0)postPayment(event,id,actor,shift,"CASH","KHR",input.cashKhr(),fx,null,null);
        for(var line:digital){
            var destination=bank.destination(event,line.account(),line.currency());
            postPayment(event,id,actor,null,line.method(),line.currency(),line.amount(),fx,line.reference(),destination);
        }
        if(input.item()!=null) {
            var kind=db.one("""
                SELECT id,name,unit FROM event_item_category WHERE event_id=? AND active
                AND (id=? OR (cast(? AS bigint) IS NULL AND fallback))
                """,event,category,category);
            db.insert("INSERT INTO gift_item(event_id,gift_id,description,item_category_id,category,quantity,unit) VALUES(?,?,?,?,?,?,?)",
                event,id,input.item(),kind.get("id"),kind.get("name"),quantity,unit==null?kind.get("unit"):unit);
        }
        receipt(event,id);
        weddings.auditTarget(event,actor,"GIFT_RECORDED",Long.toString(id),"GIFT",id);
        return id;
    }

    private boolean sameDigitalLines(long gift,List<DigitalPaymentLine> digital){
        var original=new ArrayList<>(db.rows("""
                SELECT method,currency,amount,reference,receiving_account_id FROM payment WHERE gift_id=? AND method<>'CASH' AND NOT EXISTS(SELECT 1 FROM payment_replacement r WHERE r.new_id=payment.id)
                """,gift));
        if(original.size()!=digital.size())return false;
        // Match explicit accounts before auto-selected legacy accounts when references repeat across destinations.
        var explicitFirst=digital.stream().sorted(Comparator.comparing(line->line.account()==null)).toList();
        for(var line:explicitFirst){
            var matching=original.stream().filter(row->line.method().equals(row.get("method")) && line.currency().equals(row.get("currency"))
                    && line.amount().compareTo(d(row,"amount"))==0 && line.reference().equals(row.get("reference"))
                    && (line.account()==null || line.account().equals(row.get("receiving_account_id")))).findFirst();
            if(matching.isEmpty())return false;
            original.remove(matching.get());
        }
        return true;
    }

    private GiftInput originalInput(Map<String,Object> gift){
        var amounts=db.one("""
                SELECT coalesce(sum(amount) FILTER(WHERE method='CASH' AND currency='USD'),0) AS cu,
                  coalesce(sum(amount) FILTER(WHERE method='CASH' AND currency='KHR'),0) AS ck,
                  coalesce(sum(amount) FILTER(WHERE method<>'CASH' AND currency='USD'),0) AS du,
                  coalesce(sum(amount) FILTER(WHERE method<>'CASH' AND currency='KHR'),0) AS dk,
                  max(method) FILTER(WHERE method<>'CASH') AS method,
                  max(reference) FILTER(WHERE currency='USD') AS ru,max(reference) FILTER(WHERE currency='KHR') AS rk,
                  (SELECT nullif(items,'') FROM gift_receipt WHERE gift_id=? ORDER BY version LIMIT 1) AS item
                FROM payment WHERE gift_id=? AND NOT EXISTS(SELECT 1 FROM payment_replacement r WHERE r.new_id=payment.id)
                """,gift.get("id"),gift.get("id"));
        return GiftInput.parse(n(gift,"guest_id"),amounts.get("cu").toString(),amounts.get("ck").toString(),
                amounts.get("du").toString(),amounts.get("dk").toString(),(String)amounts.get("method"),
                (String)amounts.get("ru"),(String)amounts.get("rk"),(String)amounts.get("item"),(String)gift.get("note"));
    }

    private void receipt(long event,long gift){
        // Keep the original acknowledgment identity, including its event name, even after a profile edit.
        if(db.update("""
                INSERT INTO gift_receipt(event_id,gift_id,version,giver,side,event_name,recorded_at,cashier,items,
                    usd,khr,pending_usd,pending_khr)
                SELECT r.event_id,r.gift_id,r.version+1,r.giver,r.side,r.event_name,r.recorded_at,r.cashier,r.items,
                    coalesce((SELECT sum(l.amount) FROM ledger_entry l JOIN payment p ON p.id=l.payment_id WHERE p.gift_id=r.gift_id AND l.currency='USD'),0),
                    coalesce((SELECT sum(l.amount) FROM ledger_entry l JOIN payment p ON p.id=l.payment_id WHERE p.gift_id=r.gift_id AND l.currency='KHR'),0),
                    coalesce((SELECT sum(amount) FROM payment WHERE gift_id=r.gift_id AND status='PENDING' AND currency='USD'),0),
                    coalesce((SELECT sum(amount) FROM payment WHERE gift_id=r.gift_id AND status='PENDING' AND currency='KHR'),0)
                FROM gift_receipt r WHERE r.event_id=? AND r.gift_id=? ORDER BY r.version DESC LIMIT 1
                """,event,gift)==1)return;
        db.update("""
                INSERT INTO gift_receipt(event_id,gift_id,version,giver,side,event_name,recorded_at,cashier,items,
                    usd,khr,pending_usd,pending_khr)
                SELECT v.event_id,v.gift_id,coalesce((SELECT max(version)+1 FROM gift_receipt WHERE gift_id=v.gift_id),1),
                       v.giver,v.side,v.event_name,v.recorded_at,v.cashier,v.items,v.usd,v.khr,v.pending_usd,v.pending_khr
                FROM printable_gift v WHERE v.event_id=? AND v.gift_id=?
                """,event,gift);
    }
    private long postPayment(long event,long gift,long actor,Long shift,String method,String cur,BigDecimal amount,BigDecimal fx,String reference,Map<String,Object> destination){
        boolean cash=method.equals("CASH");
        if(!cash && db.exists("SELECT id FROM payment WHERE event_id=? AND bank_scope IS NULL AND status<>'REJECTED' AND lower(reference)=lower(?)",event,reference))
            throw new IllegalArgumentException("Reference matches a prior transfer recorded before account tracking.");
        long id=db.insert("INSERT INTO payment(event_id,gift_id,shift_id,method,currency,amount,fx,status,reference,verified_by,receiving_account_id,bank_scope) VALUES(?,?,?,?,?,?,?,?,?,?,?,?)",event,gift,shift,method,cur,amount,fx,cash?"CONFIRMED":"PENDING",reference,cash?actor:null,destination==null?null:destination.get("id"),destination==null?null:destination.get("scope_key"));
        if(cash){ledger(event,id,null,cur,amount,fx,"RECEIPT",actor);movement(event,shift,cur,amount,"GIFT_RECEIPT",id);}
        else EventDecisionPolicy.capture(db,event,"PAYMENT",id,1,actor,(Long)db.one("SELECT created_by FROM gift WHERE id=?",gift).get("created_by"));
        return id;
    }
    public long replaceRejected(long event,long actor,long gift,long source,DigitalPaymentLine line,UUID key,String reason){
        var wedding=weddings.lock(event,actor,"OWNER","MANAGER","CASHIER");
        weddings.state(wedding,"ACTIVE","RECONCILING");
        if(key==null || line.account()==null)throw new IllegalArgumentException("A request key and receiving account are required.");
        var original=db.one("SELECT p.*,g.created_by FROM payment p JOIN gift g ON g.id=p.gift_id WHERE p.event_id=? AND p.gift_id=? AND p.id=?",event,gift,source);
        if("CASHIER".equals(access.eventRole(event,actor)) && n(original,"created_by")!=actor)
            throw new org.springframework.security.access.AccessDeniedException("Own gift only");
        if(!"REJECTED".equals(original.get("status")) || "CASH".equals(original.get("method")))throw new IllegalArgumentException("Only a rejected transfer can be replaced.");
        reason=Rules.text(reason,500);
        var existing=db.rows("SELECT r.*,p.method,p.currency,p.amount,p.receiving_account_id,p.reference FROM payment_replacement r JOIN payment p ON p.id=r.new_id WHERE r.source_id=? OR (r.event_id=? AND r.request_key=?)",source,event,key);
        if(!existing.isEmpty()){
            var prior=existing.getFirst();
            if(n(prior,"source_id")==source && n(prior,"actor_id")==actor && key.equals(prior.get("request_key"))
                    && reason.equals(prior.get("reason")) && line.method().equals(prior.get("method"))
                    && line.currency().equals(prior.get("currency")) && line.amount().compareTo(d(prior,"amount"))==0
                    && line.reference().equals(prior.get("reference")) && line.account().equals(prior.get("receiving_account_id")))return n(prior,"new_id");
            throw new IllegalArgumentException("A different replacement already exists.");
        }
        if(!SettingsGovernance.paymentMethods(db,event).contains(line.method()))throw new IllegalArgumentException("Payment method is unavailable for this event");
        if(!Boolean.TRUE.equals(wedding.get("USD".equals(line.currency())?"accept_usd":"accept_khr")))throw new IllegalArgumentException("Choose a currency accepted by this event");
        var station=db.rows("SELECT st.bank_allowed,st.qr_allowed FROM cashier_shift s JOIN station st ON st.id=s.station_id WHERE s.event_id=? AND s.user_id=? AND s.status='OPEN'",event,actor);
        if(station.isEmpty() && Boolean.TRUE.equals(wedding.get("scheduled_stations")))throw new IllegalArgumentException("Open an assigned shift to record a station payment");
        if(!station.isEmpty() && !Boolean.TRUE.equals(station.getFirst().get("BANK".equals(line.method())?"bank_allowed":"qr_allowed")))
            throw new IllegalArgumentException("Payment method is unavailable at this station");
        var account=bank.destination(event,line.account(),line.currency());
        long replacement=postPayment(event,gift,actor,null,line.method(),line.currency(),line.amount(),d(wedding,"fx"),line.reference(),account);
        db.update("INSERT INTO payment_replacement(source_id,new_id,event_id,actor_id,reason,request_key) VALUES(?,?,?,?,?,?)",source,replacement,event,actor,reason,key);
        receipt(event,gift);
        AuditTrail.record(db,event,actor,"PAYMENT_REPLACED","Payment replaced","PAYMENT",source,"SUCCESS",Map.of("payment_id",source),Map.of("payment_id",replacement),reason);
        return replacement;
    }
    public void verify(long event,long actor,long id,boolean approve,String reason){
        verify(event,actor,id,approve,reason,null);
    }
    public void verify(long event,long actor,long id,boolean approve,String reason,Long legacyAccount){
        weddings.state(weddings.lock(event,actor,"OWNER","MANAGER","FINANCE"),"ACTIVE","RECONCILING");
        var p=payment(event,id);
        String next=approve?"CONFIRMED":"REJECTED";
        reason=Rules.text(reason,500);
        if("CASH".equals(p.get("method")))throw new IllegalArgumentException("Only digital payments need verification.");
        if(db.exists("SELECT id FROM gift WHERE event_id=? AND id=? AND created_by=?",event,p.get("gift_id"),actor) || db.exists("SELECT new_id FROM payment_replacement WHERE new_id=? AND actor_id=?",id,actor))
            throw new IllegalArgumentException("The payment recorder cannot review this payment.");
        if(!"PENDING".equals(p.get("status"))){
            if(next.equals(p.get("status")) && Objects.equals(p.get("verified_by"),actor) && reason.equals(p.get("decision_reason")))return;
            throw new IllegalArgumentException("Payment already resolved.");
        }
        Long statement=null;Map<String,Object> legacyMatch=null;
        if(approve && p.get("receiving_account_id")==null){
            var actual=db.rows("""
                    SELECT b.id,b.account_id,a.scope_key FROM bank_statement_line b JOIN receiving_account a ON a.id=b.account_id AND a.event_id=b.event_id
                    WHERE b.event_id=? AND b.currency=? AND b.amount=? AND lower(b.reference)=lower(?) AND a.verified_by IS NOT NULL
                    AND (cast(? AS bigint) IS NULL OR a.id=?) AND NOT EXISTS(SELECT 1 FROM payment used WHERE used.statement_line_id=b.id)
                    """,event,p.get("currency"),p.get("amount"),p.get("reference"),legacyAccount,legacyAccount);
            if(actual.size()!=1)throw new IllegalArgumentException("Select one verified destination with an exact unused statement match.");
            legacyMatch=actual.getFirst();statement=n(legacyMatch,"id");
        }else if(approve){
            var matches=db.rows("""
                    SELECT b.id FROM bank_statement_line b WHERE b.event_id=? AND b.account_id=? AND b.currency=?
                    AND b.amount=? AND lower(b.reference)=lower(?) AND NOT EXISTS(SELECT 1 FROM payment WHERE statement_line_id=b.id)
                    """,event,p.get("receiving_account_id"),p.get("currency"),p.get("amount"),p.get("reference"));
            if(matches.isEmpty())throw new IllegalArgumentException("Enter the matching actual bank statement line before confirmation.");
            statement=n(matches.getFirst(),"id");
        }
        if(!EventDecisionPolicy.vote(db,event,"PAYMENT",id,actor,approve,reason,Objects.toString(statement,null)))return;
        if(legacyMatch!=null){
            db.update("INSERT INTO legacy_payment_match(payment_id,event_id,account_id,statement_id,actor_id,reason) VALUES(?,?,?,?,?,?)",id,event,legacyMatch.get("account_id"),statement,actor,reason);
            db.update("UPDATE payment SET receiving_account_id=?,bank_scope=? WHERE event_id=? AND id=?",legacyMatch.get("account_id"),legacyMatch.get("scope_key"),event,id);
        }
        db.update("UPDATE payment SET status=?,verified_by=?,decision_reason=?,statement_line_id=?,decided_at=now() WHERE event_id=? AND id=? AND status='PENDING'",
                next,actor,reason,statement,event,id);
        if(approve)ledger(event,id,null,(String)p.get("currency"),d(p,"amount"),d(p,"fx"),"RECEIPT",actor);
        receipt(event,n(p,"gift_id"));
        AuditTrail.record(db,event,actor,"PAYMENT_REVIEWED",id+" / "+next,"PAYMENT",id,approve?"SUCCESS":"REJECTED",Map.of("status",p.get("status")),Map.of("status",next),reason);
    }

    private BigDecimal available(long event,long shift,String currency){
        var reserved=db.one("""
                SELECT (SELECT coalesce(sum(amount),0) FROM handover WHERE event_id=? AND shift_id=? AND currency=? AND status='PENDING')
                    +(SELECT coalesce(sum(-a.delta),0) FROM adjustment a JOIN payment p ON p.id=a.payment_id
                        WHERE a.event_id=? AND a.status IN ('PENDING','AUTHORIZED') AND a.delta<0 AND p.currency=?
                        AND CASE WHEN a.kind='REFUND' THEN a.refund_shift_id ELSE p.shift_id END=?) AS amount
                """,event,shift,currency,event,currency,shift);
        return expected(event,shift,currency).subtract(d(reserved,"amount"));
    }
    public void requestAdjustment(long event,long actor,long payment,String kind,String amount,String direction,String reason){
        requestAdjustment(event,actor,payment,kind,amount,direction,reason,null);
    }
    public void requestAdjustment(long event,long actor,long payment,String kind,String amount,String direction,String reason,UUID key){
        requestAdjustment(event,actor,payment,new Proposal(kind,amount,direction,reason,key,null,null,null,null,null));
    }
    public record Proposal(String kind,String amount,String direction,String reason,UUID key,String evidence,UUID attachment,
                           Long gift,Integer giftVersion,Long posting){
        public Proposal{if(direction==null)direction="DECREASE";}
    }
    private void lockAdjustment(long event,long actor){
        weddings.state(weddings.lock(event,actor,"OWNER","MANAGER","FINANCE","CASHIER"),"ACTIVE","RECONCILING");
        db.one("SELECT id FROM app_user WHERE id=? AND enabled AND lifecycle='ACTIVE' FOR SHARE",actor);
    }
    public long requestAdjustment(long event,long actor,long payment,Proposal proposal){
        lockAdjustment(event,actor);
        return createAdjustment(event,actor,payment,proposal,null);
    }
    private long createAdjustment(long event,long actor,long payment,Proposal proposal,Long replaces){
        var p=payment(event,payment);
        if(proposal.gift()!=null && !proposal.gift().equals(p.get("gift_id")))throw new IllegalArgumentException("Payment does not belong to this gift.");
        if(!p.get("status").equals("CONFIRMED"))throw new IllegalArgumentException("Only confirmed payments can be adjusted");
        if(access.eventRole(event,actor).equals("CASHIER")&&!db.exists("SELECT id FROM gift WHERE id=? AND created_by=?",p.get("gift_id"),actor))throw new IllegalArgumentException("Cashier can request adjustment only for own gift");
        String cur=(String)p.get("currency");
        String kind=Rules.choice(proposal.kind(),"CORRECTION","REFUND","VOID");
        BigDecimal delta=Rules.money(proposal.amount(),cur,true);
        if(!"CORRECTION".equals(kind) || Rules.choice(proposal.direction(),"DECREASE","INCREASE").equals("DECREASE"))delta=delta.negate();
        String reason=Rules.text(proposal.reason(),500), evidence=Rules.optional(proposal.evidence(),500);
        UUID key=proposal.key();
        if(key!=null){
            var rows=db.rows("SELECT * FROM adjustment WHERE event_id=? AND request_key=?",event,key);
            if(!rows.isEmpty()){
                var prior=rows.getFirst();
                if(n(prior,"payment_id")==payment && n(prior,"requested_by")==actor && kind.equals(prior.get("kind"))
                        && delta.compareTo(d(prior,"delta"))==0 && reason.equals(prior.get("reason"))
                        && Objects.equals(replaces,prior.get("replaces_id")) && Objects.equals(evidence,prior.get("evidence_note"))
                        && Objects.equals(proposal.attachment(),prior.get("evidence_image")))return n(prior,"id");
                throw new IllegalArgumentException("The original adjustment request used other details.");
            }
        }
        var target=db.one("SELECT * FROM adjustment_target WHERE event_id=? AND payment_id=?",event,payment);
        if((proposal.giftVersion()!=null && !proposal.giftVersion().equals(target.get("gift_version")))
                || (proposal.posting()!=null && !proposal.posting().equals(target.get("posting"))))
            throw new IllegalArgumentException("The payment or receipt changed. Refresh before submitting.");
        if(proposal.attachment()!=null){
            access.require(event,actor,"OWNER","MANAGER","FINANCE");
            if(!db.exists("SELECT id FROM private_image WHERE event_id=? AND target_id=? AND kind='PAYMENT' AND id=? AND removed_at IS NULL",
                    event,payment,proposal.attachment()))throw new IllegalArgumentException("Select evidence attached to this payment.");
        }
        if(db.exists("SELECT id FROM adjustment WHERE payment_id=? AND status IN ('PENDING','AUTHORIZED')",payment))
            throw new IllegalArgumentException("Another request is already open for this payment.");
        BigDecimal remaining=d(target,"net");
        if(remaining.add(delta).signum()<0)throw new IllegalArgumentException("Adjustment exceeds confirmed balance.");
        if("VOID".equals(kind) && remaining.add(delta).signum()!=0)
            throw new IllegalArgumentException("A recording void must reverse the full remaining payment.");
        Long refundShift=null;if(p.get("method").equals("CASH")){if(kind.equals("REFUND")){refundShift=n(openShift(event,actor),"id");}else{var s=shift(event,n(p,"shift_id"));if(!s.get("status").equals("OPEN"))throw new IllegalArgumentException("Cash corrections require original shift to be open");}}
        if(p.get("method").equals("CASH") && delta.signum()<0
                && available(event,refundShift!=null?refundShift:n(p,"shift_id"),cur).add(delta).signum()<0)
            throw new IllegalArgumentException("Cash is already reserved or unavailable.");
        long id=db.insert("""
                INSERT INTO adjustment(event_id,payment_id,kind,delta,reason,requested_by,refund_shift_id,request_key,replaces_id,evidence_note,evidence_image)
                VALUES(?,?,?,?,?,?,?,?,?,?,?)
                """,event,payment,kind,delta,reason,actor,refundShift,key,replaces,evidence,proposal.attachment());
        EventDecisionPolicy.capture(db,event,kind,id,1,actor,null);
        weddings.auditTarget(event,actor,"ADJUSTMENT_REQUESTED",Long.toString(id),"ADJUSTMENT",id);
        return id;
    }
    public long reviseAdjustment(long event,long actor,long id,String revisionReason,Proposal proposal){
        lockAdjustment(event,actor);
        var old=requesterAdjustment(event,actor,id);
        revisionReason=Rules.text(revisionReason,500);
        if(proposal.key()==null)throw new IllegalArgumentException("A request key is required.");
        var replacement=db.rows("SELECT request_key FROM adjustment WHERE replaces_id=?",id);
        if(replacement.isEmpty()){
            withdraw(event,actor,old,revisionReason);
        }else if(!proposal.key().equals(replacement.getFirst().get("request_key")) || !revisionReason.equals(old.get("decision_reason"))){
            throw new IllegalArgumentException("The original adjustment request used other details.");
        }
        return createAdjustment(event,actor,n(old,"payment_id"),proposal,id);
    }
    public void reviewAdjustment(long event,long actor,long id,boolean approve,String reason){
        weddings.state(weddings.lock(event,actor,"OWNER","MANAGER","FINANCE"),"ACTIVE","RECONCILING");
        db.one("SELECT id FROM app_user WHERE id=? AND enabled AND lifecycle='ACTIVE' FOR SHARE",actor);
        var a=db.one("SELECT * FROM adjustment WHERE event_id=? AND id=?",event,id);
        if(n(a,"requested_by")==actor)throw new IllegalArgumentException("Another reviewer is required.");
        reason=Rules.text(reason,500);
        boolean refund="REFUND".equals(a.get("kind"));
        String decision=approve?(refund?"AUTHORIZED":"APPROVED"):"REJECTED";
        if(!"PENDING".equals(a.get("status"))){
            if(decision.equals(a.get("status")) && Objects.equals(actor,a.get("reviewed_by")) && reason.equals(a.get("decision_reason")))return;
            throw new IllegalArgumentException("Already reviewed.");
        }
        if(approve && !db.exists("""
                SELECT t.payment_id FROM adjustment_target t JOIN adjustment a ON a.payment_id=t.payment_id
                WHERE a.event_id=? AND a.id=? AND t.gift_version=a.target_gift_version
                    AND t.posting=a.target_posting AND t.net=a.target_net
                """,event,id))throw new IllegalArgumentException("The approval target has changed. The requester must revise or withdraw this request.");
        if(!EventDecisionPolicy.vote(db,event,(String)a.get("kind"),id,actor,approve,reason,Objects.toString(a.get("target_posting"),null)))return;
        if(approve && !refund)postAdjustment(event,a,actor);
        db.update("UPDATE adjustment SET status=?,reviewed_by=?,decision_reason=?,decided_at=now() WHERE event_id=? AND id=?",
                decision,actor,reason,event,id);
        AuditTrail.record(db,event,actor,"ADJUSTMENT_REVIEWED",id+" / "+decision,"ADJUSTMENT",id,approve?"SUCCESS":"REJECTED",Map.of("status",a.get("status")),Map.of("status",decision),reason);
    }

    private void postAdjustment(long event,Map<String,Object> a,long actor){
        var p=payment(event,n(a,"payment_id"));
        var delta=d(a,"delta");
        var kind=(String)a.get("kind");
        var currency=(String)p.get("currency");
        if(net(event,n(p,"id")).add(delta).signum()<0)throw new IllegalArgumentException("Insufficient remaining gift balance.");
        if("CASH".equals(p.get("method"))){
            long shift="REFUND".equals(kind)?n(a,"refund_shift_id"):n(p,"shift_id");
            if(!"OPEN".equals(shift(event,shift).get("status")) || expected(event,shift,currency).add(delta).signum()<0)
                throw new IllegalArgumentException("Open shift with sufficient cash required.");
            movement(event,shift,currency,delta,kind,n(a,"id"));
        }
        ledger(event,n(p,"id"),n(a,"id"),currency,delta,d(p,"fx"),kind,actor);
        receipt(event,n(p,"gift_id"));
    }

    public void requestAmendment(long event,long actor,long payment,String direction,String amount,String reason){
        weddings.state(weddings.lock(event,actor,"OWNER"),"COMPLETED","ARCHIVED");
        var p=payment(event,payment);
        if("CASH".equals(p.get("method")) || !"CONFIRMED".equals(p.get("status")))
            throw new IllegalArgumentException("Post-close amendments support confirmed digital recording errors only.");
        var delta=Rules.money(amount,(String)p.get("currency"),true);
        if(Rules.choice(direction,"INCREASE","DECREASE").equals("DECREASE"))delta=delta.negate();
        if(net(event,payment).add(delta).signum()<0)throw new IllegalArgumentException("Correction exceeds the remaining payment.");
        var report=db.one("SELECT id FROM event_final_report WHERE event_id=? ORDER BY id DESC LIMIT 1",event);
        long id=db.insert("""
                INSERT INTO adjustment(event_id,payment_id,kind,delta,reason,requested_by,prior_report_id)
                VALUES(?,?,'CORRECTION',?,?,?,?)
                """,event,payment,delta,Rules.text(reason,500),actor,report.get("id"));
        EventDecisionPolicy.capture(db,event,"AMENDMENT",id,1,actor,null);
        weddings.auditTarget(event,actor,"AMENDMENT_REQUESTED",Long.toString(id),"ADJUSTMENT",id);
    }

    public void decideAmendment(long event,long actor,long id,boolean approve,String reason){
        weddings.state(weddings.lock(event,actor,"FINANCE","MANAGER"),"COMPLETED","ARCHIVED");
        var a=db.one("SELECT * FROM adjustment WHERE event_id=? AND id=? AND prior_report_id IS NOT NULL",event,id);
        if(n(a,"requested_by")==actor)throw new IllegalArgumentException("A separate reviewer is required.");
        String decision=approve?"APPROVED":"REJECTED";
        reason=Rules.text(reason,500);
        if(decision.equals(a.get("status")) && Objects.equals(actor,a.get("reviewed_by")) && reason.equals(a.get("decision_reason")))return;
        if(!"PENDING".equals(a.get("status")))throw new IllegalArgumentException("Amendment already resolved.");
        long prior=n(a,"prior_report_id");
        if(approve){
            var current=db.one("SELECT id FROM event_final_report WHERE event_id=? ORDER BY id DESC LIMIT 1",event);
            if(n(current,"id")!=prior)throw new IllegalArgumentException("The referenced final report has been superseded.");
            if("CASH".equals(payment(event,n(a,"payment_id")).get("method")))throw new IllegalArgumentException("Cash cannot be amended after closure.");
            if(!EventDecisionPolicy.vote(db,event,"AMENDMENT",id,actor,true,reason,Long.toString(prior)))return;
            postAdjustment(event,a,actor);
        }else if(!EventDecisionPolicy.vote(db,event,"AMENDMENT",id,actor,false,reason,null))return;
        db.update("UPDATE adjustment SET status=?,reviewed_by=?,decision_reason=?,decided_at=now() WHERE id=?",decision,actor,reason,id);
        // Closing balance uses this audit entry to identify exactly the new immutable financial revision.
        AuditTrail.record(db,event,actor,"ADJUSTMENT_REVIEWED",id+" / post-close "+decision,"ADJUSTMENT",id,approve?"SUCCESS":"REJECTED",Map.of("status",a.get("status")),Map.of("status",decision),reason);
        if(approve)weddings.snapshot(event,actor,prior,id);
    }

    public void cancelOutstanding(long event,long actor,long id,String reason){
        cancelOutstanding(event,actor,id,null,reason);
    }
    public void cancelOutstanding(long event,long actor,long id,Long gift,String reason){
        lockAdjustment(event,actor);
        var a=requesterAdjustment(event,actor,id);
        if(gift!=null && !db.exists("SELECT id FROM payment WHERE event_id=? AND gift_id=? AND id=?",event,gift,a.get("payment_id")))
            throw new IllegalArgumentException("Payment does not belong to this gift.");
        reason=Rules.text(reason,500);
        if("CANCELLED".equals(a.get("status")) && Objects.equals(actor,a.get("withdrawn_by")) && reason.equals(a.get("decision_reason")))return;
        withdraw(event,actor,a,reason);
    }
    private Map<String,Object> requesterAdjustment(long event,long actor,long id){
        var a=db.one("SELECT * FROM adjustment WHERE event_id=? AND id=? AND prior_report_id IS NULL",event,id);
        if(!Objects.equals(actor,a.get("requested_by")))throw new org.springframework.security.access.AccessDeniedException("Only the requester may withdraw.");
        return a;
    }
    private void withdraw(long event,long actor,Map<String,Object> a,String reason){
        if(!"PENDING".equals(a.get("status")))throw new IllegalArgumentException("Only undecided requests can be withdrawn.");
        db.update("UPDATE adjustment SET status='CANCELLED',withdrawn_by=?,decision_reason=?,decided_at=now() WHERE id=?",actor,reason,a.get("id"));
        AuditTrail.record(db,event,actor,"ADJUSTMENT_WITHDRAWN","Pending request withdrawn","ADJUSTMENT",a.get("id"),"CANCELLED",Map.of("status","PENDING"),Map.of("status","CANCELLED"),reason);
    }

    public void flagRefund(long event,long actor,long id,String reason){
        weddings.state(weddings.lock(event,actor,"OWNER","MANAGER","FINANCE","CASHIER"),"ACTIVE","RECONCILING");
        var a=db.one("SELECT * FROM adjustment WHERE event_id=? AND id=? AND kind='REFUND' AND status='AUTHORIZED'",event,id);
        if("CASHIER".equals(access.eventRole(event,actor)) && n(a,"requested_by")!=actor)
            throw new org.springframework.security.access.AccessDeniedException("Only your own refund can be flagged.");
        long inquiry=db.insert("INSERT INTO refund_inquiry(event_id,adjustment_id,opened_by,reason) VALUES(?,?,?,?)",event,id,actor,Rules.text(reason,500));
        weddings.auditTarget(event,actor,"REFUND_EXECUTION_FLAGGED",Long.toString(inquiry),"REFUND_INQUIRY",inquiry);
    }

    public void resolveRefund(long event,long actor,long inquiry,String outcome,String reason){
        weddings.state(weddings.lock(event,actor,"OWNER","FINANCE","MANAGER"),"ACTIVE","RECONCILING");
        var r=db.one("SELECT * FROM refund_inquiry WHERE event_id=? AND id=? AND outcome IS NULL",event,inquiry);
        if(n(r,"opened_by")==actor)throw new IllegalArgumentException("A separate reviewer must resolve the refund investigation.");
        Rules.choice(outcome,"NOT_RETURNED","RESUME");
        reason=Rules.text(reason,500);
        if("NOT_RETURNED".equals(outcome)){
            if(db.update("UPDATE adjustment SET status='CANCELLED' WHERE id=? AND event_id=? AND status='AUTHORIZED'",
                    r.get("adjustment_id"),event)!=1)throw new IllegalArgumentException("Refund is no longer reserved.");
        }
        db.update("UPDATE refund_inquiry SET outcome=?,reviewed_by=?,decision_reason=?,decided_at=now() WHERE id=?",outcome,actor,reason,inquiry);
        AuditTrail.record(db,event,actor,"REFUND_INVESTIGATION_RESOLVED","Refund investigation resolved","REFUND_INQUIRY",inquiry,"SUCCESS",null,Map.of("status",outcome),reason);
    }

    public void executeRefund(long event,long actor,long id,String reference){
        weddings.state(weddings.lock(event,actor,"OWNER","MANAGER","FINANCE","CASHIER"),"ACTIVE","RECONCILING");
        var a=db.one("SELECT * FROM adjustment WHERE event_id=? AND id=? AND kind='REFUND'",event,id);
        reference=Rules.text(reference,160);
        if(a.get("refund_shift_id")!=null){
            var shift=shift(event,n(a,"refund_shift_id"));
            if(n(shift,"user_id")!=actor)throw new org.springframework.security.access.AccessDeniedException("Only the paying cashier may confirm return.");
        }else access.require(event,actor,"OWNER","MANAGER","FINANCE");
        if("APPROVED".equals(a.get("status")) && Objects.equals(actor,a.get("executed_by"))
                && reference.equals(a.get("execution_reference")))return;
        if(!"AUTHORIZED".equals(a.get("status")))throw new IllegalArgumentException("Independent refund authorization required.");
        if(db.exists("SELECT id FROM refund_inquiry WHERE event_id=? AND adjustment_id=? AND outcome IS NULL",event,id))
            throw new IllegalArgumentException("Execution is frozen while a reviewer investigates the refund.");
        postAdjustment(event,a,actor);
        db.update("UPDATE adjustment SET status='APPROVED',executed_by=?,executed_at=now(),execution_reference=? WHERE id=?",
                actor,reference,id);
        weddings.auditTarget(event,actor,"REFUND_EXECUTED",Long.toString(id),"ADJUSTMENT",id);
    }
    public void handover(long event,long actor,String currency,String amount,String recipient){
        custody.request(event,actor,null,null,null,recipient,currency,amount,null,null);
    }
    public void reviewHandover(long event,long actor,long id,boolean approve){custody.review(event,actor,id,approve);}
    private void requireClearShift(long s){
        if(db.exists("SELECT id FROM handover WHERE (shift_id=? OR destination_shift=?) AND status='PENDING'",s,s)||db.exists("SELECT a.id FROM adjustment a JOIN payment p ON p.id=a.payment_id WHERE a.status IN ('PENDING','AUTHORIZED') AND (p.shift_id=? OR a.refund_shift_id=?)",s,s))throw new IllegalArgumentException("Resolve pending cash operations first");
    }

    public void recoverShift(long event,long actor,long id,String usd,String khr,String reason,String custodian){
        weddings.state(weddings.lock(event,actor,"OWNER","MANAGER","FINANCE"),"ACTIVE","RECONCILING");
        var s=shift(event,id);
        if("CLOSED".equals(s.get("status")) || n(s,"user_id")==actor)
            throw new IllegalArgumentException("Use recovery only for an unclosed shift belonging to another cashier.");
        requireClearShift(id);
        long request=db.insert("""
                INSERT INTO shift_recovery(event_id,shift_id,requested_by,actual_usd,actual_khr,
                    expected_usd,expected_khr,reason,custodian,prior_status,prior_recount) VALUES(?,?,?,?,?,?,?,?,?,?,?)
                """,event,id,actor,Rules.money(usd,"USD",false),Rules.money(khr,"KHR",false),
                expected(event,id,"USD"),expected(event,id,"KHR"),Rules.text(reason,500),Rules.text(custodian,120),s.get("status"),s.get("recount_requested"));
        db.update("UPDATE cashier_shift SET status='REVIEW',recount_requested=false WHERE id=?",id);
        EventDecisionPolicy.capture(db,event,"RECOVERY",request,1,actor,n(s,"user_id"));
        weddings.auditTarget(event,actor,"SHIFT_RECOVERY_REQUESTED",Long.toString(request),"SHIFT_RECOVERY",request);
    }

    public void decideRecovery(long event,long actor,long id,boolean approve,String reason){
        weddings.state(weddings.lock(event,actor,"OWNER","MANAGER","FINANCE"),"ACTIVE","RECONCILING");
        var r=db.one("SELECT * FROM shift_recovery WHERE event_id=? AND id=?",event,id);
        long shift=n(r,"shift_id");
        if(n(r,"requested_by")==actor || n(shift(event,shift),"user_id")==actor)
            throw new IllegalArgumentException("A reviewer independent of the cashier and counter is required.");
        reason=Rules.text(reason,500);
        var decision=approve?"APPROVED":"REJECTED";
        if(decision.equals(r.get("status")) && Objects.equals(actor,r.get("reviewed_by")) && reason.equals(r.get("decision_reason")))return;
        if(!"PENDING".equals(r.get("status")))throw new IllegalArgumentException("Recovery already resolved.");
        if(!EventDecisionPolicy.vote(db,event,"RECOVERY",id,actor,approve,reason,Long.toString(shift)))return;
        if(approve){
            requireClearShift(shift);
            db.update("""
                    INSERT INTO shift_count(event_id,shift_id,counted_by,counted_at,expected_usd,expected_khr,actual_usd,actual_khr,reason)
                    SELECT event_id,shift_id,requested_by,created_at,expected_usd,expected_khr,actual_usd,actual_khr,reason FROM shift_recovery WHERE id=?
                    """,id);
            db.update("""
                    UPDATE cashier_shift SET actual_usd=?,actual_khr=?,variance_usd=?,variance_khr=?,reason=?,closing_custodian=?,
                    status='CLOSED',reviewed_by=?,closed_at=now(),recount_requested=false WHERE id=?
                    """,r.get("actual_usd"),r.get("actual_khr"),d(r,"actual_usd").subtract(d(r,"expected_usd")),
                    d(r,"actual_khr").subtract(d(r,"expected_khr")),r.get("reason"),r.get("custodian"),actor,shift);
            weddings.auditTarget(event,actor,"SHIFT_COUNTED",shift+" / controlled close "+id,"SHIFT",shift);
        }else{
            db.update("UPDATE cashier_shift SET status=?,recount_requested=? WHERE id=?",r.get("prior_status"),r.get("prior_recount"),shift);
        }
        db.update("UPDATE shift_recovery SET status=?,reviewed_by=?,decision_reason=?,reviewed_at=now() WHERE id=?",decision,actor,reason,id);
        AuditTrail.record(db,event,actor,"SHIFT_RECOVERY_REVIEWED","Recovery reviewed","SHIFT_RECOVERY",id,decision.equals("REJECTED")?"REJECTED":"SUCCESS",Map.of("status","PENDING"),Map.of("status",decision),reason);
    }

    public void close(long event,long actor,String usd,String khr,String reason){
        close(event,actor,usd,khr,reason,null,null);
    }
    public void close(long event,long actor,String usd,String khr,String reason,Long holder,String destination){
        submitCount(event,actor,Rules.money(usd,"USD",false),Rules.money(khr,"KHR",false),reason,null,null,holder,destination);
    }

    public void closeWithNotes(long event,long actor,BanknoteCount count,String reason){
        closeWithNotes(event,actor,count,reason,null,null);
    }
    public void closeWithNotes(long event,long actor,BanknoteCount count,String reason,Long holder,String destination){
        var usd=count.tally("USD");
        var khr=count.tally("KHR");
        submitCount(event,actor,usd.total(),khr.total(),reason,usd,khr,holder,destination);
    }

    private void submitCount(long event,long actor,BigDecimal u,BigDecimal k,String reason,
                             BanknoteCount.Tally usd,BanknoteCount.Tally khr,Long holder,String destination){
        var eventPolicy=weddings.lock(event,actor,"OWNER","MANAGER","CASHIER");
        weddings.state(eventPolicy,"ACTIVE","RECONCILING");long s=n(db.one("SELECT id FROM cashier_shift WHERE event_id=? AND user_id=? AND (status='OPEN' OR (status='REVIEW' AND recount_requested))",event,actor),"id");
        requireClearShift(s);
        destination=Rules.optional(destination,160);
        if(holder==null && destination!=null)throw new IllegalArgumentException("Choose the closing cash custodian.");
        if(holder!=null) {
            access.require(event,holder,"OWNER","MANAGER","FINANCE","CASHIER");
            if(holder!=actor && u.signum()==0 && k.signum()==0)throw new IllegalArgumentException("A handover requires a positive cash count.");
        }
        var vu=u.subtract(expected(event,s,"USD"));var vk=k.subtract(expected(event,s,"KHR"));boolean variance=vu.signum()!=0||vk.signum()!=0;reason=variance?Rules.text(reason,500):Rules.optional(reason,500);
        boolean needsReview=variance || "ALL_COUNTS".equals(eventPolicy.get("count_review"));
        long countVersion=db.insert("""
                INSERT INTO shift_count(event_id,shift_id,counted_by,expected_usd,expected_khr,actual_usd,actual_khr,
                    reason,usd_notes,khr_notes,usd_other,khr_other,holder_id,destination) VALUES(?,?,?,?,?,?,?,?,?::jsonb,?::jsonb,?,?,?,?)
                """,event,s,actor,u.subtract(vu),k.subtract(vk),u,k,reason,usd==null?null:usd.json(),
                khr==null?null:khr.json(),usd==null?null:usd.other(),khr==null?null:khr.other(),holder,destination);
        db.update("UPDATE cashier_shift SET recount_requested=false,actual_usd=?,actual_khr=?,variance_usd=?,variance_khr=?,reason=?,status=?,closed_at=CASE WHEN ? THEN NULL ELSE now() END WHERE id=?",u,k,vu,vk,reason,needsReview?"REVIEW":"CLOSED",needsReview,s);
        if(needsReview)EventDecisionPolicy.capture(db,event,"VARIANCE",s,countVersion,actor,null);
        weddings.auditTarget(event,actor,"SHIFT_COUNTED",s+" / "+vu+" USD / "+vk+" KHR","SHIFT",s);
    }
    public void acknowledgeClosingCash(long event,long actor,long count,boolean received) {
        weddings.state(weddings.lock(event,actor,"OWNER","MANAGER","FINANCE","CASHIER"),"ACTIVE","RECONCILING");
        if(!received)throw new IllegalArgumentException("Confirm that you physically received the counted cash.");
        var closing=db.one("SELECT * FROM final_shift_custody WHERE event_id=? AND count_id=?",event,count);
        if(!Objects.equals(actor,closing.get("holder_id")) || Objects.equals(actor,closing.get("counted_by")))
            throw new org.springframework.security.access.AccessDeniedException("Only the named recipient can acknowledge receiving cash.");
        int added=db.update("""
            INSERT INTO shift_custody_receipt(event_id,count_id,received_by,counted_by) VALUES(?,?,?,?)
            ON CONFLICT(count_id) DO NOTHING
            """,event,count,actor,closing.get("counted_by"));
        if(added==1)weddings.auditTarget(event,actor,"SHIFT_CASH_RECEIVED",Long.toString(count),"SHIFT_COUNT",count);
    }
    public void retainClosingCash(long event,long actor,long count,String reason,boolean retained) {
        weddings.state(weddings.lock(event,actor,"OWNER","MANAGER","CASHIER"),"ACTIVE","RECONCILING");
        var closing=db.one("SELECT * FROM final_shift_custody WHERE event_id=? AND count_id=?",event,count);
        if(!Objects.equals(actor,closing.get("counted_by")))throw new org.springframework.security.access.AccessDeniedException("Permission denied");
        if(!retained || Objects.equals(actor,closing.get("selected_holder")) || closing.get("received_at")!=null)
            throw new IllegalArgumentException("Only withdraw an unreceived handover while you still hold the counted cash.");
        int added=db.update("""
            INSERT INTO shift_custody_withdrawal(event_id,count_id,counted_by,reason) VALUES(?,?,?,?) ON CONFLICT(count_id) DO NOTHING
            """,event,count,actor,Rules.text(reason,240));
        if(added==1)weddings.auditTarget(event,actor,"SHIFT_CASH_RETAINED",Long.toString(count),"SHIFT_COUNT",count);
    }
    public void reviewShiftCount(long event,long actor,long shift,Long count,boolean approve,String reason){
        weddings.state(weddings.lock(event,actor,"OWNER","MANAGER","FINANCE"),"ACTIVE","RECONCILING");
        var version=db.one("SELECT max(id) AS latest,count(*) AS versions FROM shift_count WHERE event_id=? AND shift_id=?",event,shift);
        if((count!=null && !Objects.equals(count,version.get("latest"))) || (count==null && ((Number)version.get("versions")).longValue()>1))
            throw new IllegalArgumentException("The count has changed. Review the latest count before deciding.");
        reviewShift(event,actor,shift,approve,reason);
    }

    public void reviewShift(long event,long actor,long id,boolean approve,String reason){weddings.state(weddings.lock(event,actor,"OWNER","MANAGER","FINANCE"),"ACTIVE","RECONCILING");var s=shift(event,id);if(!s.get("status").equals("REVIEW")||n(s,"user_id")==actor||Boolean.TRUE.equals(s.get("recount_requested")) || db.exists("SELECT id FROM shift_recovery WHERE shift_id=? AND status='PENDING'",id))throw new IllegalArgumentException("Different reviewer required for pending variance");
        if(!approve)reason=Rules.text(reason,500);
        if(!EventDecisionPolicy.vote(db,event,"VARIANCE",id,actor,approve,reason,null))return;
        if(!approve){
            reason=Rules.text(reason,500);
            db.update("UPDATE cashier_shift SET recount_requested=true WHERE id=?",id);
            AuditTrail.record(db,event,actor,"SHIFT_RECOUNT_REQUESTED","Recount requested","SHIFT",id,"SUCCESS",null,null,reason);return;
        }
        db.update("UPDATE cashier_shift SET status='CLOSED',reviewed_by=?,closed_at=now() WHERE id=?",actor,id);weddings.auditTarget(event,actor,"SHIFT_VARIANCE_APPROVED",Long.toString(id),"SHIFT",id);}
}
