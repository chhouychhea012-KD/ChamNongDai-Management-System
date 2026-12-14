package com.assignment.chamnongdai.service;

import com.assignment.chamnongdai.repository.Store;
import com.assignment.chamnongdai.security.Access;
import java.util.*;
import java.util.stream.Collectors;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service @Transactional(readOnly=true)
public class ReviewDetailService {
    private final Store db;private final Access access;
    public ReviewDetailService(Store db,Access access){this.db=db;this.access=access;}
    private record Source(String table,String fields){}
    private static Source source(String type){
        return switch(type){
            case "PAYMENT" -> new Source("payment","gift_id,method,currency,amount,fx,receiving_account_id,statement_line_id,verified_by,decision_reason,decided_at");
            case "CORRECTION","VOID","REFUND","AMENDMENT" -> new Source("adjustment","payment_id,kind,target_gift_version,target_posting,target_net,delta,reason,evidence_note,replaces_id,reviewed_by,decision_reason,decided_at,executed_by,executed_at,prior_report_id");
            case "HANDOVER" -> new Source("handover","source_account,shift_id,destination_account,destination_shift,recipient,currency,amount,reason,acknowledged_by,acknowledged_at,confirmed_by,reviewed_at,withdrawal_reason,withdrawn_at");
            case "BUDGET" -> new Source("budget_allocation","category,currency,amount,reason,effective_from,effective_until,reviewed_by");
            case "EXPENSE" -> new Source("plan_expense","category,currency,amount,description,vendor_id,invoice,source_quote,expense_date,due_date,recorded_fx,reviewed_by,decision_note");
            case "RECOVERY" -> new Source("shift_recovery","shift_id,prior_status,expected_usd,expected_khr,actual_usd,actual_khr,reason,custodian,reviewed_by,decision_reason,reviewed_at");
            case "VARIANCE" -> new Source("cashier_shift","station_id,user_id,actual_usd,actual_khr,variance_usd,variance_khr,reason,reviewed_by,closed_at");
            case "IDENTITY" -> new Source("gift_identity_request","gift_id,previous_revision,target_guest,giver,side,group_name,reason,reviewed_by,decision_reason,reviewed_at");
            case "PAPER" -> new Source("paper_intake","paper_code,replaces_id,guest_id,usd,khr,recorded_fx,item,transcriber,reviewer,decision_note,created_at,gift_id");
            case "ACTIVATION" -> new Source("readiness_attestation","review_kind,evidence,backup_ready,verification_ready,passed_checks,checklist_version,created_at");
            case "FINALIZATION" -> new Source("audit_log","action,detail,created_at");
            default -> throw new IllegalArgumentException("Invalid review filter");
        };
    }
    String snapshot(long event,String type,long id){return snapshot(db,event,type,id);}
    static String snapshot(Store db,long event,String type,long id){
        if("FINALIZATION".equals(type))return (String)db.one("""
                SELECT (to_jsonb(b)-'event_id')::text AS value FROM event_closing_balance b
                JOIN audit_log a ON a.event_id=b.event_id WHERE a.event_id=? AND a.id=?
                """,event,id).get("value");
        Source src=source(type);
        String attributes=Arrays.stream(src.fields.split(",")).map(k->"'"+k+"',to_jsonb(t)->'"+k+"'").collect(Collectors.joining(","));
        return (String)db.one("SELECT jsonb_strip_nulls(jsonb_build_object("+attributes+"))::text AS value FROM "+src.table+" t WHERE event_id=? AND id=?",event,id).get("value");
    }

    public Map<String,Object> detail(long event,long actor,String type,long id){
        String role=access.eventRole(event,actor);Source src=source(type);
        var request=db.one("WITH "+ReviewProjection.RECORDS+" SELECT r.*,u.display_name AS maker_name FROM records r LEFT JOIN app_user u ON u.id=r.maker WHERE r.event_id=? AND r.type=? AND r.id=?",event,type,id);
        if(!Objects.equals(actor,request.get("maker")) && !Set.of("OWNER","MANAGER","FINANCE").contains(role))throw new AccessDeniedException("Review details are private");
        // Only the type-specific, explicitly listed columns may leave the source table.
        String fields=Arrays.stream(src.fields.split(",")).map(k->"to_jsonb(t)->>'"+k+"' AS "+k).collect(Collectors.joining(","));
        var attributes=db.one("SELECT "+fields+" FROM "+src.table+" t WHERE event_id=? AND id=?",event,id);
        attributes.values().removeIf(Objects::isNull);
        var decisions=Set.of("BUDGET","EXPENSE").contains(type)? db.rows("""
                SELECT r.mode,r.policy_id,r.submitted_at,u.display_name,d.approved,d.note,d.decided_at,w.reason withdrawal,jsonb_array_length(d.evidence_files) files
                FROM planning_review_request r CROSS JOIN LATERAL unnest(r.reviewer_ids) WITH ORDINALITY v(uid,pos)
                JOIN app_user u ON u.id=v.uid LEFT JOIN planning_review_decision d ON d.request_id=r.id AND d.reviewer=v.uid
                LEFT JOIN planning_review_withdrawal w ON w.request_id=r.id WHERE r.event_id=?
                  AND ((?='BUDGET' AND r.budget_id=?) OR (?='EXPENSE' AND r.expense_id=?)) ORDER BY v.pos
                """,event,type,id,type,id):List.of();
        var posting=Set.of("PAYMENT","CORRECTION","VOID","AMENDMENT","REFUND").contains(type)?db.rows("""
                SELECT id,currency,amount,kind,posted_by,created_at FROM ledger_entry WHERE event_id=?
                AND ((?='PAYMENT' AND payment_id=?) OR (?<>'PAYMENT' AND adjustment_id=?)) ORDER BY id
                """,event,type,id,type,id):List.of();
        var versions=db.rows("""
                SELECT t.id,t.source_version,t.mode,t.submitted_at,t.prior::text before_json,t.proposal::text after_json,
                    jsonb_array_length(t.evidence_files) files,
                    (SELECT string_agg(u.display_name,', ' ORDER BY x.pos) FROM unnest(t.reviewers) WITH ORDINALITY x(uid,pos)
                     JOIN app_user u ON u.id=x.uid) reviewers
                FROM event_decision_target t WHERE event_id=? AND kind=? AND source_id=? ORDER BY source_version DESC
                """,event,type,id);
        for(var version:versions){
            for(String field:List.of("before","after")){
                Object json=version.remove(field+"_json");
                version.put(field,json==null?List.of():db.rows("SELECT key,value FROM jsonb_each_text(?::jsonb) ORDER BY key",json));
            }
            version.put("votes",db.rows("""
                    SELECT u.display_name,v.approved,v.note,v.decided_at,v.evidence_key,
                        jsonb_array_length(v.evidence_files) files FROM event_decision_vote v JOIN app_user u ON u.id=v.actor_id
                    WHERE v.target_id=?
                    UNION ALL SELECT u.display_name,false,v.note,v.returned_at,NULL,0 FROM event_decision_return v
                    JOIN app_user u ON u.id=v.actor_id WHERE v.target_id=? ORDER BY decided_at
                    """,version.get("id"),version.get("id")));
        }
        return Map.of("request",request,"fields",attributes,"decisions",decisions,"posting",posting,"eid",event,"versions",versions);
    }
}
