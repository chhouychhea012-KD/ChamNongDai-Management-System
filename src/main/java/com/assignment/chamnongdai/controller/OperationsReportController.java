package com.assignment.chamnongdai.controller;

import com.assignment.chamnongdai.security.Access;
import com.assignment.chamnongdai.service.OperationsReportService;
import com.assignment.chamnongdai.service.WorkbookExport;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.security.Principal;
import java.util.List;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

@Controller
@RequestMapping("/events/{event}/reports/catalog")
public class OperationsReportController {
    private final Access access;
    private final OperationsReportService reports;
    public OperationsReportController(Access access,OperationsReportService reports){this.access=access;this.reports=reports;}
    @GetMapping
    public String page(@PathVariable long event,@RequestParam(defaultValue="CLOSING") OperationsReportService.Report report,
                       @RequestParam(defaultValue="1") int page,Principal p,Model m) {
        m.addAllAttributes(reports.page(event,access.id(p),report,page));
        return "event/report-catalog";
    }
    @GetMapping("/workbook")
    public void workbook(@PathVariable long event,@RequestParam OperationsReportService.Report report,Principal p,HttpServletResponse response) throws IOException {
        var bytes=reports.download(event,access.id(p),report);
        response.setHeader("Cache-Control","private, no-store");
        response.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        response.setHeader("Content-Disposition","attachment; filename=event-"+event+"-"+report.name()+".xlsx");
        response.getOutputStream().write(bytes);
    }
}
