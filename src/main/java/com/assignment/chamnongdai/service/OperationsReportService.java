package com.assignment.chamnongdai.service;

import com.assignment.chamnongdai.repository.Store;
import com.assignment.chamnongdai.security.Access;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class OperationsReportService {
    private final Store db;
    private final Access access;
    private final WeddingService weddings;
    public OperationsReportService(Store db,Access access,WeddingService weddings){this.db=db;this.access=access;this.weddings=weddings;}

    public enum Report {
        DIRECTORY("id,name,side,invited,attended","SELECT id,name,side,invited,attended FROM guest WHERE event_id=? AND NOT archived ORDER BY name,id"),
        LEDGER("id,payment_id,kind,currency,amount,fx,created_at","SELECT id,payment_id,kind,currency,amount,fx,created_at FROM ledger_entry WHERE event_id=? ORDER BY id"),
        STATIONS("id,name,shifts,open_shifts","SELECT s.id,s.name,count(c.id) shifts,count(c.id) FILTER(WHERE c.status='OPEN') open_shifts FROM station s LEFT JOIN cashier_shift c ON c.station_id=s.id AND c.event_id=s.event_id WHERE s.event_id=? GROUP BY s.id ORDER BY s.name,s.id"),
        EXPENSES("id,category,description,currency,amount,status,due_date","SELECT id,category,description,currency,amount,status,due_date FROM plan_expense WHERE event_id=? ORDER BY id"),
        FINALS("id,reviewed_at,ledger_cutoff,usd,khr,usd_equivalent,khr_equivalent","SELECT id,reviewed_at,ledger_cutoff,usd,khr,usd_equivalent,khr_equivalent FROM event_final_report WHERE event_id=? ORDER BY id DESC"),
        ATTENDANCE("side,households,invited,attended","SELECT side,count(*) households,sum(invited) invited,sum(attended) attended FROM guest WHERE event_id=? AND NOT archived GROUP BY side ORDER BY side"),
        GROUPS("name,households,invited,attended","SELECT gg.name,count(g.id) households,coalesce(sum(g.invited),0) invited,coalesce(sum(g.attended),0) attended FROM guest_group gg LEFT JOIN guest g ON g.group_id=gg.id AND NOT g.archived WHERE gg.event_id=? GROUP BY gg.id ORDER BY gg.name,gg.id"),
        RSVP("response,households,people","SELECT response,count(*) households,sum(party_count) people FROM personal_invitation WHERE event_id=? AND NOT revoked GROUP BY response ORDER BY response"),
        SEATING("name,zone,capacity,assigned,available","SELECT t.name,t.zone,t.capacity,coalesce(sum(a.seats),0) assigned,t.capacity-coalesce(sum(a.seats),0) available FROM seating_table t LEFT JOIN seat_assignment a ON a.table_id=t.id WHERE t.event_id=? GROUP BY t.id ORDER BY t.name,t.id"),
        PAYMENTS("id,method,currency,amount,status","SELECT id,method,currency,amount,status FROM payment WHERE event_id=? ORDER BY id"),
        PENDING("id,method,currency,amount,status","SELECT id,method,currency,amount,status FROM payment WHERE event_id=? AND status='PENDING' ORDER BY id"),
        RATES("id,fx,source","SELECT id,fx,source FROM event_rate_history WHERE event_id=? ORDER BY id"),
        SHIFTS("id,station_id,status,opening_usd,opening_khr,actual_usd,actual_khr,variance_usd,variance_khr","SELECT id,station_id,status,opening_usd,opening_khr,actual_usd,actual_khr,variance_usd,variance_khr FROM cashier_shift WHERE event_id=? ORDER BY id"),
        HANDOVERS("id,shift_id,currency,amount,status","SELECT id,shift_id,currency,amount,status FROM handover WHERE event_id=? ORDER BY id"),
        ADJUSTMENTS("id,kind,currency,delta,status","SELECT a.id,a.kind,p.currency,a.delta,a.status FROM adjustment a JOIN payment p ON p.id=a.payment_id WHERE a.event_id=? ORDER BY a.id"),
        INVENTORY("id,category,description,quantity,custody_status","SELECT id,category,description,quantity,custody_status FROM gift_item WHERE event_id=? ORDER BY id"),
        BUDGETS("id,category,currency,amount,status","SELECT id,category,currency,amount,status FROM budget_allocation WHERE event_id=? ORDER BY category,currency,id"),
        VENDORS("name,currency,committed,paid,outstanding,due_date","""
            SELECT v.name,e.currency,sum(e.amount) committed,sum(coalesce(p.total,0)) paid,
                sum(e.amount-coalesce(p.total,0)) outstanding,min(e.due_date) FILTER(WHERE e.amount>coalesce(p.total,0)) due_date
            FROM plan_vendor v JOIN plan_expense e ON e.vendor_id=v.id AND e.status='APPROVED'
            LEFT JOIN LATERAL (SELECT sum(amount) total FROM expense_net_payment WHERE expense_id=e.id) p ON true
            WHERE v.event_id=? GROUP BY v.id,e.currency ORDER BY v.name,v.id,e.currency
            """),
        ACTIVITY("actor_id,action,actions","SELECT actor_id,action,count(*) actions FROM audit_log WHERE event_id=? GROUP BY actor_id,action ORDER BY actor_id,action"),
        CONTRACTS("vendor,quote,currency,contract_amount,deposit,expense,paid,outstanding,next_due,service_complete","""
            SELECT v.name vendor,q.id quote,q.currency,q.amount contract_amount,q.deposit,e.id expense,coalesce(p.paid,0) paid,
                q.amount-coalesce(p.paid,0) outstanding,(SELECT min(d.due_date) FROM contract_deliverable d WHERE d.quote_id=q.id AND d.accepted_at IS NULL) next_due,
                q.accepted_by IS NOT NULL service_complete
            FROM vendor_quote q JOIN plan_vendor v ON v.id=q.vendor_id LEFT JOIN plan_expense e ON e.source_quote=q.id AND e.status NOT IN ('REJECTED','CANCELLED')
            LEFT JOIN LATERAL(SELECT sum(amount) paid FROM expense_net_payment ep WHERE ep.expense_id=e.id) p ON true
            WHERE q.event_id=? AND q.selected_by IS NOT NULL ORDER BY v.name,q.id
            """),
        EXCEPTIONS("check_name,source_id,currency,expected,observed","SELECT check_name,source_id,currency,expected,observed FROM financial_exception WHERE event_id=? ORDER BY check_name,source_id,currency"),
        CLOSING("usd,khr,usd_equivalent,khr_equivalent,counted_usd,counted_khr,variance_usd,variance_khr","SELECT usd,khr,usd_equivalent,khr_equivalent,counted_usd,counted_khr,variance_usd,variance_khr FROM event_closing_balance WHERE event_id=?");
        final List<String> columns;
        final String sql;
        Report(String columns,String sql){this.columns=List.of(columns.split(","));this.sql=sql;}
        public List<String> getColumns(){return columns;}
    }
    public Map<String,Object> page(long event,long actor,Report report,int page) {
        access.require(event,actor,"OWNER","MANAGER","FINANCE");
        if(page<1) throw new IllegalArgumentException("Invalid page");
        var rows=db.rows(report.sql+" LIMIT 51 OFFSET ?",event,(page-1L)*50);
        var ceremony=db.one("""
            SELECT w.id,w.name,CASE WHEN s.owner_id=? OR EXISTS (
                SELECT 1 FROM workspace_member m WHERE m.workspace_id=s.id AND m.user_id=? AND m.family_history
            ) THEN s.id END AS history_space FROM wedding w JOIN workspace s ON s.id=w.workspace_id WHERE w.id=?
            """,actor,actor,event);
        return Map.of("event",ceremony,"report",report,"options",Report.values(),
            "columns",report.columns,"rows",rows.stream().limit(50).toList(),"page",page,"hasNext",rows.size()>50);
    }
    @Transactional(rollbackFor=java.io.IOException.class)
    public byte[] download(long event,long actor,Report report) throws java.io.IOException {
        byte[] bytes=WorkbookExport.bytes(List.of(workbook(event,actor,report)));
        access.require(event,actor,"OWNER","MANAGER","FINANCE");
        return bytes;
    }
    public WorkbookExport.Sheet workbook(long event,long actor,Report report) {
        access.require(event,actor,"OWNER","MANAGER","FINANCE");
        var rows=db.rows(report.sql,event);
        String feature=switch(report) {
            case RSVP -> "invitations";
            case SEATING -> "seating";
            case BUDGETS,VENDORS,EXPENSES,CONTRACTS -> "planning";
            default -> null;
        };
        String action=feature==null?"OPERATIONS_REPORT_EXPORTED":PlanEntitlements.exportAction(db,event,feature,"OPERATIONS_REPORT");
        weddings.audit(event,actor,action,ExportAudit.detail("OPERATIONS","XLSX",rows.size(),Map.of("report",report.name())));
        return new WorkbookExport.Sheet(report.name(),report.columns,rows.stream().map(r->report.columns.stream().map(r::get).toList()).toList());
    }
}
