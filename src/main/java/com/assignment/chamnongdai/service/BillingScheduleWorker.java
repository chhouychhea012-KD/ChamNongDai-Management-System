package com.assignment.chamnongdai.service;

import com.assignment.chamnongdai.repository.Store;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class BillingScheduleWorker {
    private final Store db;
    private final BillingService billing;
    public BillingScheduleWorker(Store db,BillingService billing){this.db=db;this.billing=billing;}
    @Scheduled(fixedDelayString="${app.billing.schedule-delay:60000}",initialDelayString="${app.billing.schedule-delay:60000}")
    public void process() {
        for(var row:db.rows("SELECT workspace_id FROM billing_invoice WHERE status='SCHEDULED' AND effective_at<=now() ORDER BY effective_at,id LIMIT 100"))
            billing.applyDue(((Number)row.get("workspace_id")).longValue());
    }
}
