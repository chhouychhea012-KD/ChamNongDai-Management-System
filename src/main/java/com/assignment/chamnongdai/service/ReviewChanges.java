package com.assignment.chamnongdai.service;

import com.assignment.chamnongdai.repository.Store;
import com.assignment.chamnongdai.security.Access;
import java.util.*;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class ReviewChanges {
    private final Store db;
    private final Access access;
    private final WeddingService weddings;
    private final FinanceService finance;
    private final PlanningService planning;
    private final GiftIdentityService identity;
    private final ReviewDetailService details;
    private final PaperIntakeService paper;

    public ReviewChanges(Store db,Access access,WeddingService weddings,FinanceService finance,
                         PlanningService planning,GiftIdentityService identity,ReviewDetailService details,PaperIntakeService paper){
        this.db=db;this.access=access;this.weddings=weddings;this.finance=finance;
        this.planning=planning;this.identity=identity;this.details=details;this.paper=paper;
    }

    private static final Set<String> SUPPORTED=Set.of("PAYMENT","CORRECTION","VOID","REFUND","AMENDMENT","HANDOVER",
            "RECOVERY","BUDGET","EXPENSE","IDENTITY","ACTIVATION","PAPER","FINALIZATION");

    private boolean eligible(long event,long actor,String role,String type,long id){
        return SUPPORTED.contains(type) && db.exists("WITH "+ReviewProjection.RECORDS+"""
            , candidate AS (SELECT s.*,?::bigint audience,?::text role FROM records s WHERE event_id=? AND type=? AND id=?)
            SELECT r.id FROM candidate r WHERE
            """+ReviewProjection.ELIGIBLE,actor,role,event,type,id);
    }

    @Transactional(readOnly=true)
    public Map<String,Object> history(long event,long actor,String type,long id){
        String role=access.eventRole(event,actor);
        var history=db.rows("""
            SELECT c.id,c.maker,c.original_id,c.reason,c.created_at,u.display_name reviewer,c.proposal::text original_proposal,
                s.revised_id,s.explanation,s.submitted_at,s.proposal::text revised_proposal
            FROM review_change_request c JOIN app_user u ON u.id=c.reviewer
            LEFT JOIN review_change_submission s ON s.change_id=c.id
            WHERE c.event_id=? AND c.kind=? AND (c.original_id=? OR s.revised_id=?)
              AND (c.maker=? OR ? IN ('OWNER','MANAGER','FINANCE')) ORDER BY c.id
            """,event,type,id,id,actor,role);
        for(var item:history){
            item.put("before",db.rows("SELECT key,value FROM jsonb_each_text(?::jsonb) ORDER BY key",item.remove("original_proposal")));
            Object revised=item.remove("revised_proposal");
            item.put("after",revised==null?List.of():db.rows("SELECT key,value FROM jsonb_each_text(?::jsonb) ORDER BY key",revised));
        }
        boolean canLink=history.stream().anyMatch(r->Objects.equals(r.get("maker"),actor)
                && Objects.equals(r.get("original_id"),id) && r.get("revised_id")==null);
        return Map.of("changes",history,"canRequestChanges",eligible(event,actor,role,type,id),"canLinkRevision",canLink);
    }

    public void request(long event,long actor,String type,long id,String note){
        weddings.lock(event,actor,"OWNER","MANAGER","FINANCE");
        if(!SUPPORTED.contains(type))throw new IllegalArgumentException("This workflow uses its own revision procedure.");
        note=Rules.text(note,400);
        var previous=db.rows("SELECT reviewer,reason FROM review_change_request WHERE event_id=? AND kind=? AND original_id=?",event,type,id);
        if(!previous.isEmpty()){
            if(Objects.equals(previous.getFirst().get("reviewer"),actor) && note.equals(previous.getFirst().get("reason")))return;
            throw new IllegalArgumentException("This request has already been decided.");
        }
        if(!eligible(event,actor,access.eventRole(event,actor),type,id))throw new AccessDeniedException("You are not the assigned reviewer for this step.");
        var source=db.one("WITH "+ReviewProjection.RECORDS+" SELECT maker FROM records WHERE event_id=? AND id=? AND type=?",event,id,type);
        String snapshot=details.snapshot(event,type,id);
        switch(type){
            case "PAYMENT" -> finance.verify(event,actor,id,false,note);
            case "CORRECTION","VOID","REFUND" -> finance.reviewAdjustment(event,actor,id,false,note);
            case "AMENDMENT" -> finance.decideAmendment(event,actor,id,false,note);
            case "HANDOVER" -> finance.reviewHandover(event,actor,id,false);
            case "RECOVERY" -> finance.decideRecovery(event,actor,id,false,note);
            case "IDENTITY" -> identity.decide(event,actor,id,false,note);
            case "BUDGET","EXPENSE" -> planning.review(event,actor,type.toLowerCase(Locale.ROOT),id,false,note);
            case "ACTIVATION" -> {
                if(!EventDecisionPolicy.vote(db,event,type,id,actor,false,note,null))return;
                weddings.transition(event,actor,"PREPARING",note);
            }
            case "PAPER" -> paper.review(event,actor,id,"REJECTED",null,note);
            case "FINALIZATION" -> {
                weddings.state(weddings.lock(event,actor,"MANAGER","FINANCE"),"RECONCILING");
                if(!Objects.equals(weddings.finalTarget(event).get("id"),id))throw new IllegalArgumentException("This request has already been decided.");
                if(!EventDecisionPolicy.vote(db,event,type,id,actor,false,note,null))return;
            }
            default -> throw new IllegalArgumentException("Invalid review filter");
        }
        long change=db.insert("""
            INSERT INTO review_change_request(event_id,kind,original_id,maker,reviewer,reason,proposal)
            VALUES(?,?,?,?,?,?,?::jsonb)
            """,event,type,id,source.get("maker"),actor,note,snapshot);
        weddings.auditTarget(event,actor,"REVIEW_CHANGES_REQUESTED",type+" / "+id+" / "+change,"REVIEW_CHANGE",change);
        db.update("INSERT INTO notice_outbox(event_id,recipient,source_key,message) VALUES(?,?,?,?)",
                event,source.get("maker"),"review-change-"+change,"A reviewer requested a revised submission.");
    }

    private static java.time.LocalDate day(Map<String,Object> row,String key){
        return row.get(key)==null?null:((java.sql.Date)row.get(key)).toLocalDate();
    }

    public long revisePlanning(long event,long actor,String type,long original,String amount,String explanation){
        weddings.lock(event,actor,"OWNER","MANAGER","FINANCE");
        Rules.choice(type,"BUDGET","EXPENSE");
        var change=db.one("SELECT id,maker FROM review_change_request WHERE event_id=? AND kind=? AND original_id=?",event,type,original);
        if(!Objects.equals(actor,change.get("maker")))throw new AccessDeniedException("Only the requester may submit a revision.");
        explanation=Rules.text(explanation,240);
        boolean budget="BUDGET".equals(type);
        var old=db.one("SELECT * FROM "+(budget?"budget_allocation":"plan_expense")+" WHERE event_id=? AND id=? AND status='REJECTED'",event,original);
        String category=(String)old.get("category"),currency=(String)old.get("currency");
        var money=Rules.money(amount,currency,true);
        var prior=db.rows("SELECT revised_id,explanation,proposal->>'amount' amount FROM review_change_submission WHERE change_id=?",change.get("id"));
        if(!prior.isEmpty()){
            var row=prior.getFirst();
            if(explanation.equals(row.get("explanation")) && money.compareTo(new java.math.BigDecimal((String)row.get("amount")))==0)return (long)row.get("revised_id");
            throw new IllegalArgumentException("This revision has already been linked.");
        }
        long revised;
        if(budget){
            revised=planning.budget(event,actor,new PlanningService.Allocation(category,amount,currency,explanation,
                    day(old,"effective_from"),day(old,"effective_until")));
        }else if(old.get("source_quote")!=null){
            if(money.compareTo((java.math.BigDecimal)old.get("amount"))!=0)throw new IllegalArgumentException("The revised amount must match the signed contract.");
            revised=planning.contractExpense(event,actor,(long)old.get("source_quote"),day(old,"due_date"));
            planning.expenseState(event,actor,revised,"PENDING");
        }else{
            revised=planning.createExpense(event,actor,new PlanningService.Expense((Long)old.get("vendor_id"),category,
                    (String)old.get("description"),currency,amount,day(old,"due_date"),(String)old.get("invoice"),"PENDING",day(old,"expense_date")));
        }
        link(event,actor,type,original,revised,explanation);
        return revised;
    }

    public long revisePaper(long event,long actor,long original,String usd,String khr,String item,String fx,String explanation){
        weddings.lock(event,actor,"OWNER","MANAGER","CASHIER");
        var previous=db.one("""
            SELECT p.paper_code,p.guest_id,c.maker FROM review_change_request c JOIN paper_intake p ON p.id=c.original_id AND p.event_id=c.event_id
            WHERE c.event_id=? AND c.kind='PAPER' AND c.original_id=? AND p.state='REJECTED'
            """,event,original);
        if(!Objects.equals(actor,previous.get("maker")))throw new AccessDeniedException("Only the requester may submit a revision.");
        long revised=paper.submit(event,actor,new PaperIntakeService.Entry((String)previous.get("paper_code"),(long)previous.get("guest_id"),
                usd,khr,item,fx),original);
        link(event,actor,"PAPER",original,revised,explanation);return revised;
    }

    public long reviseFinal(long event,long actor,long original,String explanation){
        var wedding=weddings.lock(event,actor,"OWNER","MANAGER");
        explanation=Rules.text(explanation,400);
        var change=db.one("""
            SELECT c.maker,s.revised_id,s.explanation FROM review_change_request c LEFT JOIN review_change_submission s ON s.change_id=c.id
            WHERE c.event_id=? AND c.kind='FINALIZATION' AND c.original_id=?
            """,event,original);
        if(!Objects.equals(actor,change.get("maker")))throw new AccessDeniedException("Only the requester may submit a revision.");
        if(change.get("revised_id")!=null){
            if(explanation.equals(change.get("explanation")))return (long)change.get("revised_id");
            throw new IllegalArgumentException("This revision has already been linked.");
        }
        weddings.state(wedding,"RECONCILING");weddings.requireSettled(event);
        if(!Objects.equals(weddings.finalTarget(event).get("id"),original))throw new IllegalArgumentException("This request has already been decided.");
        long revised=db.insert("""
            INSERT INTO audit_log(event_id,actor_id,action,detail,target_type,target_id,correlation_id)
            VALUES(?,?,'FINAL_REVIEW_RESUBMITTED','Final review resubmitted','FINALIZATION',?,?)
            """,event,actor,Long.toString(original),com.assignment.chamnongdai.config.RequestCorrelation.current());
        EventDecisionPolicy.capture(db,event,"FINALIZATION",revised,1,actor,null);
        link(event,actor,"FINALIZATION",original,revised,explanation);return revised;
    }

    public void link(long event,long actor,String type,long original,long revised,String explanation){
        String role=access.eventRole(event,actor);
        weddings.lock(event,actor,role);
        explanation=Rules.text(explanation,400);
        var change=db.one("SELECT id,maker FROM review_change_request WHERE event_id=? AND kind=? AND original_id=?",event,type,original);
        if(!Objects.equals(actor,change.get("maker")))throw new AccessDeniedException("Only the requester may submit a revision.");
        var existing=db.rows("SELECT revised_id,explanation FROM review_change_submission WHERE change_id=?",change.get("id"));
        if(!existing.isEmpty()){
            if(Objects.equals(revised,existing.getFirst().get("revised_id")) && explanation.equals(existing.getFirst().get("explanation")))return;
            throw new IllegalArgumentException("This revision has already been linked.");
        }
        if(original==revised || !db.exists("WITH "+ReviewProjection.RECORDS+"""
            SELECT r.id FROM records r JOIN review_change_request c ON c.id=? WHERE r.event_id=c.event_id AND r.type=c.kind
            AND r.id=? AND r.maker=c.maker AND r.state='PENDING' AND r.opened>=c.created_at
            AND NOT EXISTS(SELECT 1 FROM review_change_submission s WHERE s.event_id=r.event_id AND s.kind=r.type AND s.revised_id=r.id)
            """,change.get("id"),revised))throw new IllegalArgumentException("Choose a fresh pending submission for the same target.");
        String value=details.snapshot(event,type,revised);
        String[] keys=switch(type){
            case "PAYMENT","IDENTITY" -> new String[]{"gift_id"};
            case "CORRECTION","VOID","REFUND","AMENDMENT" -> new String[]{"payment_id"};
            case "HANDOVER" -> new String[]{"shift_id","source_account"};
            case "RECOVERY" -> new String[]{"shift_id"};
            case "BUDGET" -> new String[]{"category","currency"};
            case "EXPENSE" -> new String[]{"vendor_id","category","source_quote","invoice"};
            case "ACTIVATION" -> new String[]{"review_kind"};
            case "PAPER" -> new String[]{"paper_code","guest_id"};
            case "FINALIZATION" -> new String[]{};
            default -> throw new IllegalArgumentException("Invalid review filter");
        };
        String matches=Arrays.stream(keys).map(k->"(c.proposal->'"+k+"') IS NOT DISTINCT FROM (r.proposal->'"+k+"')").collect(java.util.stream.Collectors.joining(" AND "));
        if((keys.length>0 && !db.exists("SELECT c.id FROM review_change_request c CROSS JOIN (SELECT ?::jsonb AS proposal) r WHERE c.id=? AND "+matches,value,change.get("id")))
                || "PAPER".equals(type) && !db.exists("SELECT id FROM paper_intake WHERE event_id=? AND replaces_id=? AND id=?",event,original,revised)
                || "FINALIZATION".equals(type) && !db.exists("SELECT id FROM audit_log WHERE event_id=? AND id=? AND action='FINAL_REVIEW_RESUBMITTED' AND target_id=?",event,revised,Long.toString(original))
                || "PAYMENT".equals(type) && !db.exists("SELECT new_id FROM payment_replacement WHERE event_id=? AND source_id=? AND new_id=?",event,original,revised))
            throw new IllegalArgumentException("Choose a fresh pending submission for the same target.");
        db.update("""
            INSERT INTO review_change_submission(change_id,event_id,kind,revised_id,actor_id,explanation,proposal)
            VALUES(?,?,?,?,?,?,?::jsonb)
            """,change.get("id"),event,type,revised,actor,explanation,value);
        weddings.auditTarget(event,actor,"REVIEW_REVISION_SUBMITTED",type+" / "+original+" / "+revised,type,revised);
        db.update("""
            INSERT INTO notice_outbox(event_id,recipient,source_key,message)
            SELECT event_id,reviewer,'review-revised-'||id,'A revised submission is ready for independent review.'
            FROM review_change_request WHERE id=?
            """,change.get("id"));
    }
}
