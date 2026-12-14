package com.assignment.chamnongdai.service;

import com.assignment.chamnongdai.repository.Store;
import java.math.*;
import java.time.LocalDate;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class BillingService {
    public record Quote(long plan,String code,String details,String period,String currency,BigDecimal price,BigDecimal total,
                        String promotion,Long promotionId,int events,int guests,int staff,int exports,int trialDays,int invoiceDays,
                        List<String> included,List<String> excluded,List<String> removed) {}
    private final Store db;
    private final PlatformService platform;
    private final boolean manual;
    public BillingService(Store db,PlatformService platform,@Value("${APP_MANUAL_BILLING:false}") boolean manual) {
        this.db=db;this.platform=platform;this.manual=manual;
    }
    public boolean manual() {return manual;}
    public List<String> availableFeatures(long space,long actor) {
        owner(space,actor,false);
        return PlanEntitlements.effective(db,space);
    }
    private static long number(Map<String,Object> row,String key) {return ((Number)row.get(key)).longValue();}
    public Map<String,Object> owner(long space,long user,boolean edit) {
        var rows=db.rows("SELECT id,name,archived FROM workspace WHERE id=? AND owner_id=?"+(edit?" FOR UPDATE":""),space,user);
        if(rows.isEmpty()) throw new AccessDeniedException("Billing requires workspace ownership.");
        if(edit && (Boolean)rows.getFirst().get("archived")) throw new IllegalArgumentException("This workspace is archived.");
        return rows.getFirst();
    }
    public Map<String,Object> current(long space,long user) {
        owner(space,user,false);
        var result=db.rows("""
            SELECT s.*,p.code,CASE WHEN s.status IN ('ACTIVE','TRIAL') AND s.ends_at<=now() THEN 'EXPIRED' ELSE s.status END AS effective_status
            FROM workspace_subscription s JOIN plan_version p ON p.id=s.plan_id WHERE s.workspace_id=?
            """,space);
        if(!result.isEmpty() && !List.of("EXPIRED","CANCELLED").contains(result.getFirst().get("effective_status"))) return result.getFirst();
        var overdue=db.rows("""
            SELECT p.code,'PAST_DUE' AS effective_status,i.due_at AS ends_at,NULL AS cancelled_at FROM billing_invoice i JOIN plan_version p ON p.id=i.plan_id
            WHERE workspace_id=? AND status='OPEN' AND due_at<=now()
            """,space);
        return !overdue.isEmpty()?overdue.getFirst():(result.isEmpty()?null:result.getFirst());
    }
    public List<Map<String,Object>> invoices(long space,long user) {
        owner(space,user,false);
        return db.rows("SELECT i.*,p.code FROM billing_invoice i JOIN plan_version p ON p.id=i.plan_id WHERE workspace_id=? ORDER BY i.id DESC",space);
    }
    public void invoiceDownloaded(long space,long actor,long invoice){
        invoice(space,actor,invoice);
        db.one("SELECT id FROM app_user WHERE id=? AND enabled AND lifecycle='ACTIVE' FOR SHARE",actor);
        AuditTrail.workspace(db,space,actor,"INVOICE_DOWNLOADED","BILLING_INVOICE",invoice,"SUCCESS",
                ExportAudit.detail("BILLING_INVOICE","PDF",1,Map.of("invoice",invoice)),null,null,null);
    }
    public Map<String,Object> invoice(long space,long user,long invoice) {
        owner(space,user,false);
        return db.one("""
            SELECT i.*,p.code,p.period,p.details,s.name,b.reference AS payment_reference,b.created_at AS paid_at
            FROM billing_invoice i JOIN workspace s ON s.id=i.workspace_id
            JOIN plan_version p ON p.id=i.plan_id LEFT JOIN billing_payment b ON b.invoice_id=i.id WHERE i.id=? AND i.workspace_id=?
            """,invoice,space);
    }
    public Quote quote(long space,long user,long plan,String promotion) {
        owner(space,user,false);
        var choice=db.one("SELECT *,array_to_string(optional_features,',') AS features FROM plan_version WHERE id=? AND published_at IS NOT NULL AND retired_at IS NULL",plan);
        var price=(BigDecimal)choice.get("price");
        var currency=(String)choice.get("currency");
        String coupon=promotion==null?"":promotion.strip().toUpperCase(Locale.ROOT);
        Long promo=null; BigDecimal total=price;
        if(!coupon.isEmpty()) {
            var candidates=db.rows("""
                SELECT * FROM billing_promotion p WHERE code=? AND plan_id=? AND expires_at>=(now() AT TIME ZONE 'Asia/Phnom_Penh')::date
                AND (SELECT count(*) FROM promotion_redemption r WHERE r.promotion_id=p.id)<max_uses
                AND NOT EXISTS(SELECT 1 FROM promotion_redemption r WHERE r.promotion_id=p.id AND r.workspace_id=?)
                FOR UPDATE
                """,coupon,plan,space);
            if(candidates.isEmpty()) throw new IllegalArgumentException("Promotion is unavailable for this plan.");
            var p=candidates.getFirst(); promo=number(p,"id");
            total=price.multiply(BigDecimal.valueOf(100-number(p,"discount"))).movePointLeft(2).setScale(currency.equals("USD")?2:0,RoundingMode.HALF_UP);
        }
        var included=PlanEntitlements.decode((String)choice.get("features"));
        var excluded=PlanEntitlements.CATALOG.stream().filter(f->!included.contains(f)).toList();
        var current=PlanEntitlements.effective(db,space);
        return new Quote(plan,(String)choice.get("code"),(String)choice.get("details"),(String)choice.get("period"),currency,
            price,total,coupon,promo,(int)choice.get("event_limit"),(int)choice.get("guest_limit"),(int)choice.get("staff_limit"),(int)choice.get("export_limit"),(int)choice.get("trial_days"),(int)choice.get("invoice_due_days"),
            included,excluded,excluded.stream().filter(current::contains).toList());
    }
    public long checkout(long space,long user,long plan,String promotion,UUID key,BigDecimal agreed,boolean consent) {
        return order(space,user,plan,promotion,key,agreed,consent,null,null);
    }
    public record Term(long invoice,java.time.Instant ends) {}
    public Term paidTerm(long space,long user) {
        owner(space,user,false);
        var terms=db.rows("""
            SELECT i.id,s.ends_at FROM workspace_subscription s JOIN billing_invoice i ON i.id=s.invoice_id
            WHERE s.workspace_id=? AND s.status='ACTIVE' AND i.total>0 AND s.ends_at>now()
            """,space);
        return terms.isEmpty()?null:new Term(number(terms.getFirst(),"id"),((java.sql.Timestamp)terms.getFirst().get("ends_at")).toInstant());
    }
    public long schedule(long space,long user,long plan,String promotion,UUID key,BigDecimal agreed,boolean consent,long term,java.time.Instant effective) {
        if(effective==null)throw new IllegalArgumentException("Review the effective date again.");
        return order(space,user,plan,promotion,key,agreed,consent,term,effective);
    }
    private long order(long space,long user,long plan,String promotion,UUID key,BigDecimal agreed,boolean consent,Long term,java.time.Instant effective) {
        owner(space,user,true);
        if(!consent) throw new IllegalArgumentException("Consent to the displayed plan and amount is required.");
        String coupon=promotion==null?"":promotion.strip().toUpperCase(Locale.ROOT);
        var prior=db.rows("""
            SELECT i.id,i.plan_id,i.total,coalesce(p.code,'') AS coupon,i.consented_by,i.preceding_invoice,i.effective_at FROM billing_invoice i
            LEFT JOIN billing_promotion p ON p.id=i.promotion_id WHERE i.workspace_id=? AND i.request_key=?
            """,space,key);
        if(!prior.isEmpty()) {
            var row=prior.getFirst();
            if(number(row,"plan_id")!=plan || number(row,"consented_by")!=user || !coupon.equals(row.get("coupon"))
                || !Objects.equals(row.get("preceding_invoice"),term) || !Objects.equals(row.get("effective_at"),effective==null?null:java.sql.Timestamp.from(effective))
                || agreed.compareTo((BigDecimal)row.get("total"))!=0) throw new IllegalArgumentException("Request key already used for different terms.");
            return number(row,"id");
        }
        if(db.exists("SELECT id FROM billing_invoice WHERE workspace_id=? AND status IN ('OPEN','SCHEDULED')",space)) throw new IllegalArgumentException("Resolve the open invoice or scheduled change first.");
        if(term!=null) {
            Term current=paidTerm(space,user);
            if(current==null || current.invoice!=term || !current.ends.equals(effective))throw new IllegalArgumentException("Review the effective date again.");
        } else if(db.exists("""
            SELECT s.workspace_id FROM workspace_subscription s JOIN billing_invoice i ON i.id=s.invoice_id
            WHERE s.workspace_id=? AND (s.ends_at IS NULL OR s.ends_at>now()) AND i.total>0 AND s.status='ACTIVE'
            """,space)) throw new IllegalArgumentException("Plan changes are available after the current paid term.");
        Quote q=quote(space,user,plan,promotion);
        if(q.total.compareTo(agreed)!=0) throw new IllegalArgumentException("Plan price changed. Preview the plan again.");
        if(q.total.signum()>0 && !manual) throw new IllegalArgumentException("Paid checkout is unavailable.");
        long id=db.insert("""
            INSERT INTO billing_invoice(workspace_id,plan_id,request_key,consented_by,currency,subtotal,total,promotion_id,status,due_at,preceding_invoice,effective_at)
            VALUES(?,?,?,?,?,?,?,?,?,CASE WHEN ?>0 AND ? THEN now()+make_interval(days=>?) END,?,?)
            """,space,plan,key,user,q.currency,q.price,q.total,q.promotionId,term==null?"OPEN":"SCHEDULED",
            q.invoiceDays,term==null,q.invoiceDays,term,effective==null?null:java.sql.Timestamp.from(effective));
        if(q.promotionId!=null) {
            // The row lock serializes reservations, including reservations from other workspaces.
            int used=((Number)db.one("SELECT count(*) AS n FROM promotion_redemption WHERE promotion_id=?",q.promotionId).get("n")).intValue();
            if(db.exists("SELECT id FROM billing_promotion WHERE id=? AND max_uses<=?",q.promotionId,used))
                throw new IllegalArgumentException("This promotion has reached its redemption limit.");
            db.update("INSERT INTO promotion_redemption(promotion_id,workspace_id,invoice_id) VALUES(?,?,?)",q.promotionId,space,id);
        }
        if(term==null && q.total.signum()==0) activate(space,plan,id,q.period);
        audit(user,term==null?"BILLING_CONSENT":"PLAN_CHANGE_SCHEDULED","BILLING_INVOICE",id);
        return id;
    }
    private void activate(long space,long plan,long invoice,String period) {
        activate(space,plan,invoice,period,null);
    }
    private void activate(long space,long plan,long invoice,String period,java.sql.Timestamp starting) {
        db.update("UPDATE billing_invoice SET status='PAID' WHERE id=? AND status='OPEN'",invoice);
        db.update("""
            INSERT INTO workspace_subscription(workspace_id,plan_id,invoice_id,status,starts_at,ends_at)
            SELECT ?,?,?,'ACTIVE',start_at,CASE ? WHEN 'MONTH' THEN start_at+interval '1 month' WHEN 'YEAR' THEN start_at+interval '1 year' ELSE NULL END
            FROM (SELECT coalesce(cast(? AS timestamptz),now()) AS start_at) dates
            ON CONFLICT(workspace_id) DO UPDATE SET plan_id=excluded.plan_id,invoice_id=excluded.invoice_id,status='ACTIVE',
            starts_at=excluded.starts_at,ends_at=excluded.ends_at,cancelled_at=NULL
            """,space,plan,invoice,period,starting);
    }
    public long trial(long space,long user,long plan,UUID request,boolean agreed) {
        owner(space,user,true);
        if(!agreed) throw new IllegalArgumentException("Confirm the trial duration and terms.");
        var retry=db.rows("SELECT id FROM billing_invoice WHERE workspace_id=? AND request_key=? AND trial AND plan_id=? AND consented_by=?",space,request,plan,user);
        if(!retry.isEmpty()) return number(retry.getFirst(),"id");
        Quote q=quote(space,user,plan,"");
        if(q.trialDays<=0 || db.exists("SELECT id FROM billing_invoice WHERE workspace_id=? AND (trial OR status='OPEN')",space))
            throw new IllegalArgumentException("This workspace is ineligible for a trial.");
        if(db.exists("SELECT workspace_id FROM workspace_subscription WHERE workspace_id=? AND status='ACTIVE' AND (ends_at IS NULL OR ends_at>now())",space))
            throw new IllegalArgumentException("An active subscription already exists.");
        long invoice=db.insert("""
            INSERT INTO billing_invoice(workspace_id,plan_id,request_key,consented_by,currency,subtotal,total,status,trial)
            VALUES(?,?,?,?,?,?,0,'PAID',true)
            """,space,plan,request,user,q.currency,q.price);
        db.update("""
            INSERT INTO workspace_subscription(workspace_id,plan_id,invoice_id,status,starts_at,ends_at)
            VALUES(?,?,?,'TRIAL',now(),now()+make_interval(days=>?)) ON CONFLICT(workspace_id) DO UPDATE SET
            plan_id=excluded.plan_id,invoice_id=excluded.invoice_id,status='TRIAL',starts_at=excluded.starts_at,ends_at=excluded.ends_at,cancelled_at=NULL
            """,space,plan,invoice,q.trialDays);
        audit(user,"BILLING_TRIAL_STARTED","BILLING_INVOICE",invoice);
        return invoice;
    }
    public void cancel(long space,long user) {
        owner(space,user,true);
        db.update("UPDATE billing_invoice SET status='VOID' WHERE workspace_id=? AND status IN ('OPEN','SCHEDULED')",space);
        // Paid time stays available until its end. Single-event terms have no automatic renewal.
        db.update("""
            UPDATE workspace_subscription s SET cancelled_at=now(),
            status=CASE WHEN (SELECT total FROM billing_invoice WHERE id=s.invoice_id)>0 AND s.ends_at>now() THEN 'ACTIVE' ELSE 'CANCELLED' END
            WHERE workspace_id=? AND cancelled_at IS NULL
            """,space);
        audit(user,"BILLING_CANCELLED","WORKSPACE",space);
    }
    public void verify(long admin,long invoice,String reference,String amount,String currency,boolean confirmed) {
        platform.authorize(admin,true);
        if(!manual || !confirmed) throw new IllegalArgumentException("Independent statement verification is required.");
        db.one("SELECT w.id FROM workspace w JOIN billing_invoice i ON i.workspace_id=w.id WHERE i.id=? FOR UPDATE OF w",invoice);
        var row=db.one("""
            SELECT i.*,p.period FROM billing_invoice i JOIN plan_version p ON p.id=i.plan_id WHERE i.id=? FOR UPDATE OF i
            """,invoice);
        long space=number(row,"workspace_id");
        if(number(row,"consented_by")==admin || db.exists("SELECT id FROM workspace WHERE id=? AND owner_id=?",space,admin))
            throw new AccessDeniedException("An independent reviewer is required.");
        if(!"OPEN".equals(row.get("status")) || ((BigDecimal)row.get("total")).compareTo(Rules.money(amount,currency,true))!=0 || !currency.equals(row.get("currency")))
            throw new IllegalArgumentException("Invoice status, amount or currency does not match.");
        db.insert("INSERT INTO billing_payment(invoice_id,amount,currency,reference,verified_by) VALUES(?,?,?,?,?)",
            invoice,row.get("total"),currency,Rules.text(reference,160),admin);
        activate(space,number(row,"plan_id"),invoice,(String)row.get("period"));
        audit(admin,"BILLING_VERIFIED","BILLING_INVOICE",invoice);
    }
    public void withdraw(long space,long user,long invoice) {
        owner(space,user,true);
        if(db.update("UPDATE billing_invoice SET status='VOID' WHERE workspace_id=? AND id=? AND status='SCHEDULED'",space,invoice)==1)
            audit(user,"PLAN_CHANGE_WITHDRAWN","BILLING_INVOICE",invoice);
    }
    public void applyDue(long space) {
        var workspace=db.one("SELECT owner_id,archived FROM workspace WHERE id=? FOR UPDATE",space);
        var due=db.rows("""
             SELECT i.*,p.period,p.invoice_due_days,s.invoice_id AS current_invoice,u.enabled FROM billing_invoice i
             JOIN plan_version p ON p.id=i.plan_id JOIN app_user u ON u.id=i.consented_by
             LEFT JOIN workspace_subscription s ON s.workspace_id=i.workspace_id
             WHERE i.workspace_id=? AND i.status='SCHEDULED' AND i.effective_at<=now() FOR UPDATE OF i
             """,space);
        if(due.isEmpty())return;
        var row=due.getFirst();
        long id=number(row,"id"),actor=number(row,"consented_by");
        boolean paid=((BigDecimal)row.get("total")).signum()>0;
        if(!Objects.equals(workspace.get("owner_id"),actor) || Boolean.TRUE.equals(workspace.get("archived")) ||
            !Boolean.TRUE.equals(row.get("enabled")) || !Objects.equals(row.get("preceding_invoice"),row.get("current_invoice")) || (paid && !manual)) {
            db.update("UPDATE billing_invoice SET status='VOID' WHERE id=?",id);
            audit(actor,"PLAN_SCHEDULE_LAPSED","BILLING_INVOICE",id);
            return;
        }
        int days=(int)row.get("invoice_due_days");
        db.update("UPDATE billing_invoice SET status='OPEN',due_at=CASE WHEN ?>0 THEN now()+make_interval(days=>?) END WHERE id=?",days,days,id);
        if(!paid)activate(space,number(row,"plan_id"),id,(String)row.get("period"),(java.sql.Timestamp)row.get("effective_at"));
        audit(actor,"PLAN_SCHEDULE_EFFECTIVE","BILLING_INVOICE",id);
    }
    public void promotion(long actor,String code,long plan,int discount,LocalDate expires,int limit) {
        platform.authorize(actor,true);
        code=Rules.text(code,40).toUpperCase(Locale.ROOT);
        if(!code.matches("[A-Z0-9_-]{3,40}") || discount<1 || discount>100 || limit<1 || expires.isBefore(LocalDate.now(java.time.ZoneId.of("Asia/Phnom_Penh"))))
            throw new IllegalArgumentException("Invalid promotion dates, discount or limit.");
        long id=db.insert("INSERT INTO billing_promotion(code,plan_id,discount,expires_at,max_uses,created_by) VALUES(?,?,?,?,?,?)",code,plan,discount,expires,limit,actor);
        audit(actor,"PROMOTION_CREATED","PROMOTION",id);
    }
    /** Record the statement evidence for a refund already settled outside the application. */
    public long recordRefund(long actor,long invoice,String reference,String currency,String amount,boolean confirmed) {
        platform.authorize(actor,true);
        if (!manual || !confirmed) throw new IllegalArgumentException("Confirm independent verification of the settled refund.");
        var payment = db.one("""
            SELECT p.id,p.amount,p.currency,i.consented_by,w.owner_id FROM billing_payment p
            JOIN billing_invoice i ON i.id=p.invoice_id JOIN workspace w ON w.id=i.workspace_id
            WHERE i.id=? FOR UPDATE OF w
            """,invoice);
        if (number(payment,"owner_id")==actor || number(payment,"consented_by")==actor)
            throw new AccessDeniedException("An independent reviewer is required.");
        if (!payment.get("currency").equals(currency)) throw new IllegalArgumentException("Refund currency must match the payment.");
        BigDecimal value = Rules.money(amount,currency,true);
        String ref = Rules.text(reference,160);
        long id = number(payment,"id");
        var previous = db.rows("SELECT id,payment_id,amount FROM billing_refund WHERE lower(reference)=lower(?)",ref);
        if (!previous.isEmpty()) {
            var row = previous.getFirst();
            if (number(row,"payment_id")==id && value.compareTo((BigDecimal)row.get("amount"))==0) return number(row,"id");
            throw new IllegalArgumentException("This refund reference already belongs to another settlement.");
        }
        var totals = db.one("SELECT coalesce(sum(amount),0) AS returned FROM billing_refund WHERE payment_id=?",id);
        if (value.add((BigDecimal)totals.get("returned")).compareTo((BigDecimal)payment.get("amount"))>0)
            throw new IllegalArgumentException("Refund exceeds the remaining payment.");
        long refund = db.insert("INSERT INTO billing_refund(payment_id,amount,reference,verified_by) VALUES(?,?,?,?)",id,value,ref,actor);
        audit(actor,"BILLING_REFUND_VERIFIED","BILLING_REFUND",refund);
        return refund;
    }

    public Map<String,Object> adminPage(long actor) {
        platform.authorize(actor,true);
        return Map.of("open",db.rows("SELECT i.*,s.name FROM billing_invoice i JOIN workspace s ON s.id=i.workspace_id WHERE i.status='OPEN' ORDER BY i.id DESC"),
            "revenue",db.rows("""
                SELECT p.currency,sum(p.amount) AS total,count(*) AS transfers,sum(r.returned) AS refunded,
                    sum(p.amount-r.returned) AS net FROM billing_payment p
                CROSS JOIN LATERAL (SELECT coalesce(sum(amount),0) AS returned FROM billing_refund WHERE payment_id=p.id) r
                GROUP BY p.currency ORDER BY p.currency
                """),
            "promotions",db.rows("SELECT p.*,v.code AS plan_code,(SELECT count(*) FROM promotion_redemption r WHERE r.promotion_id=p.id) AS used FROM billing_promotion p JOIN plan_version v ON v.id=p.plan_id ORDER BY p.id DESC"));
    }
    private void audit(long user,String action,String type,long id) {
        AuditTrail.target(db,null,user,action,Long.toString(id),type,id);
    }
}

