package com.assignment.chamnongdai.service;

import com.assignment.chamnongdai.repository.Store;
import com.assignment.chamnongdai.security.Access;
import java.time.LocalDate;
import java.util.*;
import org.springframework.context.MessageSource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class ReadinessBoard {
    private record Definition(String key,String complete,String missing,String target,boolean ownerOnly) {}
    public record Item(String key,boolean complete,String label,String resolution) {}
    private static final List<Definition> CHECKS=List.of(
        new Definition("details","ui.event.details.and.rate.configured","ui.complete.event.details.and.rate","#event-details",false),
        new Definition("station","ui.station.configured","ui.create.a.recording.station","/team",false),
        new Definition("owner","ui.owner.enabled","ui.enable.event.owner","#owner-help",false),
        new Definition("reviewer","ui.independent.reviewer.assigned","ui.assign.an.enabled.finance.or.manager.in.team","/team",true),
        new Definition("staffing","ui.station.staffing.ready","ui.schedule.a.recorder.at.a.station","/setup",true),
        new Definition("backup","ui.backup.and.emergency.procedure.reviewed","ui.review.backup.and.emergency.recording.procedure","#operating-procedures",false),
        new Definition("verification","ui.verification.procedure.reviewed","ui.review.the.payment.verification.procedure","#operating-procedures",false));
    private final Store db;
    private final Access access;
    private final WeddingService weddings;
    private final PlanningService planning;
    private final MessageSource messages;
    public ReadinessBoard(Store db,Access access,WeddingService weddings,PlanningService planning,MessageSource messages) {
        this.db=db; this.access=access; this.weddings=weddings; this.planning=planning; this.messages=messages;
    }

    public Map<String,Object> overview(long event,long actor,int page) {
        access.require(event,actor,"OWNER","MANAGER");
        if(page<1)throw new IllegalArgumentException("Page must be positive.");
        boolean owner="OWNER".equals(access.eventRole(event,actor));
        var values=weddings.readiness(event);
        var items=CHECKS.stream().map(check->{
            boolean passed=Boolean.TRUE.equals(values.get(check.key));
            String target=check.ownerOnly && !owner ? "#readiness-assignment" : check.target;
            return new Item(check.key,passed,passed?check.complete:check.missing,"/events/"+event+target);
        }).toList();
        var history=db.rows("""
            SELECT h.*,u.display_name FROM (
                SELECT id,actor_id,created_at,review_kind,evidence,checklist_version,passed_checks,backup_ready,verification_ready
                FROM readiness_attestation WHERE event_id=?
                UNION ALL
                SELECT a.id,a.actor_id,a.created_at,'LEGACY_ACTIVE',NULL,NULL,NULL,NULL,NULL FROM audit_log a
                WHERE a.event_id=? AND a.action='WEDDING_STATUS' AND a.detail LIKE '% -> ACTIVE'
                AND NOT EXISTS (SELECT 1 FROM readiness_attestation r WHERE r.event_id=a.event_id AND r.review_kind='ACTIVE')
            ) h LEFT JOIN app_user u ON u.id=h.actor_id ORDER BY h.created_at DESC,h.id DESC,h.review_kind LIMIT 21 OFFSET ?
            """,event,event,(long)(page-1)*20);
        var active=new HashMap<String,Object>();
        db.rows("""
            SELECT t.id,t.readiness_check,t.due_date,u.display_name FROM plan_task t JOIN app_user u ON u.id=t.assignee
            WHERE t.event_id=? AND t.readiness_check IS NOT NULL AND NOT t.archived AND t.status<>'DONE'
            """,event).forEach(task->active.put((String)task.get("readiness_check"),task));
        var configuration=db.one("""
            SELECT scheduled_stations,EXISTS(SELECT 1 FROM guest WHERE event_id=w.id) AS guests FROM wedding w WHERE id=?
            """,event);
        var applicable=items.stream().filter(i->!"staffing".equals(i.key()) || Boolean.TRUE.equals(configuration.get("scheduled_stations"))).toList();
        var result=new java.util.HashMap<String,Object>();
        result.put("applicableItems",applicable);
        result.put("guestPreparation",configuration.get("guests"));
        result.putAll(Map.of("readiness",values,"readinessItems",items,"readyCount",applicable.stream().filter(Item::complete).count(),
            "checkCount",applicable.size(),"readinessTasks",active,"readinessStaff",db.rows("""
                SELECT u.id,u.display_name FROM wedding w JOIN app_user u ON u.enabled AND
                  (w.owner_id=u.id OR EXISTS(SELECT 1 FROM event_member m WHERE m.event_id=w.id AND m.user_id=u.id))
                WHERE w.id=? ORDER BY u.display_name,u.id
                """,event),"checkHistory",history.subList(0,Math.min(20,history.size())),"historyPage",page,"moreHistory",history.size()>20));
        return result;
    }

    public void assign(long event,long actor,String key,long assignee,LocalDate due) {
        weddings.state(weddings.lock(event,actor,"OWNER","MANAGER"),"DRAFT","PREPARING","READY");
        var check=CHECKS.stream().filter(c->c.key.equals(key)).findFirst()
            .orElseThrow(()->new IllegalArgumentException("Choose an outstanding readiness check."));
        if(!Boolean.FALSE.equals(weddings.readiness(event).get(key)))throw new IllegalArgumentException("Choose an outstanding readiness check.");
        access.eventRole(event,assignee);
        if(due==null)throw new IllegalArgumentException("Due date required");
        var open=db.rows("""
            SELECT id,assignee,due_date FROM plan_task WHERE event_id=? AND readiness_check=? AND NOT archived AND status<>'DONE'
            """,event,key);
        if(!open.isEmpty()) {
            var current=open.getFirst();
            if(Objects.equals(current.get("assignee"),assignee) && Objects.equals(current.get("due_date"),java.sql.Date.valueOf(due)))return;
            throw new IllegalArgumentException("Edit the existing readiness task to change its assignment.");
        }
        String title=messages.getMessage(check.missing,null,Locale.ENGLISH);
        long id=planning.saveTask(event,actor,null,new PlanningService.Task(title,"",assignee,due,"HIGH",null,null,null));
        db.update("UPDATE plan_task SET readiness_check=? WHERE event_id=? AND id=?",key,event,id);
    }
}
