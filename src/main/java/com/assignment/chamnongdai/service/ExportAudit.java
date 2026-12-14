package com.assignment.chamnongdai.service;

import java.time.LocalDate;
import java.util.Locale;
import java.util.Map;
import tools.jackson.databind.json.JsonMapper;

/** Actor, scope and issue time are stored in the audit row alongside these export details. */
public final class ExportAudit {
    private ExportAudit() {}
    private static final JsonMapper JSON=JsonMapper.builder().build();
    public record Attendance(String side,Long group,Long staff,LocalDate date) {}
    public record Expenses(String status,String category,Long vendor,LocalDate start,LocalDate end) {}
    public record Users(String q,String role,String status,String sort) {}
    public static String detail(String report,String format,Number rows,Object filters) {
        return JSON.writeValueAsString(Map.of("report",report,"format",format.toUpperCase(Locale.ROOT),
                "rowCount",rows,"filters",filters));
    }
}
