package com.assignment.chamnongdai.service;

import com.assignment.chamnongdai.repository.Store;
import com.assignment.chamnongdai.security.Access;
import java.util.*;
import java.util.stream.Collectors;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class EventDecisionPolicy {
    static final List<String> TYPES=List.of("PAYMENT","CORRECTION","VOID","REFUND","HANDOVER","RECOVERY","VARIANCE","IDENTITY","PAPER","ACTIVATION","FINALIZATION","AMENDMENT");
    private final Store db;
    private final WeddingService weddings;
    private final Access access;
    public EventDecisionPolicy(Store db,WeddingService weddings,Access access){this.db=db;this.weddings=weddings;this.access=access;}

    private static String array(List<Long> ids){return "{"+ids.stream().map(String::valueOf).collect(Collectors.joining(","))+"}";}
    private static List<Long> parse(String ids){return ids==null||ids.isEmpty()?List.of():Arrays.stream(ids.split(",")).map(Long::valueOf).toList();}
    private static List<Map<String,Object>> eligible(Store db,long event,String kind){
        return db.rows("""
            SELECT u.id,u.display_name,CASE WHEN u.id=w.owner_id THEN 'OWNER' ELSE m.role END role
            FROM wedding w JOIN app_user u ON u.enabled AND u.lifecycle='ACTIVE'
            LEFT JOIN event_member m ON m.event_id=w.id AND m.user_id=u.id
            WHERE w.id=? AND ((u.id=w.owner_id AND ? NOT IN ('FINALIZATION','AMENDMENT'))
            OR m.role='MANAGER' OR (m.role='FINANCE' AND ?<>'ACTIVATION')) ORDER BY u.id
            """,event,kind,kind);
    }
    static List<Long> eligibleIds(Store db,long event,String kind){
        return eligible(db,event,kind).stream().map(r->(Long)r.get("id")).toList();
    }
    public Map<String,Object> page(long event,long actor){
        access.require(event,actor,"OWNER");return Map.of("types",TYPES,"eid",event,"staff",eligible(db,event,"PAYMENT"),
                "configured",db.rows("SELECT DISTINCT ON(kind) kind,mode,array_to_string(reviewers,', ') reviewers FROM event_decision_policy WHERE event_id=? ORDER BY kind,id DESC",event));
    }
    public void configure(long event,long actor,String kind,String mode,List<Long> assigned){
        weddings.lock(event,actor,"OWNER");
        if(!TYPES.contains(kind))throw new IllegalArgumentException("Invalid review filter");
        Rules.choice(mode,"DOMAIN","SEQUENTIAL","PARALLEL");
        var ids="DOMAIN".equals(mode)?List.<Long>of():assigned;
        if(!"DOMAIN".equals(mode) && (ids.isEmpty() || ids.size()>12 || new HashSet<>(ids).size()!=ids.size()
                || !eligibleIds(db,event,kind).containsAll(ids)))throw new IllegalArgumentException("Choose different eligible reviewers in the intended order.");
        long revision=db.insert("INSERT INTO event_decision_policy(event_id,kind,mode,reviewers,actor_id) VALUES(?,?,?,?::bigint[],?)",event,kind,mode,array(ids),actor);
        weddings.auditTarget(event,actor,"REVIEW_POLICY_CONFIGURED",kind+" / "+mode,"REVIEW_POLICY",revision);
    }

    static void capture(Store db,long event,String kind,long id,long version,long maker,Long excluded){
        var policy=db.rows("SELECT id,mode,array_to_string(reviewers,',') selected FROM event_decision_policy WHERE event_id=? AND kind=? ORDER BY id DESC LIMIT 1",event,kind);
        var row=policy.isEmpty()?Map.<String,Object>of():policy.getFirst();
        boolean planning=kind.equals("BUDGET") || kind.equals("EXPENSE");
        String mode=planning?"PLANNING":(String)row.getOrDefault("mode","DOMAIN");
        var eligible=eligibleIds(db,event,kind).stream().filter(person->person!=maker && !Objects.equals(person,excluded)).toList();
        var assigned=mode.equals("DOMAIN")?eligible:parse((String)row.get("selected"));
        if(planning)assigned=parse((String)db.one("SELECT array_to_string(reviewer_ids,',') selected FROM planning_review_request WHERE event_id=? AND "+(kind.equals("BUDGET")?"budget_id":"expense_id")+"=?",event,id).get("selected"));
        if(!mode.equals("DOMAIN") && !planning && (assigned.isEmpty() || !eligible.containsAll(assigned)))
            throw new IllegalArgumentException("An active independent reviewer is required for every assigned step.");
        String proposed=ReviewDetailService.snapshot(db,event,kind,id);
        String priorSql=switch(kind){
            case "CORRECTION","VOID","REFUND","AMENDMENT" -> "SELECT a.target_gift_version,a.target_posting,a.target_net,p.currency,p.fx FROM adjustment a JOIN payment p ON p.id=a.payment_id WHERE a.event_id=? AND a.id=?";
            case "PAYMENT" -> "SELECT g.id gift_id,g.created_by original_recorder,0 posted_on_this_line FROM payment p JOIN gift g ON g.id=p.gift_id WHERE p.event_id=? AND p.id=?";
            case "IDENTITY" -> "SELECT g.guest_id,g.identity_revision,g.giver_name,g.side,g.group_label FROM gift_identity_request r JOIN effective_gift g ON g.id=r.gift_id WHERE r.event_id=? AND r.id=?";
            case "HANDOVER" -> """
                SELECT h.currency,CASE WHEN h.source_account IS NOT NULL THEN CASE WHEN h.currency='USD' THEN b.usd ELSE b.khr END
                ELSE CASE WHEN h.currency='USD' THEN s.expected_usd ELSE s.expected_khr END END AS held_before,
                h.source_account,h.shift_id FROM handover h LEFT JOIN custody_balance b ON b.id=h.source_account
                LEFT JOIN cashier_shift_balance s ON s.id=h.shift_id WHERE h.event_id=? AND h.id=?
                """;
            case "RECOVERY" -> "SELECT prior_status,expected_usd,expected_khr,shift_id FROM shift_recovery WHERE event_id=? AND id=?";
            case "VARIANCE" -> "SELECT id count_version,expected_usd,expected_khr,counted_at FROM shift_count WHERE event_id=? AND shift_id=? ORDER BY id DESC LIMIT 1";
            case "PAPER" -> "SELECT paper_code,replaces_id,recorded_fx FROM paper_intake WHERE event_id=? AND id=?";
            case "ACTIVATION" -> """
                SELECT b.id prior_attestation,b.backup_ready,b.verification_ready,b.passed_checks,b.evidence FROM readiness_attestation r
                JOIN readiness_attestation b ON b.event_id=r.event_id AND b.id<r.id AND b.review_kind='REVIEW'
                WHERE r.event_id=? AND r.id=? ORDER BY b.id DESC LIMIT 1
                """;
            case "FINALIZATION" -> "SELECT b.* FROM event_closing_balance b JOIN audit_log a ON a.event_id=b.event_id WHERE a.event_id=? AND a.id=?";
            case "BUDGET" -> """
                SELECT b.id previous_id,b.amount,b.currency,b.effective_from,b.effective_until FROM budget_allocation r JOIN budget_allocation b
                ON b.event_id=r.event_id AND b.category=r.category AND b.currency=r.currency AND b.status='APPROVED' AND b.id<r.id
                WHERE r.event_id=? AND r.id=? ORDER BY b.id DESC LIMIT 1
                """;
            case "EXPENSE" -> "SELECT vendor_id,currency,recorded_fx,source_quote FROM plan_expense WHERE event_id=? AND id=?";
            default -> throw new IllegalArgumentException("Invalid review filter");
        };
        var before=db.rows("SELECT jsonb_strip_nulls(to_jsonb(preview))::text prior FROM ("+priorSql+") preview",event,id);
        db.update("""
            INSERT INTO event_decision_target(event_id,kind,source_id,source_version,maker,policy_id,mode,reviewers,prior,proposal,evidence_files)
            VALUES(?,?,?,?,?,?,?,?::bigint[],?::jsonb,?::jsonb,?::jsonb)
            """,event,kind,id,version,maker,row.get("id"),mode,array(assigned),before.isEmpty()?null:before.getFirst().get("prior"),proposed,
                evidenceFiles(db,event,kind,id,version));
    }

    static String evidenceFiles(Store db,long event,String kind,long id,long version){
        String source=switch(kind){
            case "PAYMENT" -> "kind='PAYMENT' AND target_id=?";
            case "CORRECTION","VOID","REFUND","AMENDMENT" -> "id=(SELECT evidence_image FROM adjustment WHERE id=?)";
            case "VARIANCE" -> "kind='VARIANCE' AND target_id=?";
            case "EXPENSE" -> "kind='EXPENSE' AND target_id=?";
            default -> null;
        };
        if(source==null)return "[]";
        return (String)db.one("""
            SELECT coalesce(jsonb_agg(jsonb_build_object('type',media_type,'bytes',octet_length(content),
                  'sha256',encode(sha256(content),'hex')) ORDER BY id),'[]'::jsonb)::text files
            FROM private_image WHERE removed_at IS NULL AND event_id=? AND
            """+source,event,kind.equals("VARIANCE")?version:id).get("files");
    }

    /** Caller holds the event lock and runs all canonical eligibility/settlement checks before committing a final vote. */
    static boolean vote(Store db,long event,String kind,long id,long actor,boolean approve,String note,String evidence){
        var rows=db.rows("""
            SELECT id,maker,mode,source_version,array_to_string(reviewers,',') selected FROM event_decision_target
            WHERE event_id=? AND kind=? AND source_id=? ORDER BY source_version DESC LIMIT 1
            """,event,kind,id);
        if(rows.isEmpty())return true;
        var rule=rows.getFirst();long target=(long)rule.get("id");
        var mode=(String)rule.get("mode");
        if("PLANNING".equals(mode))throw new IllegalArgumentException("Use the planning review workflow.");
        String files=evidenceFiles(db,event,kind,id,(Long)rule.get("source_version"));
        if("DOMAIN".equals(mode)){
            db.update("INSERT INTO event_decision_vote(target_id,actor_id,approved,note,evidence_key,evidence_files) VALUES(?,?,?,?,?,?::jsonb) ON CONFLICT DO NOTHING",target,actor,approve,note,evidence,files);
            return true;
        }
        var assigned=parse((String)rule.get("selected"));var active=eligibleIds(db,event,kind);
        if(Objects.equals(actor,rule.get("maker")) || !active.contains(actor))throw new AccessDeniedException("An independent reviewer is required");
        var prior=db.rows("SELECT actor_id,approved,note,evidence_key,evidence_files::text files FROM event_decision_vote WHERE target_id=? ORDER BY decided_at,actor_id",target);
        boolean blocked=!active.containsAll(assigned);
        if(blocked && !approve){
            db.update("INSERT INTO event_decision_return(target_id,actor_id,note) VALUES(?,?,?)",target,actor,note);
            return true;
        }
        var voted=new HashSet<Long>();
        for(var v:prior){
            long uid=(long)v.get("actor_id");voted.add(uid);
            if(uid==actor){
                if(Objects.equals(approve,v.get("approved")) && Objects.equals(note,v.get("note")) && Objects.equals(evidence,v.get("evidence_key")) && files.equals(v.get("files")))return false;
                throw new IllegalArgumentException("A recorded review decision cannot be changed.");
            }
            if(approve && (!Objects.equals(evidence,v.get("evidence_key")) || !files.equals(v.get("files"))))throw new IllegalArgumentException("The reviewed evidence has changed. Request a fresh proposal.");
        }
        // An independent domain reviewer may safely return a blocked chain. Approval always requires every named reviewer.
        if(approve && blocked)throw new IllegalArgumentException("A reviewer is unavailable. Return this proposal and submit a new version.");
        if((!blocked || approve) && (!assigned.contains(actor) || mode.equals("SEQUENTIAL") && assigned.stream().filter(u->!voted.contains(u)).findFirst().orElse(-1L)!=actor))
            throw new AccessDeniedException("You are not the assigned reviewer for this step.");
        db.update("INSERT INTO event_decision_vote(target_id,actor_id,approved,note,evidence_key,evidence_files) VALUES(?,?,?,?,?,?::jsonb)",target,actor,approve,note,evidence,files);
        return !approve || voted.size()+1==assigned.size();
    }
}
