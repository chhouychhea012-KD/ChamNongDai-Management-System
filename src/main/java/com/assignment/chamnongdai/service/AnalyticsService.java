package com.assignment.chamnongdai.service;

import com.assignment.chamnongdai.repository.Store;
import com.assignment.chamnongdai.security.Access;
import java.time.LocalDateTime;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
public class AnalyticsService {
    public enum Dimension {
        DAY("date_trunc('day', e.created_at AT TIME ZONE 'Asia/Phnom_Penh')"),
        HOUR("date_trunc('hour', e.created_at AT TIME ZONE 'Asia/Phnom_Penh')"),
        METHOD("p.method"), SIDE("e.side"), GROUP("e.group_label"),
        STATION("e.station_at_receipt"), CASHIER("e.created_by");

        final String expression;
        Dimension(String expression) { this.expression = expression; }
    }

    private final Access access;
    private final Store db;
    private final GiftBookService gifts;

    public AnalyticsService(Access access, Store db, GiftBookService gifts) {
        this.access = access;
        this.db = db;
        this.gifts = gifts;
    }

    public Map<String,Object> dashboard(long event, long actor, GiftFilter filter, Dimension dimension) {
        access.permission(event, actor, "report.read");
        String base = "/events/" + event;
        String target = base + (access.financialReadPermissions(event, actor).contains("gift.read.all") ? "/gifts" : "/reports");
        var cohort = gifts.eligible(event, filter, null);
        String labels = switch (dimension) {
            case STATION -> "(array_agg(e.station_name_at_receipt ORDER BY e.id DESC))[1]";
            case CASHIER -> "min(e.cashier)";
            default -> "(" + dimension.expression + ")::text";
        };
        String postings = " FROM (" + cohort.sql() + ") e JOIN payment p ON p.gift_id=e.id"
                + " JOIN ledger_entry l ON l.payment_id=p.id WHERE true" + GiftBookService.lines(filter,cohort.args());
        String sql = """
                SELECT %s AS bucket,%s AS label,count(DISTINCT e.id) AS gifts,
                     coalesce(sum(l.amount) FILTER(WHERE l.currency='USD'),0) AS usd,
                     coalesce(sum(l.amount) FILTER(WHERE l.currency='KHR'),0) AS khr,
                     round(sum(CASE WHEN l.currency='USD' THEN l.amount ELSE round(l.amount/l.fx,12) END),2) AS equivalent
                """.formatted(dimension.expression, labels) + postings + " GROUP BY 1 ORDER BY 1";
        var rows = db.rows(sql, cohort.args().toArray());
        long maximum = 1;
        for (var row : rows) {
            maximum = Math.max(maximum, ((Number)row.get("gifts")).longValue());
            row.put("link",drill(target,filter,dimension,row.get("bucket")));
        }
        var metrics = gifts.summary(event,filter,null);
        metrics.put("posted", db.one("SELECT count(DISTINCT e.id) AS n" + postings,cohort.args().toArray()).get("n"));
        var operations = db.one("""
                SELECT count(*) FILTER(WHERE status='OPEN') AS shifts,coalesce(sum(variance_usd),0) AS variance_usd,
                       coalesce(sum(variance_khr),0) AS variance_khr FROM cashier_shift WHERE event_id=?
                """,event);
        var attendance = db.rows("""
                SELECT side,count(*) AS households,sum(invited) AS invited,sum(attended) AS attended,
                       round(sum(attended)::numeric*100/nullif(sum(invited),0),1) AS percent
                FROM guest WHERE event_id=? AND NOT archived GROUP BY ROLLUP(side) ORDER BY side NULLS FIRST
                """,event);
        return Map.ofEntries(Map.entry("event", db.one("SELECT id,name FROM wedding WHERE id=?",event)),
                Map.entry("rows", rows), Map.entry("metrics",metrics), Map.entry("maximum",maximum),
                Map.entry("attendance",attendance), Map.entry("operations",operations), Map.entry("giftBase",base),
                Map.entry("financialTable",filter.url(target,1)),Map.entry("dimension",dimension.name()),
                Map.entry("dimensions",Dimension.values()),Map.entry("choices",gifts.choices(event,null)),
                Map.entry("states",GiftFilter.STATES),Map.entry("filter",filter));
    }

    private static String drill(String target, GiftFilter filter, Dimension dimension, Object value) {
        if (value==null)
            return filter.url(target,1,Map.of(dimension==Dimension.GROUP ? "ungrouped" : "unstationed","true"));
        if (dimension == Dimension.HOUR || dimension == Dimension.DAY) {
            LocalDateTime start = ((java.sql.Timestamp)value).toLocalDateTime();
            LocalDateTime end = dimension == Dimension.HOUR ? start.plusHours(1) : start.plusDays(1);
            if (filter.since() != null && filter.since().isAfter(start)) start = filter.since();
            if (filter.until() != null && filter.until().isBefore(end)) end = filter.until();
            return filter.url(target,1,Map.of("since",start.toString(),"until",end.toString()));
        }
        String key = dimension == Dimension.GROUP ? "groupName" : dimension.name().toLowerCase(java.util.Locale.ROOT);
        return filter.url(target,1,Map.of(key,value.toString()));
    }
}

