package com.assignment.chamnongdai.service;

import java.io.IOException;
import java.time.Instant;
import java.util.List;

public final class GiftWorkbook {
    private GiftWorkbook() {}

    public static byte[] render(long event,String name,GiftFilter filter,GiftBookService.Report report) throws IOException {
        var rows=report.gifts().stream().map(g->List.of(g.get("id").toString(),g.get("giver_name"),g.get("side"),
            g.get("usd"),g.get("khr"),g.get("pending"),g.get("items"))).toList();
        var totals=report.totals();
        return WorkbookExport.bytes(List.of(
            new WorkbookExport.Sheet("Gift book",List.of("Gift","Guest","Side","USD","KHR","Pending lines","Items"),rows),
            new WorkbookExport.Sheet("Summary",List.of("Scope","Value"),List.of(
                List.of("Event",name),List.of("Filters",filter.description()),List.of("Gifts",rows.size()),
                List.of("Net USD",totals.get("usd")),List.of("Net KHR",totals.get("khr")),
                List.of("USD equivalent",totals.get("equivalent")),List.of("KHR equivalent",totals.get("khr_equivalent")))),
            new WorkbookExport.Sheet("Metadata",List.of("Field","Value"),List.of(
                List.of("Event ID",event),List.of("Event",name),List.of("Filters",filter.description()),
                List.of("Time zone","Asia/Phnom_Penh"),List.of("Generated UTC",Instant.now().toString())))));
    }
}
