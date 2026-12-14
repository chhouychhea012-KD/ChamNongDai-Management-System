package com.assignment.chamnongdai.service;
import com.assignment.chamnongdai.repository.Store;
import com.assignment.chamnongdai.security.Access;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
@Service
@Transactional
public class WeddingService {
    private final Store db; private final Access access;
    public WeddingService(Store db,Access access){this.db=db;this.access=access;}
    public void audit(Long event,long actor,String action,String detail){
        if(event!=null && (action.endsWith("_EXPORTED") || action.endsWith("_DOWNLOADED"))){
            auditTarget(event,actor,action,detail,"EVENT_REPORT",event);return;
        }
        db.update("INSERT INTO audit_log(event_id,actor_id,action,detail,correlation_id) VALUES(?,?,?,?,?)",event,actor,action,detail,com.assignment.chamnongdai.config.RequestCorrelation.current());}
    public void auditTarget(Long event,long actor,String action,String detail,String type,Object target){
        AuditTrail.target(db,event,actor,action,detail,type,target);
    }
    public Map<String,Object> lock(long event,long user,String... roles){
        access.require(event,user,roles); var e=db.one("SELECT * FROM wedding WHERE id=? FOR UPDATE",event);access.require(event,user,roles);
        e.put("fx",db.one("SELECT event_fx_at(?,now()) AS rate",event).get("rate"));return e;
    }
    public void state(Map<String,Object> event,String... allowed){Rules.choice((String)event.get("status"),allowed);}
    public long create(long actor,String name,String bride,String groom,String venue,LocalDate date,String fx){
        return createInWorkspace(null,actor,name,bride,groom,venue,date,fx);
    }
    long createInWorkspace(Long workspace,long actor,String name,String bride,String groom,String venue,LocalDate date,String fx){
        if(date==null)throw new IllegalArgumentException("Event date required");
        long id=db.insert("INSERT INTO wedding(workspace_id,owner_id,name,bride,groom,venue,event_date,fx) VALUES(?,?,?,?,?,?,?,?)",workspace,actor,Rules.text(name,160),Rules.text(bride,120),Rules.text(groom,120),Rules.text(venue,240),date,Rules.rate(fx));
        db.insert("INSERT INTO event_rate_history(event_id,fx,changed_by,source) VALUES(?,?,?,?)",id,Rules.rate(fx),actor,"Event setup");
        db.insert("INSERT INTO station(event_id,name) VALUES(?,?)",id,"Main reception");auditTarget(id,actor,"WEDDING_CREATED","New wedding","EVENT",id);return id;
    }
    public void edit(long id,long actor,String name,String bride,String groom,String venue,LocalDate date,String fx){
        edit(id,actor,name,bride,groom,venue,date,fx,null);
    }
    public void edit(long id,long actor,String name,String bride,String groom,String venue,LocalDate date,String fx,String reason){
        reason=Rules.optional(reason,240);
        var event = lock(id, actor, "OWNER","MANAGER");
        state(event,"DRAFT","PREPARING","READY","ACTIVE");
        if(date==null)throw new IllegalArgumentException("Event date required");
        var rate = Rules.rate(fx);
        db.update("""
                UPDATE wedding SET name=?,bride=?,groom=?,venue=?,
                ceremony_start=ceremony_start + (CAST(? AS date)-event_date)*interval '1 day',
                ceremony_end=ceremony_end + (CAST(? AS date)-event_date)*interval '1 day',
                event_date=?,fx=?,
                status=CASE WHEN status='READY' THEN 'PREPARING' ELSE status END WHERE id=?
                """,Rules.text(name,160),"WEDDING".equals(event.get("ceremony_code"))?Rules.text(bride,120):"",
                "WEDDING".equals(event.get("ceremony_code"))?Rules.text(groom,120):"",Rules.text(venue,240),date,date,date,rate,id);
        if(rate.compareTo((BigDecimal)event.get("fx"))!=0){
            db.insert("INSERT INTO event_rate_history(event_id,fx,changed_by,source) VALUES(?,?,?,?)",
                    id,rate,actor,"Wedding settings");
        }
        AuditTrail.record(db,id,actor,"WEDDING_UPDATED","Event details and accounting rate reviewed","EVENT",id,"SUCCESS",
                Map.of("rate",event.get("fx"),"status",event.get("status")),
                db.one("SELECT fx AS rate,status FROM wedding WHERE id=?",id),reason);
    }

    public void attest(long event,long actor,boolean backup,boolean verification,String evidence) {
        var e=lock(event,actor,"OWNER","MANAGER");
        state(e,"DRAFT","PREPARING","READY");
        var checks=new LinkedHashMap<>(readiness(event));
        checks.put("backup",backup);
        checks.put("verification",verification);
        long target=recordReadiness(event,actor,"REVIEW",Rules.text(evidence,500),checks);
        db.update("UPDATE wedding SET status='PREPARING' WHERE id=? AND status='READY' AND NOT (? AND ?)",event,backup,verification);
        AuditTrail.record(db,event,actor,"READINESS_REVIEWED","Readiness attested","READINESS_ATTESTATION",target,"SUCCESS",null,Map.of("backup",backup,"verification",verification),null);
    }

    private long recordReadiness(long event,long actor,String kind,String evidence,Map<String,Object> checks) {
        String passed=checks.entrySet().stream().filter(entry->Boolean.TRUE.equals(entry.getValue()))
            .map(Map.Entry::getKey).sorted().collect(java.util.stream.Collectors.joining(","));
        long review = db.insert("""
            INSERT INTO readiness_attestation(event_id,actor_id,review_kind,backup_ready,verification_ready,evidence,checklist_version,passed_checks)
            VALUES(?,?,?,?,?,?,1,?)
            """,event,actor,kind,checks.get("backup"),checks.get("verification"),evidence,passed);
        if("READY".equals(kind))EventDecisionPolicy.capture(db,event,"ACTIVATION",review,1,actor,null);
        if ("REVIEW".equals(kind) && checks.containsValue(false)) {
            db.update("""
                INSERT INTO notice_outbox(event_id,recipient,source_key,message)
                SELECT id,owner_id,'readiness-'||?::bigint,'The readiness review has unresolved checks.' FROM wedding WHERE id=?
                ON CONFLICT(recipient,source_key) DO NOTHING
                """,review,event);
        }
        return review;
    }

    public Map<String,Object> readiness(long event){
        return db.one("""
                SELECT (w.fx>0 AND (w.accept_usd OR w.accept_khr) AND w.event_date IS NOT NULL AND length(trim(w.venue))>0
                       AND NOT EXISTS (SELECT 1 FROM event_required_field rf WHERE rf.event_id=w.id AND NOT EXISTS (
                           SELECT 1 FROM ceremony_field_value v WHERE v.event_id=w.id AND v.field_id=rf.field_id AND trim(v.value)<>''))
                       AND CASE WHEN w.ceremony_code='WEDDING'  THEN length(trim(w.bride))>0 AND length(trim(w.groom))>0
                            ELSE coalesce(length(trim(w.host_name)),0)>0 END) AS details,
                       EXISTS(SELECT 1 FROM station WHERE event_id=w.id AND enabled) AS station,
                       EXISTS(SELECT 1 FROM event_member m JOIN app_user u ON m.user_id=u.id
                              WHERE m.event_id=w.id AND m.user_id<>w.owner_id AND u.enabled
                              AND m.role IN ('FINANCE','MANAGER')) AS reviewer,
                       EXISTS(SELECT 1 FROM app_user u WHERE u.id=w.owner_id AND u.enabled) AS owner,
                       coalesce((SELECT backup_ready FROM readiness_attestation WHERE event_id=w.id ORDER BY id DESC LIMIT 1),false) AS backup,
                       coalesce((SELECT verification_ready FROM readiness_attestation WHERE event_id=w.id ORDER BY id DESC LIMIT 1),false) AS verification,
                       (NOT w.scheduled_stations OR EXISTS(SELECT 1 FROM staff_schedule s JOIN app_user u ON u.id=s.staff_id AND u.enabled
                         WHERE s.event_id=w.id AND (s.staff_id=w.owner_id OR EXISTS(SELECT 1 FROM event_member m WHERE m.event_id=w.id
                         AND m.user_id=s.staff_id AND m.role IN ('MANAGER','CASHIER'))))) AS staffing
                FROM wedding w WHERE w.id=?
                """,event);
    }

    public Map<String,Object> blockers(long event){
        return db.one("""
                SELECT (SELECT count(*) FROM cashier_shift WHERE event_id=w.id AND status<>'CLOSED') AS shifts,
                       ((SELECT count(*) FROM adjustment WHERE event_id=w.id AND status IN ('PENDING','AUTHORIZED')) + (SELECT count(*) FROM gift_identity_request WHERE event_id=w.id AND status='PENDING')) AS adjustments,
                       (SELECT count(*) FROM payment WHERE event_id=w.id AND status='PENDING') AS payments,
                       ((SELECT count(*) FROM handover WHERE event_id=w.id AND status='PENDING') +
                        (SELECT count(*) FROM item_transfer t WHERE t.event_id=w.id AND NOT EXISTS(SELECT 1 FROM item_transfer_decision d WHERE d.transfer_id=t.id))) AS handovers,
                       (SELECT count(*) FROM final_shift_custody WHERE event_id=w.id AND holder_id<>counted_by AND received_at IS NULL) AS custody_receipts
                FROM wedding w WHERE w.id=?
                """,event);
    }

    void requireSettled(long event){
        if(blockers(event).values().stream().anyMatch(value -> ((Number)value).longValue()!=0)){
            throw new IllegalArgumentException("Resolve open shifts, pending payments, adjustments, refunds and handovers first.");
        }
    }

    public Map<String,Object> finalTarget(long event){
        var rows=db.rows("""
                SELECT a.id,a.actor_id,a.action,
                    EXISTS(SELECT 1 FROM review_change_request c WHERE c.event_id=a.event_id AND c.kind='FINALIZATION' AND c.original_id=a.id) AS returned,
                    (s.proposal->>'ledger_cutoff')::bigint AS proposed_ledger,(s.proposal->>'audit_cutoff')::bigint AS proposed_audit
                FROM audit_log a LEFT JOIN review_change_submission s ON s.event_id=a.event_id AND s.kind='FINALIZATION' AND s.revised_id=a.id
                WHERE a.event_id=? AND ((a.action='WEDDING_STATUS' AND a.detail LIKE '% -> RECONCILING') OR a.action='FINAL_REVIEW_RESUBMITTED')
                ORDER BY a.id DESC LIMIT 1
                """,event);
        return rows.isEmpty()?Map.of():rows.getFirst();
    }

    public void reviewFinalReport(long event,long actor){reviewFinalReport(event,actor,null,null,null);}
    public void reviewFinalReport(long event,long actor,Long request,Long ledgerCutoff,Long auditCutoff){
        state(lock(event,actor,"MANAGER","FINANCE"),"RECONCILING");
        var target=finalTarget(event);
        if(Boolean.TRUE.equals(target.get("returned")))throw new IllegalArgumentException("The requester must submit a revised final report.");
        if(Objects.equals(actor,target.get("actor_id")))throw new IllegalArgumentException("An independent reviewer is required");
        boolean revised="FINAL_REVIEW_RESUBMITTED".equals(target.get("action"));
        var current=db.one("SELECT ledger_cutoff,audit_cutoff FROM event_closing_balance WHERE event_id=?",event);
        if((request!=null && !Objects.equals(request,target.get("id")))
                || (ledgerCutoff!=null && !Objects.equals(ledgerCutoff,current.get("ledger_cutoff")))
                || (auditCutoff!=null && !Objects.equals(auditCutoff,current.get("audit_cutoff")))
                || revised && (request==null || !Objects.equals(target.get("proposed_ledger"),current.get("ledger_cutoff"))
                        || !Objects.equals(target.get("proposed_audit"),current.get("audit_cutoff"))))
            throw new IllegalArgumentException("The final review has changed. Review the latest proposal and cutoffs.");
        requireSettled(event);
        if(!target.isEmpty() && !EventDecisionPolicy.vote(db,event,"FINALIZATION",(Long)target.get("id"),actor,true,null,
                current.get("ledger_cutoff")+"/"+current.get("audit_cutoff")))return;
        snapshot(event,actor,null,null);
    }

    void snapshot(long event,long actor,Long previousReport,Long amendment){
        int inserted=db.update("""
                INSERT INTO event_final_report(event_id,usd,khr,usd_equivalent,khr_equivalent,ledger_cutoff,
                    counted_usd,counted_khr,variance_usd,variance_khr,handed_usd,handed_khr,audit_cutoff,reviewed_by,origin,central_usd,central_khr,prior_report_id,amendment_id)
                SELECT b.*,?,'REVIEWED',
                    (SELECT coalesce(sum(usd),0) FROM custody_balance WHERE event_id=b.event_id),
                    (SELECT coalesce(sum(khr),0) FROM custody_balance WHERE event_id=b.event_id),?,?
                FROM event_closing_balance b WHERE event_id=?
                ON CONFLICT(event_id,audit_cutoff) DO NOTHING
                """,actor,previousReport,amendment,event);
        if(inserted==1)auditTarget(event,actor,"FINAL_REPORT_REVIEWED","Original currencies and closing custody reviewed","EVENT_REPORT",event);
    }

    public void transition(long id,long actor,String next){ transition(id,actor,next,null); }

    public void transition(long id,long actor,String next,String reason){
        var e=lock(id,actor,"OWNER","MANAGER");
        String old=(String)e.get("status");
        switch(next){
            case "PREPARING" -> state(e,"DRAFT","READY");
            case "READY","ACTIVE" -> {
                state(e,next.equals("READY")?"PREPARING":"READY");
                // Serialize activation against account disablement as well as event membership edits.
                db.rows("""
                        SELECT u.id FROM app_user u WHERE u.id=? OR u.id IN
                          (SELECT user_id FROM event_member WHERE event_id=? AND role IN ('FINANCE','MANAGER'))
                        ORDER BY u.id FOR SHARE
                        """,e.get("owner_id"),id);
                var checks=readiness(id);
                if(checks.containsValue(false))throw new IllegalArgumentException(
                        "Complete all readiness checks, including operating procedures, staffing and an independent reviewer.");
                String decisionReason=reason==null || reason.isBlank()
                    ? (String)db.one("SELECT evidence FROM readiness_attestation WHERE event_id=? AND review_kind='REVIEW' ORDER BY id DESC LIMIT 1",id).get("evidence")
                    : Rules.text(reason,500);
                if("ACTIVE".equals(next)){
                    long ready=(Long)db.one("SELECT id FROM readiness_attestation WHERE event_id=? AND review_kind='READY' ORDER BY id DESC LIMIT 1",id).get("id");
                    if(!EventDecisionPolicy.vote(db,id,"ACTIVATION",ready,actor,true,decisionReason,null))return;
                }
                recordReadiness(id,actor,next,decisionReason,checks);
            }
            case "RECONCILING" -> {
                state(e,"ACTIVE");
                if(db.exists("SELECT id FROM paper_intake WHERE event_id=? AND state IN ('PENDING','APPROVED')",id))
                    throw new IllegalArgumentException("Resolve emergency paper entries before reconciliation");
            }
            case "COMPLETED" -> {
                access.require(id,actor,"OWNER");
                state(e,"RECONCILING");
                requireSettled(id);
                if(!db.exists("""
                        SELECT r.id FROM event_final_report r JOIN event_closing_balance b
                        ON b.event_id=r.event_id AND b.audit_cutoff=r.audit_cutoff
                        WHERE r.event_id=? AND r.reviewed_by<>? AND r.origin='REVIEWED'
                        """,id,actor))throw new IllegalArgumentException("Independent review of the current final report is required.");
            }
            case "ARCHIVED" -> {
                access.require(id,actor,"OWNER");state(e,"COMPLETED");
                reason=Rules.text(reason,500);
                requireSettled(id);
                if(!db.exists("SELECT id FROM event_final_report WHERE event_id=?",id))
                    throw new IllegalArgumentException("A final report snapshot is required.");
            }
            case "CANCELLED" -> {
                access.require(id,actor,"OWNER");state(e,"DRAFT","PREPARING","READY");
                if(db.exists("SELECT id FROM ledger_entry WHERE event_id=?",id))
                    throw new IllegalArgumentException("Recorded receipts must be reconciled.");
                requireSettled(id);
                db.update("UPDATE wedding SET cancellation_reason=? WHERE id=?",Rules.text(reason,500),id);
            }
            default -> throw new IllegalArgumentException("Unsupported transition");
        }
        db.update("UPDATE wedding SET status=? WHERE id=?",next,id);
        String detail = old + " -> " + next;
        if ("ARCHIVED".equals(next) || "CANCELLED".equals(next)) detail += " / " + reason;
        AuditTrail.record(db,id,actor,"WEDDING_STATUS",detail,"EVENT",id,"SUCCESS",Map.of("status",old),Map.of("status",next),reason);
        if("RECONCILING".equals(next))EventDecisionPolicy.capture(db,id,"FINALIZATION",(Long)finalTarget(id).get("id"),1,actor,null);
    }
    public void member(long event,long actor,String email,String role) {
        state(lock(event,actor,"OWNER"),"DRAFT","PREPARING","READY","ACTIVE","RECONCILING");
        var users=db.rows("SELECT id FROM app_user WHERE email=? AND enabled AND verified_at IS NOT NULL",Rules.text(email,254).toLowerCase(Locale.ROOT));
        if(users.isEmpty()) throw new IllegalArgumentException("The staff member must verify the invited email first");
        long target=(Long)users.getFirst().get("id");
        if(target==actor) throw new IllegalArgumentException("Owner role cannot change");
        var membership=db.rows("SELECT role FROM event_member WHERE event_id=? AND user_id=?",event,target);
        if(!membership.isEmpty()) { updateMemberRole(event,actor,target,(String)membership.getFirst().get("role"),role); return; }
        db.update("INSERT INTO event_member(event_id,user_id,role) VALUES(?,?,?)",event,target,eventRoleChoice(role));
        AuditTrail.record(db,event,actor,"MEMBER_ASSIGNED",target+" / "+role,"EVENT_MEMBER",target,"SUCCESS",null,Map.of("role",role),null);
    }

    public void changeMemberRole(long event,long actor,long target,String expected,String role) {
        state(lock(event,actor,"OWNER"),"DRAFT","PREPARING","READY","ACTIVE","RECONCILING");
        var member=db.one("""
            SELECT m.role FROM event_member m JOIN app_user u ON u.id=m.user_id AND u.enabled AND u.verified_at IS NOT NULL
            WHERE m.event_id=? AND m.user_id=?
            """,event,target);
        if(!expected.equals(member.get("role"))) throw new IllegalArgumentException("The member role has changed. Refresh the team page.");
        updateMemberRole(event,actor,target,expected,role);
    }

    private String eventRoleChoice(String role) {
        return Rules.choice(role,"MANAGER","FINANCE","CASHIER","RECEPTION","VIEWER","FAMILY_MEMBER");
    }

    private void updateMemberRole(long event,long actor,long target,String previous,String role) {
        role=eventRoleChoice(role);
        if(role.equals(previous)) return;
        checkCustodyBeforeRoleChange(event,target,role);
        requireChange(db.update("UPDATE event_member SET role=? WHERE event_id=? AND user_id=?",role,event,target));
        AuditTrail.record(db,event,actor,"MEMBER_ROLE_CHANGED",target+" / "+previous+" -> "+role,"EVENT_MEMBER",target,"SUCCESS",Map.of("role",previous),Map.of("role",role),null);
    }

    private void checkCustodyBeforeRoleChange(long event,long target,String replacement) {
        if(db.exists("SELECT 1 FROM cashier_shift WHERE event_id=? AND user_id=? AND status<>'CLOSED'",event,target))
            throw new IllegalArgumentException("Close staff shift before changing role");
        boolean canHandleItems="MANAGER".equals(replacement) || "CASHIER".equals(replacement);
        if(!canHandleItems && db.exists("""
            SELECT 1 FROM item_transfer t WHERE t.event_id=? AND ? IN (t.requested_by,t.recipient_id)
                AND NOT EXISTS(SELECT 1 FROM item_transfer_decision d WHERE d.transfer_id=t.id)
            UNION ALL SELECT 1 FROM item_custody_balance b JOIN wedding w ON w.id=b.event_id
                WHERE b.event_id=? AND b.holder=? AND b.held>0 AND w.status IN ('ACTIVE','RECONCILING')
            LIMIT 1
            """,event,target,event,target))
            throw new IllegalArgumentException("Resolve this member's item custody before revoking access.");
        if(replacement!=null && Set.of("MANAGER","FINANCE","CASHIER").contains(replacement)) return;
        boolean held=db.exists("""
            SELECT 1 FROM custody_balance b JOIN wedding w ON w.id=b.event_id
                WHERE b.event_id=? AND b.custodian_id=? AND (b.usd<>0 OR b.khr<>0) AND w.status IN ('ACTIVE','RECONCILING')
            UNION ALL SELECT 1 FROM handover h WHERE h.event_id=? AND h.status='PENDING' AND
                (h.requested_by=? OR EXISTS(SELECT 1 FROM custody_account a WHERE a.event_id=h.event_id AND
                    a.id IN (h.source_account,h.destination_account) AND a.custodian_id=?))
            UNION ALL SELECT 1 FROM final_shift_custody WHERE event_id=? AND selected_holder<>counted_by AND
                ? IN (selected_holder,counted_by) AND received_at IS NULL AND withdrawn_at IS NULL
            UNION ALL SELECT 1 FROM cashier_shift s JOIN LATERAL (
                SELECT c.holder_id FROM shift_count c WHERE c.event_id=s.event_id AND c.shift_id=s.id ORDER BY c.id DESC LIMIT 1
            ) c ON true WHERE s.event_id=? AND s.status='REVIEW' AND c.holder_id=?
            LIMIT 1
            """,event,target,event,target,target,event,target,event,target);
        if(held) throw new IllegalArgumentException("Resolve this member's cash custody before revoking access.");
    }

    public void removeMember(long event,long actor,long target) {
        lock(event,actor,"OWNER");
        var member=db.one("SELECT role FROM event_member WHERE event_id=? AND user_id=?",event,target);
        checkCustodyBeforeRoleChange(event,target,null);
        requireChange(db.update("DELETE FROM event_member WHERE event_id=? AND user_id=?",event,target));
        db.update("UPDATE staff_invitation SET status='REVOKED' WHERE event_id=? AND email=(SELECT email FROM app_user WHERE id=?) AND status='PENDING'",event,target);
        AuditTrail.record(db,event,actor,"MEMBER_REMOVED",target+" / "+member.get("role"),"EVENT_MEMBER",target,"SUCCESS",Map.of("role",member.get("role")),null,null);
    }
    public void group(long event,long actor,String name){state(lock(event,actor,"OWNER","MANAGER"),"DRAFT","PREPARING","READY","ACTIVE");name=Rules.text(name,120);if(db.exists("SELECT id FROM guest_group WHERE event_id=? AND normalize(lower(name))=normalize(lower(?))",event,name))throw new IllegalArgumentException("A group with this name already exists.");long id=db.insert("INSERT INTO guest_group(event_id,name) VALUES(?,?)",event,name);auditTarget(event,actor,"GROUP_CREATED","Guest group created","GUEST_GROUP",id);}
    public void station(long event,long actor,String name){state(lock(event,actor,"OWNER","MANAGER"),"DRAFT","PREPARING","READY","ACTIVE");name=Rules.text(name,120);requireStationName(event,null,name);
        long id=db.insert("INSERT INTO station(event_id,name) VALUES(?,?)",event,name);auditTarget(event,actor,"STATION_CREATED","Station created","STATION",id);}

    public void deleteGuest(long event, long actor, long guest) {
        state(lock(event, actor, "OWNER", "MANAGER"), "DRAFT", "PREPARING", "READY", "ACTIVE");
        if (db.exists("SELECT id FROM gift WHERE event_id=? AND guest_id=?", event, guest)) {
            throw new IllegalArgumentException("A guest with recorded gifts must stay in the directory.");
        }
        requireChange(db.update("DELETE FROM guest WHERE event_id=? AND id=?", event, guest));
        auditTarget(event,actor,"GUEST_REMOVED",Long.toString(guest),"GUEST",guest);
    }

    public void renameGroup(long event, long actor, long group, String name) {
        state(lock(event, actor, "OWNER", "MANAGER"), "DRAFT", "PREPARING", "READY", "ACTIVE");
        if(db.exists("SELECT id FROM guest_group WHERE event_id=? AND id<>? AND normalize(lower(name))=normalize(lower(?))",event,group,Rules.text(name,120)))throw new IllegalArgumentException("A group with this name already exists.");
        requireChange(db.update("UPDATE guest_group SET name=? WHERE event_id=? AND id=?",
                Rules.text(name, 120), event, group));
        auditTarget(event,actor,"GROUP_RENAMED",Long.toString(group),"GUEST_GROUP",group);
    }

    public void deleteGroup(long event, long actor, long group) {
        state(lock(event, actor, "OWNER", "MANAGER"), "DRAFT", "PREPARING", "READY", "ACTIVE");
        if (db.exists("SELECT id FROM guest WHERE event_id=? AND group_id=?", event, group)) {
            throw new IllegalArgumentException("Move the guests out of this group before deleting it.");
        }
        requireChange(db.update("DELETE FROM guest_group WHERE event_id=? AND id=?", event, group));
        auditTarget(event,actor,"GROUP_REMOVED",Long.toString(group),"GUEST_GROUP",group);
    }

    private void requireStationName(long event,Long station,String name){
        if(db.exists("SELECT id FROM station WHERE event_id=? AND id IS DISTINCT FROM ? AND lower(name)=lower(?)",event,station,name))
            throw new IllegalArgumentException("Station name and code must be unique in this event");
    }

    public void renameStation(long event, long actor, long station, String name) {
        state(lock(event, actor, "OWNER", "MANAGER"), "DRAFT", "PREPARING", "READY", "ACTIVE");
        name=Rules.text(name,120);requireStationName(event,station,name);
        requireChange(db.update("UPDATE station SET name=? WHERE event_id=? AND id=?",name,event,station));
        auditTarget(event,actor,"STATION_RENAMED",Long.toString(station),"STATION",station);
    }

    public void deleteStation(long event, long actor, long station) {
        var wedding = lock(event, actor, "OWNER", "MANAGER");
        state(wedding, "DRAFT", "PREPARING", "READY", "ACTIVE");
        if (db.exists("SELECT id FROM cashier_shift WHERE event_id=? AND station_id=?", event, station)) {
            throw new IllegalArgumentException("A station with shift history must be kept.");
        }
        if ("ACTIVE".equals(wedding.get("status")) &&
                !db.exists("SELECT id FROM station WHERE event_id=? AND id<>? AND enabled", event, station)) {
            throw new IllegalArgumentException("An active wedding needs at least one station.");
        }
        requireChange(db.update("DELETE FROM station WHERE event_id=? AND id=?", event, station));
        auditTarget(event,actor,"STATION_REMOVED",Long.toString(station),"STATION",station);
    }

    private static void requireChange(int affected) {
        if (affected != 1) throw new IllegalArgumentException("Record not found in this wedding.");
    }
    public long walkInGiver(long event, long actor, String name, String side) {
        state(lock(event, actor, "OWNER", "MANAGER", "CASHIER"), "ACTIVE");
        return guest(event, actor, null, name, "", side, null, 0, false);
    }

    public long guest(long event,long actor,Long id,String name,String phone,String side,Long group,int invited,boolean allowDuplicate){
        return guest(event,actor,id,name,phone,side,group,invited,allowDuplicate,null);
    }
    public long guest(long event,long actor,Long id,String name,String phone,String side,Long group,int invited,boolean allowDuplicate,String overrideReason){
        state(lock(event,actor,"OWNER","MANAGER","CASHIER","RECEPTION"),"DRAFT","PREPARING","READY","ACTIVE");name=java.text.Normalizer.normalize(Rules.text(name,160),java.text.Normalizer.Form.NFC);phone=Rules.optional(phone,40);Rules.choice(side,"BRIDE","GROOM","SHARED");Rules.count(invited);
        if(group!=null)db.one("SELECT id FROM guest_group WHERE event_id=? AND id=? AND (NOT archived OR EXISTS(SELECT id FROM guest WHERE id=? AND event_id=? AND group_id=?))",event,group,id,event,group);
        boolean duplicate=db.exists("SELECT id FROM guest WHERE event_id=? AND (lower(name)=lower(?) OR (phone IS NOT NULL AND regexp_replace(phone,'[^0-9]','','g')=nullif(regexp_replace(CAST(? AS text),'[^0-9]','','g'),''))) AND id<>?",event,name,phone,id==null?0:id);
        if(duplicate) {
            if(!allowDuplicate) throw new IllegalArgumentException("Possible duplicate guest. Search first or supply an override reason.");
            overrideReason=Rules.text(overrideReason,240);
        }
        String snapshot="SELECT side,group_id,invited FROM guest WHERE event_id=? AND id=? AND NOT archived";
        var before=id==null?null:db.one(snapshot,event,id);
        if(id==null){id=db.insert("INSERT INTO guest(event_id,name,phone,side,group_id,invited) VALUES(?,?,?,?,?,?)",event,name,phone,side,group,invited);}else{
            if(db.update("UPDATE guest SET name=?,phone=?,side=?,group_id=?,invited=? WHERE event_id=? AND id=? AND NOT archived",name,phone,side,group,invited,event,id)!=1)throw new IllegalArgumentException("Guest not found");}
        AuditTrail.record(db,event,actor,"GUEST_SAVED","Guest saved","GUEST",id,"SUCCESS",before,db.one(snapshot,event,id),null);
        if(duplicate) AuditTrail.record(db,event,actor,"GUEST_DUPLICATE_OVERRIDE","Duplicate override confirmed","GUEST",id,"SUCCESS",null,null,overrideReason);
        return id;
    }
    public void attendance(long event,long actor,long guest,int actual) {
        attendance(event,actor,guest,actual,null,null);
    }
    public void attendance(long event,long actor,long guest,int actual,Long version,String reason) {
        attendance(event,actor,guest,actual,version,reason,null);
    }
    public void attendance(long event,long actor,long guest,int actual,Long version,String reason,UUID key) {
        var ceremony=lock(event,actor,"OWNER","MANAGER","RECEPTION","CASHIER");
        reason=Rules.optional(reason,240);
        if(key!=null) {
            var previous=db.rows("SELECT guest_id,actual,version,reason FROM attendance_request WHERE event_id=? AND actor_id=? AND request_key=?",event,actor,key);
            if(!previous.isEmpty()) {
                var r=previous.getFirst();
                if(!Objects.equals(r.get("guest_id"),guest) || !Objects.equals(r.get("actual"),actual) || !Objects.equals(r.get("version"),version) || !Objects.equals(r.get("reason"),reason))
                    throw new IllegalArgumentException("This attendance request was used with different values.");
                return;
            }
        }
        state(ceremony,"ACTIVE");
        var row=db.one("SELECT attended,attendance_version FROM guest WHERE event_id=? AND id=? AND NOT archived",event,guest);
        Rules.count(actual);
        int before=((Number)row.get("attended")).intValue();
        if(key!=null) db.update("INSERT INTO attendance_request(event_id,actor_id,request_key,guest_id,actual,version,reason) VALUES(?,?,?,?,?,?,?)",event,actor,key,guest,actual,version,reason);
        if(before==actual) return;
        if((before>0 && version==null) || (version!=null && !version.equals(row.get("attendance_version"))))
            throw new IllegalArgumentException("Attendance changed at another desk. Refresh and confirm the current headcount.");
        String detail=before>0 ? Rules.text(reason,240) : Rules.optional(reason,240);
        db.update("UPDATE guest SET attended=?,checked_in_at=CASE WHEN ?>0 THEN now() ELSE NULL END,attendance_version=attendance_version+1 WHERE event_id=? AND id=?",actual,actual,event,guest);
        db.update("INSERT INTO attendance_history(event_id,guest_id,actor_id,before_count,after_count,reason) VALUES(?,?,?,?,?,?)",event,guest,actor,before,actual,detail);
        AuditTrail.record(db,event,actor,"ATTENDANCE_UPDATED",guest+" / "+before+" -> "+actual,"GUEST",guest,"SUCCESS",Map.of("attended",before),Map.of("attended",actual),detail);
    }
    public void archiveGuest(long event,long actor,long guest,boolean archive) {
        state(lock(event,actor,"OWNER","MANAGER"),"DRAFT","PREPARING","READY","ACTIVE");
        var before=db.one("SELECT archived FROM guest WHERE event_id=? AND id=?",event,guest);
        requireChange(db.update("UPDATE guest SET archived=? WHERE event_id=? AND id=?",archive,event,guest));
        if(archive) {
            db.update("DELETE FROM seat_assignment WHERE event_id=? AND guest_id=?",event,guest);
            db.update("UPDATE personal_invitation SET revoked=true WHERE event_id=? AND guest_id=?",event,guest);
        }
        AuditTrail.record(db,event,actor,archive?"GUEST_ARCHIVED":"GUEST_REACTIVATED","Directory status changed","GUEST",guest,"SUCCESS",before,Map.of("archived",archive),null);
    }
    public int importGuests(long event,long actor,String content){
        state(lock(event,actor,"OWNER","MANAGER"),"DRAFT","PREPARING","READY","ACTIVE");
        if(content==null || content.length()>100000) throw new IllegalArgumentException("Import too large");
        int count=0;
        for(String row:content.split("\\R")){
            if(row.isBlank()) continue;
            String[] fields=row.split("\\t",-1);
            if(fields.length!=4) throw new IllegalArgumentException("Each row needs four tab-separated columns: name, phone, side, invited");
            if(++count>500) throw new IllegalArgumentException("Maximum 500 rows per import");
            guest(event,actor,null,fields[0],fields[1],fields[2],null,Integer.parseInt(fields[3]),false);
        }
        long job=db.insert("INSERT INTO guest_import(event_id,actor_id,created_count,row_count,error_count) VALUES(?,?,?,?,0)",event,actor,count,count);
        AuditTrail.record(db,event,actor,"GUEST_IMPORT_COMMITTED","Guest import committed","GUEST_IMPORT",job,"SUCCESS",null,Map.of("count",count),null);
        return count;
    }
}
