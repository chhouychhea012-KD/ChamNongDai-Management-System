package com.assignment.chamnongdai.service;

import com.assignment.chamnongdai.repository.Store;
import com.assignment.chamnongdai.security.Access;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/** Read-only owner view of every recorded gift (guest QR and team entries) with New/Return and source. */
@Service
@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
public class ChamnongdaiDashboardService {
    public static final List<String> KINDS = List.of("ALL", "NEW", "RETURN", "UNTYPED");
    public static final List<String> SOURCES = List.of("ALL", "QR", "MANUAL");

    public record Filter(String q, String kind, String source, String status, LocalDate from, LocalDate through) {
        public Filter {
            q = Objects.toString(Rules.optional(q, 160), "");
            kind = Rules.choice(Objects.toString(kind, "ALL"), KINDS.toArray(String[]::new));
            source = Rules.choice(Objects.toString(source, "ALL"), SOURCES.toArray(String[]::new));
            status = Rules.choice(Objects.toString(status, "ALL"), GiftFilter.STATES.toArray(String[]::new));
            if (from != null && through != null && from.isAfter(through))
                throw new IllegalArgumentException("Check the date range, search and page.");
        }
        public static Filter all() { return new Filter(null, null, null, null, null, null); }
    }

    private final Store db;
    private final Access access;

    public ChamnongdaiDashboardService(Store db, Access access) {
        this.db = db;
        this.access = access;
    }

    /** Counts and per-currency money. USD and KHR are never added together. */
    public Map<String, Object> summary(long event, long actor) {
        access.require(event, actor, "OWNER", "MANAGER", "FINANCE");
        var totals = db.one("""
                SELECT count(*) AS records,
                       count(*) FILTER (WHERE g.giver_kind='NEW') AS new_count,
                       count(*) FILTER (WHERE g.giver_kind='RETURN') AS return_count,
                       count(*) FILTER (WHERE g.giver_kind IS NULL) AS untyped_count,
                       count(*) FILTER (WHERE d.id IS NOT NULL) AS qr_count,
                       count(*) FILTER (WHERE d.id IS NULL) AS manual_count,
                       coalesce(sum(s.usd),0) AS usd, coalesce(sum(s.khr),0) AS khr,
                       coalesce(sum(s.pending_usd),0) AS pending_usd, coalesce(sum(s.pending_khr),0) AS pending_khr
                FROM gift g
                JOIN gift_financial_status s ON s.gift_id=g.id AND s.event_id=g.event_id
                LEFT JOIN gift_declaration d ON d.event_id=g.event_id AND d.gift_id=g.id
                WHERE g.event_id=?
                """, event);
        var queue = db.one("""
                SELECT count(*) AS waiting,
                       coalesce(sum(amount) FILTER (WHERE currency='USD'),0) AS declared_usd,
                       coalesce(sum(amount) FILTER (WHERE currency='KHR'),0) AS declared_khr
                FROM gift_declaration WHERE event_id=? AND status='PENDING'
                """, event);
        totals.putAll(queue);
        return totals;
    }

    public List<Map<String, Object>> records(long event, long actor, Filter f, int limit, long offset) {
        access.require(event, actor, "OWNER", "MANAGER", "FINANCE");
        String like = "%" + f.q().replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
        var args = new ArrayList<Object>();
        args.add(event);
        args.add(f.q()); args.add(like);
        args.add(f.kind()); args.add(f.kind()); args.add(f.kind());
        args.add(f.source()); args.add(f.source()); args.add(f.source());
        args.add(f.status()); args.add(f.status());
        args.add(f.from()); args.add(f.from());
        args.add(f.through()); args.add(f.through());
        args.add(limit); args.add(offset);
        return db.rows("""
                SELECT g.id,g.giver_name,g.side,g.giver_kind,g.created_at,
                       s.financial_status,s.usd,s.khr,s.pending_usd,s.pending_khr,s.pending,
                       (d.id IS NOT NULL) AS from_qr
                FROM gift g
                JOIN gift_financial_status s ON s.gift_id=g.id AND s.event_id=g.event_id
                LEFT JOIN gift_declaration d ON d.event_id=g.event_id AND d.gift_id=g.id
                WHERE g.event_id=?
                  AND (?::text='' OR lower(g.giver_name) LIKE lower(?) ESCAPE '\\')
                  AND (?::text='ALL' OR (?::text='UNTYPED' AND g.giver_kind IS NULL) OR g.giver_kind=?)
                  AND (?::text='ALL' OR (?::text='QR' AND d.id IS NOT NULL) OR (?::text='MANUAL' AND d.id IS NULL))
                  AND (?::text='ALL' OR s.financial_status=?)
                  AND (?::date IS NULL OR (g.created_at AT TIME ZONE 'Asia/Phnom_Penh')::date >= ?::date)
                  AND (?::date IS NULL OR (g.created_at AT TIME ZONE 'Asia/Phnom_Penh')::date <= ?::date)
                ORDER BY g.id DESC LIMIT ? OFFSET ?
                """, args.toArray());
    }
}
