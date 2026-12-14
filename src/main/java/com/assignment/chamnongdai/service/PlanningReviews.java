package com.assignment.chamnongdai.service;

import com.assignment.chamnongdai.repository.Store;
import java.util.*;
import java.util.stream.Collectors;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PlanningReviews {
    private final Store db;
    private final WeddingService weddings;

    public PlanningReviews(Store db, WeddingService weddings) { this.db = db; this.weddings = weddings; }

    private List<Map<String,Object>> eligible(long event, boolean lockAccounts) {
        return db.rows("""
            SELECT u.id,u.display_name FROM app_user u JOIN wedding w ON w.id=?
            WHERE u.enabled AND u.lifecycle='ACTIVE' AND (u.id=w.owner_id OR EXISTS(
                SELECT 1 FROM event_member m WHERE m.event_id=w.id AND m.user_id=u.id AND m.role IN ('MANAGER','FINANCE')))
            ORDER BY u.id
            """ + (lockAccounts ? " FOR SHARE OF u" : ""), event);
    }

    private record Policy(Long id, String mode, List<Long> reviewers) {}
    private static List<Long> parseIds(String ids) {
        return ids == null || ids.isBlank() ? List.of() : Arrays.stream(ids.split(",")).map(Long::valueOf).toList();
    }
    private static String ids(List<Long> reviewers) {
        return "{" + reviewers.stream().map(String::valueOf).collect(Collectors.joining(",")) + "}";
    }
    private Policy policy(long event) {
        var rows = db.rows("""
            SELECT id,mode,array_to_string(reviewer_ids,',') AS reviewers FROM planning_review_policy
            WHERE event_id=? ORDER BY id DESC LIMIT 1
            """, event);
        if (rows.isEmpty()) return new Policy(null, "SINGLE", List.of());
        var row = rows.getFirst();
        return new Policy((Long)row.get("id"), (String)row.get("mode"), parseIds((String)row.get("reviewers")));
    }
    private List<Long> eligibleIds(long event) {
        return eligible(event,true).stream().map(r -> (Long)r.get("id")).toList();
    }

    @Transactional
    public void configure(long event, long actor, String mode, List<Long> submitted) {
        weddings.state(weddings.lock(event, actor, "OWNER"), "DRAFT", "PREPARING", "READY", "ACTIVE");
        PlanEntitlements.event(db,event,"planning");
        Rules.choice(mode, "SINGLE", "SEQUENTIAL", "PARALLEL");
        var reviewers = submitted.stream().filter(Objects::nonNull).toList();
        if ("SINGLE".equals(mode)) reviewers = List.of();
        else if (reviewers.isEmpty() || reviewers.stream().distinct().count() != reviewers.size()
                || !eligibleIds(event).containsAll(reviewers))
            throw new IllegalArgumentException("Choose different eligible reviewers in the intended order.");
        long version = db.insert("""
            INSERT INTO planning_review_policy(event_id,mode,reviewer_ids,created_by) VALUES(?,?,CAST(? AS bigint[]),?)
            """, event, mode, ids(reviewers), actor);
        weddings.auditTarget(event,actor,"PLANNING_REVIEW_POLICY_CONFIGURED","Review policy configured","PLANNING_REVIEW_POLICY",version);
    }

    // The caller holds the wedding row lock for submission, review and withdrawal.
    void snapshot(long event, long maker, String type, long id, boolean legacy) {
        var rule = legacy ? new Policy(null, "SINGLE", List.of()) : policy(event);
        var independent = eligibleIds(event).stream().filter(user -> user != maker).toList();
        var assigned = "SINGLE".equals(rule.mode) ? independent : rule.reviewers;
        if (assigned.isEmpty() || !independent.containsAll(assigned))
            throw new IllegalArgumentException("An active independent reviewer is required for every assigned step.");
        db.insert("""
            INSERT INTO planning_review_request(event_id,budget_id,expense_id,policy_id,mode,reviewer_ids)
            VALUES(?,?,?,?,?,CAST(? AS bigint[]))
            """, event, "budget".equals(type) ? id : null, "expense".equals(type) ? id : null,
            rule.id, rule.mode, ids(assigned));
        if(!legacy)EventDecisionPolicy.capture(db,event,type.toUpperCase(Locale.ROOT),id,1,maker,null);
    }

    private record Review(long id, String mode, List<Long> reviewers) {
        boolean blocked(Collection<Long> active) {
            return "SINGLE".equals(mode) ? Collections.disjoint(reviewers, active) : !active.containsAll(reviewers);
        }
        boolean turn(long actor, Set<Long> decided) {
            if (!reviewers.contains(actor) || decided.contains(actor)) return false;
            return !"SEQUENTIAL".equals(mode) || reviewers.stream().filter(id -> !decided.contains(id)).findFirst().orElse(-1L) == actor;
        }
    }
    private Review review(long event, String type, long id) {
        var rows = db.rows("""
            SELECT id,mode,array_to_string(reviewer_ids,',') AS reviewers FROM planning_review_request
            WHERE event_id=? AND ((?='budget' AND budget_id=?) OR (?='expense' AND expense_id=?))
            """, event,type,id,type,id);
        return rows.isEmpty() ? null : review(rows.getFirst());
    }
    private static Review review(Map<String,Object> row) {
        return new Review((Long)row.get("id"),(String)row.get("mode"),parseIds((String)row.get("reviewers")));
    }

    Map<String,Object> view(long event,long actor) {
        var rule = policy(event);
        var staff = eligible(event,false);
        var active = staff.stream().map(u -> (Long)u.get("id")).collect(Collectors.toSet());
        var steps = db.rows("""
            WITH requests AS (
                SELECT r.*,coalesce(b.reason,e.description) AS label,coalesce(b.status,e.status) AS status,
                       coalesce(b.requested_by,e.requested_by) AS maker,
                       row_number() over(partition by coalesce(b.status,e.status)='PENDING' order by r.id desc) AS recency
                FROM planning_review_request r LEFT JOIN budget_allocation b ON b.id=r.budget_id
                LEFT JOIN plan_expense e ON e.id=r.expense_id WHERE r.event_id=?)
            SELECT r.id,r.mode,r.budget_id,r.expense_id,r.label,r.status,r.maker,r.policy_id,
                   u.id AS reviewer,u.display_name,d.approved,d.note,d.decided_at,x.reason AS withdrawal
            FROM requests r CROSS JOIN LATERAL unnest(r.reviewer_ids) WITH ORDINALITY AS seat(user_id,position)
            JOIN app_user u ON u.id=seat.user_id LEFT JOIN planning_review_decision d ON d.request_id=r.id AND d.reviewer=u.id
            LEFT JOIN planning_review_withdrawal x ON x.request_id=r.id
            WHERE r.status='PENDING' OR r.recency<=30 ORDER BY r.id DESC,seat.position
            """,event);
        var byRequest = steps.stream().collect(Collectors.groupingBy(s -> (Long)s.get("id"),LinkedHashMap::new,Collectors.toList()));
        List<Map<String,Object>> history = new ArrayList<>();
        Set<String> hidden = new HashSet<>();
        for (var requestSteps : byRequest.values()) {
            var details = new HashMap<>(requestSteps.getFirst());
            String type = details.get("budget_id") == null ? "expense" : "budget";
            long id = (Long)details.get(type+"_id");
            var review = new Review((Long)details.get("id"),(String)details.get("mode"),
                requestSteps.stream().map(s -> (Long)s.get("reviewer")).toList());
            var voted = requestSteps.stream().filter(s -> s.get("approved") != null).map(s -> (Long)s.get("reviewer")).collect(Collectors.toSet());
            boolean blocked = review.blocked(active);
            if (blocked || !review.turn(actor,voted)) hidden.add(type+"-"+id);
            details.put("type",type);
            details.put("subjectId",id);
            details.put("steps",requestSteps);
            details.put("blocked",blocked && "PENDING".equals(details.get("status")));
            history.add(details);
        }
        return Map.of("reviewMode",rule.mode,"reviewerIds",rule.reviewers,"reviewStaff",staff,
            "reviewHistory",history,"hiddenReviewActions",hidden);
    }

    boolean record(long event, long actor, long maker, String type, long id, String status, boolean approve, String note) {
        if (actor == maker) throw new AccessDeniedException("An independent reviewer is required");
        var review = review(event,type,id);
        if (review == null && "PENDING".equals(status)) {
            snapshot(event,maker,type,id,true);
            review = review(event,type,id);
        }
        if (review == null) throw new IllegalArgumentException("This request has already been decided.");
        var votes = db.rows("SELECT reviewer,approved,note,evidence_files::text files FROM planning_review_decision WHERE request_id=?",review.id);
        String files=EventDecisionPolicy.evidenceFiles(db,event,type.toUpperCase(Locale.ROOT),id,1);
        Set<Long> decided = new HashSet<>();
        for (var vote : votes) {
            long reviewer = (Long)vote.get("reviewer");
            if (reviewer == actor) {
                if (Boolean.valueOf(approve).equals(vote.get("approved")) && Objects.equals(note,vote.get("note"))) return false;
                throw new IllegalArgumentException("A recorded review decision cannot be changed.");
            }
            decided.add(reviewer);
        }
        if (!"PENDING".equals(status)) throw new IllegalArgumentException("This request has already been decided.");
        if (!review.turn(actor,decided)) throw new AccessDeniedException("You are not the assigned reviewer for this step.");
        if (review.blocked(eligibleIds(event)))
            throw new IllegalArgumentException("A reviewer is unavailable. Withdraw this request and submit it again.");
        if(approve && votes.stream().anyMatch(vote->vote.get("files")!=null && !files.equals(vote.get("files"))))
            throw new IllegalArgumentException("The reviewed evidence has changed. Request a fresh proposal.");
        db.update("INSERT INTO planning_review_decision(request_id,reviewer,approved,note,evidence_files) VALUES(?,?,?,?,?::jsonb)",review.id,actor,approve,note,files);
        AuditTrail.record(db,event,actor,"PLANNING_REVIEW_VOTED",type+" "+id,"PLANNING_REVIEW",review.id,approve?"SUCCESS":"REJECTED",null,Map.of("status",approve?"APPROVED":"REJECTED"),note);
        return !approve || "SINGLE".equals(review.mode) || decided.size()+1 == review.reviewers.size();
    }

    @Transactional
    public void withdraw(long event,long actor,String type,long id,String reason) {
        var wedding = weddings.lock(event,actor,"OWNER","FINANCE","MANAGER");
        weddings.state(wedding,"DRAFT","PREPARING","READY","ACTIVE");
        String table = Rules.choice(type,"budget","expense").equals("budget") ? "budget_allocation" : "plan_expense";
        var row = db.one("SELECT requested_by,status FROM "+table+" WHERE event_id=? AND id=?",event,id);
        if (!Objects.equals(wedding.get("owner_id"),actor) && !Objects.equals(row.get("requested_by"),actor))
            throw new AccessDeniedException("Only the owner or maker can withdraw a blocked request.");
        var review = review(event,type,id);
        if (!"PENDING".equals(row.get("status")) || review==null || !review.blocked(eligibleIds(event)))
            throw new IllegalArgumentException("Only a pending request with an unavailable reviewer can be withdrawn.");
        db.update("INSERT INTO planning_review_withdrawal(request_id,actor,reason) VALUES(?,?,?)",review.id,actor,Rules.text(reason,400));
        db.update("UPDATE "+table+" SET status='REJECTED' WHERE event_id=? AND id=?",event,id);
        AuditTrail.record(db,event,actor,"PLANNING_REVIEW_WITHDRAWN",type+" "+id,"PLANNING_REVIEW",review.id,"CANCELLED",null,Map.of("status","REJECTED"),reason);
    }
}
