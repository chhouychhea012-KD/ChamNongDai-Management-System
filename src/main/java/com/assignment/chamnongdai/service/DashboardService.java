package com.assignment.chamnongdai.service;

import java.time.LocalDate;
import java.util.*;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly=true)
public class DashboardService {
    private final NamedParameterJdbcTemplate jdbc;
    public DashboardService(NamedParameterJdbcTemplate jdbc) { this.jdbc=jdbc; }

    public Map<String,Object> workspaceTotals(long actor,long workspace,List<Long> selected) {
        var rows=jdbc.queryForList("""
            SELECT w.id,w.name,coalesce(sum(l.amount) FILTER(WHERE l.currency='USD'),0) AS usd,
                coalesce(sum(l.amount) FILTER(WHERE l.currency='KHR'),0) AS khr,
                coalesce(sum(CASE WHEN l.currency='USD' THEN l.amount ELSE round(l.amount/l.fx,12) END),0) AS equivalent
            FROM workspace s JOIN wedding w ON w.workspace_id=s.id
            LEFT JOIN event_member m ON m.event_id=w.id AND m.user_id=:actor
            LEFT JOIN ledger_entry l ON l.event_id=w.id
            WHERE s.id=:space AND (s.owner_id=:actor OR EXISTS(SELECT 1 FROM workspace_member sm WHERE sm.workspace_id=s.id AND sm.user_id=:actor))
              AND (w.owner_id=:actor OR m.role IN ('MANAGER','FINANCE') OR (m.role IN ('VIEWER','FAMILY_MEMBER') AND EXISTS(
                SELECT 1 FROM event_read_assignment a JOIN event_read_role r ON r.event_id=a.event_id AND r.id=a.role_id AND r.active
                JOIN event_read_grant g ON g.role_id=r.id WHERE a.event_id=w.id AND a.user_id=:actor AND g.permission='report.read')))
            GROUP BY w.id,w.name ORDER BY w.name,w.id
            """,Map.of("actor",actor,"space",workspace));
        Set<Long> ids=new HashSet<>(selected);
        if(!rows.stream().map(r->(Long)r.get("id")).collect(java.util.stream.Collectors.toSet()).containsAll(ids))
            throw new org.springframework.security.access.AccessDeniedException("Event access denied");
        var totals=new HashMap<String,java.math.BigDecimal>();
        for(String column:List.of("usd","khr","equivalent")){
            var sum=rows.stream().filter(r->ids.isEmpty() || ids.contains(r.get("id")))
                .map(r->(java.math.BigDecimal)r.get(column)).reduce(java.math.BigDecimal.ZERO,java.math.BigDecimal::add);
            totals.put(column,column.equals("equivalent")?sum.setScale(2,java.math.RoundingMode.HALF_UP):sum);
        }
        return Map.of("analyticsEvents",rows,"analyticsTotals",totals,"analyticsSelection",ids);
    }

    private static final String SCOPE="""
        WITH visible AS (
          SELECT w.id,w.name,w.status,w.ceremony_code,w.bride,w.groom,w.host_name,w.venue,w.event_date,
                 w.show_seating,w.show_invitations,
                 EXISTS (SELECT 1 FROM event_read_assignment a
                   JOIN event_read_role r ON r.id=a.role_id AND r.event_id=a.event_id AND r.active
                   JOIN event_read_grant g ON g.role_id=r.id AND g.permission='gift.read.all'
                   WHERE a.event_id=w.id AND a.user_id=:actor AND m.role IN ('VIEWER','FAMILY_MEMBER')) AS gift_read,
                 EXISTS (SELECT 1 FROM event_read_assignment a
                   JOIN event_read_role r ON r.id=a.role_id AND r.event_id=a.event_id AND r.active
                   JOIN event_read_grant g ON g.role_id=r.id AND g.permission='report.read'
                   WHERE a.event_id=w.id AND a.user_id=:actor AND m.role IN ('VIEWER','FAMILY_MEMBER')) AS report_read,
                 CASE WHEN w.owner_id=:actor THEN 'OWNER' ELSE m.role END AS event_role
          FROM wedding w LEFT JOIN event_member m ON m.event_id=w.id AND m.user_id=:actor
          WHERE (w.owner_id=:actor OR m.user_id IS NOT NULL) AND w.name ILIKE :query
            AND (:status='' OR w.status=:status) AND (:type='' OR w.ceremony_code=:type)
            AND (cast(:workspace AS bigint) IS NULL OR w.workspace_id=:workspace)
            AND (cast(:start AS date) IS NULL OR w.event_date>=:start)
            AND (cast(:end AS date) IS NULL OR w.event_date<=:end)
        )
        """;
    public Map<String,Object> overview(long actor,String query,String status,Long workspace,String type,
                                       LocalDate start,LocalDate end,int page) {
        if(page<1 || (start!=null && end!=null && end.isBefore(start))) throw new IllegalArgumentException("Invalid dashboard range");
        var params=new MapSqlParameterSource().addValue("actor",actor).addValue("query","%"+query+"%")
            .addValue("status",status).addValue("type",type).addValue("workspace",workspace)
            .addValue("start",start).addValue("end",end).addValue("offset",(page-1L)*24);
        var events=jdbc.queryForList(SCOPE+"SELECT * FROM visible ORDER BY event_date DESC,id DESC LIMIT 25 OFFSET :offset",params);
        var result=new HashMap<String,Object>();
        result.put("events",events.stream().limit(24).toList());
        var eventStats=new HashMap<Long,Map<String,Object>>();
        var visibleIds=events.stream().limit(24).map(row -> (Long)row.get("id")).toList();
        for (Long eventId : visibleIds) eventStats.put(eventId,Map.of("guests",0L,"invited",0L,"attended",0L));
        if (!visibleIds.isEmpty()) {
            for (var row : jdbc.queryForList("""
                SELECT event_id,count(*) AS guests,coalesce(sum(invited),0) AS invited,
                       coalesce(sum(attended),0) AS attended
                FROM guest WHERE event_id IN (:events) AND NOT archived GROUP BY event_id
                """,Map.of("events",visibleIds))) eventStats.put((Long)row.get("event_id"),row);
        }
        result.put("eventStats",eventStats);
        result.put("hasNext",events.size()>24);
        result.put("eventCount",jdbc.queryForObject(SCOPE+"SELECT count(*) FROM visible",params,Long.class));
        var financial = jdbc.queryForList(SCOPE+"""
            , permitted AS (
              SELECT id FROM visible v WHERE event_role IN ('OWNER','MANAGER','FINANCE') OR
              (event_role IN ('VIEWER','FAMILY_MEMBER') AND EXISTS (
                SELECT 1 FROM event_read_assignment a JOIN event_read_role r ON r.id=a.role_id AND r.active
                JOIN event_read_grant g ON g.role_id=r.id AND g.permission='report.read'
                WHERE a.event_id=v.id AND a.user_id=:actor))
            )
            SELECT (SELECT count(*) FROM permitted) AS allowed_count,
              coalesce(sum(amount) FILTER(WHERE currency='USD'),0) AS usd,
              coalesce(sum(amount) FILTER(WHERE currency='KHR'),0) AS khr,
              coalesce(round(sum(CASE WHEN currency='USD' THEN amount ELSE round(amount/fx,12) END),2),0) AS equivalent
            FROM ledger_entry WHERE event_id IN (SELECT id FROM permitted)
            HAVING EXISTS (SELECT 1 FROM permitted)
            """,params);
        result.put("financeSummary", financial.isEmpty() ? Map.of("allowed_count", 0L) : financial.getFirst());
        result.put("activity",jdbc.queryForList(SCOPE+"""
            SELECT v.id,v.name,a.action,a.created_at FROM visible v JOIN audit_log a ON a.event_id=v.id
            WHERE a.actor_id=:actor OR v.event_role IN ('OWNER','MANAGER')
            ORDER BY a.created_at DESC,a.id DESC LIMIT 5
            """,params));
        result.put("dashboardNotices",jdbc.queryForList(SCOPE+"""
            SELECT n.message FROM user_notice n
            WHERE n.recipient=:actor AND NOT n.archived
              AND (n.event_id IS NULL OR n.event_id IN (SELECT id FROM visible))
            ORDER BY n.created_at DESC,n.id DESC LIMIT 5
            """,params));
        result.put("milestones",jdbc.queryForList(SCOPE+"""
            SELECT v.id,v.name AS event_name,t.name,t.due_date FROM visible v JOIN task_milestone t ON t.event_id=v.id
            WHERE NOT t.archived AND t.due_date >= (now() AT TIME ZONE 'Asia/Phnom_Penh')::date
              AND (t.owner_id=:actor OR v.event_role IN ('OWNER','MANAGER'))
            ORDER BY t.due_date,t.id LIMIT 5
            """,params));
        var reviewRows=jdbc.queryForList(SCOPE + "," + ReviewProjection.RECORDS + """
            SELECT r.event_id,count(*) AS pending FROM (SELECT rec.*,v.event_role AS role,cast(:actor AS bigint) AS audience
                FROM visible v JOIN records rec ON rec.event_id=v.id) r WHERE
            """+ReviewProjection.ELIGIBLE+" GROUP BY r.event_id",params);
        Map<Long,Long> byEvent=new HashMap<>();
        for(var review:reviewRows) byEvent.put((Long)review.get("event_id"),(Long)review.get("pending"));
        result.put("reviewsByEvent",byEvent);
        result.put("pendingReviews",byEvent.values().stream().mapToLong(Long::longValue).sum());
        return result;
    }
}
