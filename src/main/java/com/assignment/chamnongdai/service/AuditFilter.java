package com.assignment.chamnongdai.service;

import java.time.LocalDate;
import java.util.List;

public record AuditFilter(String action, String actor, String module, String target,
                         LocalDate from, LocalDate until, Long throughId) {
    public static final AuditFilter ALL = new AuditFilter(null, null, null, null, null, null, null);

    public AuditFilter {
        action = Rules.optional(action, 60);
        actor = Rules.optional(actor, 160);
        module = Rules.optional(module, 60);
        target = Rules.optional(target, 100);
        if ((throughId != null && throughId < 0) || (from != null && until != null && from.isAfter(until))) {
            throw new IllegalArgumentException("Invalid audit filter");
        }
    }

    void append(StringBuilder sql, List<Object> args) {
        if (actor != null) {
            sql.append(" AND u.display_name ILIKE ?");
            args.add("%" + actor + "%");
        }
        if (action != null) {
            sql.append(" AND a.action ILIKE ?");
            args.add("%" + action + "%");
        }
        if (module != null) {
            sql.append(" AND split_part(a.action,'_',1)=upper(?)");
            args.add(module);
        }
        if (target != null) {
            sql.append(" AND (a.target_id=? OR (a.target_id IS NULL AND a.detail=?))");
            args.add(target);
            args.add(target);
        }
        if (from != null) {
            sql.append(" AND a.created_at>=(?::date::timestamp AT TIME ZONE 'Asia/Phnom_Penh')");
            args.add(from);
        }
        if (until != null) {
            sql.append(" AND a.created_at<((?::date+1)::timestamp AT TIME ZONE 'Asia/Phnom_Penh')");
            args.add(until);
        }
    }
}
