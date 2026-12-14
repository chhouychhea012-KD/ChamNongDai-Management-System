package com.assignment.chamnongdai.service;

import com.assignment.chamnongdai.repository.Store;
import com.assignment.chamnongdai.security.Access;
import java.io.*;
import java.util.*;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class ExportJobService {
    private final Store db;
    private final Access access;
    private final GiftBookService gifts;
    private final WeddingService weddings;
    private final TransactionTemplate transactions;
    public ExportJobService(Store db,Access access,GiftBookService gifts,WeddingService weddings,TransactionTemplate transactions) {
        this.db=db; this.access=access; this.gifts=gifts; this.weddings=weddings; this.transactions=transactions;
    }

    @Transactional
    public void queue(long event,long actor,UUID key,String query,String side) {
        queue(event,actor,key,new GiftFilter(query,side,null,null,null,null,null,null,null,null,null));
    }
    @Transactional
    public void queue(long event,long actor,UUID key,GiftFilter filter) {
        access.permission(event,actor,"report.export");

        db.one("SELECT id FROM app_user WHERE id=? AND enabled FOR UPDATE",actor);
        var previous=db.rows("SELECT * FROM report_export_job WHERE id=?",key);
        if(!previous.isEmpty()) {
            var row=previous.getFirst();
            if(!Objects.equals(row.get("event_id"),event) || !Objects.equals(row.get("requested_by"),actor)
                || !filter.equals(filter(row))) throw new IllegalArgumentException("Export key already used");
            return;
        }
        if(db.exists("SELECT 1 FROM report_export_job WHERE requested_by=? AND status IN ('QUEUED','RUNNING') GROUP BY requested_by HAVING count(*)>=3",actor))
            throw new IllegalArgumentException("Wait for one of your three pending exports");
        db.update("""
                INSERT INTO report_export_job(id,event_id,requested_by,query,side,gift_status,currency,method,
                    group_label,station,cashier,date_from,date_through,sort_order,local_since,local_until,ungrouped,unstationed) VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)
                """,key,event,actor,filter.q(),filter.side(),filter.status(),filter.currency(),filter.method(),filter.groupName(),
                filter.station(),filter.cashier(),filter.from(),filter.through(),filter.sort(),filter.since(),filter.until(),filter.ungrouped(),filter.unstationed());
    }

    private static GiftFilter filter(Map<String,Object> row){
        return new GiftFilter((String)row.get("query"),(String)row.get("side"),(String)row.get("gift_status"),
                (String)row.get("currency"),(String)row.get("method"),(String)row.get("group_label"),
                (Long)row.get("station"),(Long)row.get("cashier"),date(row.get("date_from")),date(row.get("date_through")),
                (String)row.get("sort_order"),localTime(row.get("local_since")),localTime(row.get("local_until")),(Boolean)row.get("ungrouped"),(Boolean)row.get("unstationed"));
    }
    private static java.time.LocalDateTime localTime(Object value) {
        return value == null ? null : ((java.sql.Timestamp)value).toLocalDateTime();
    }
    private static java.time.LocalDate date(Object value){
        return value==null?null:java.time.LocalDate.parse(value.toString());
    }
    public List<Map<String,Object>> list(long event,long actor) {
        access.permission(event,actor,"report.export");
        return db.rows("""
            SELECT id,query,side,status,created_at,expires_at,rows_exported FROM report_export_job
            WHERE event_id=? AND requested_by=? ORDER BY created_at DESC LIMIT 50
            """,event,actor);
    }
    @Transactional
    public byte[] download(long event,long actor,UUID key) {
        access.permission(event,actor,"report.export");
        var row=db.one("""
            SELECT * FROM report_export_job WHERE id=? AND event_id=? AND requested_by=? AND status='READY' AND expires_at>now()
            """,key,event,actor);
        access.permission(event,actor,"report.export");
        weddings.audit(event,actor,"EXPORT_DOWNLOADED",ExportAudit.detail("QUEUED_GIFT_BOOK","XLSX",(Number)row.get("rows_exported"),filter(row)));
        return (byte[])row.get("workbook");
    }
    @Scheduled(fixedDelayString="${app.exports.poll-ms:3000}")
    public void work() {
        db.update("UPDATE report_export_job SET workbook=NULL,status='EXPIRED' WHERE status='READY' AND expires_at<=now()");
        var jobs=transactions.execute(tx->db.rows("""
            WITH eligible AS (
              SELECT id FROM report_export_job WHERE (status='QUEUED' AND available_at<=now()) OR
                  (status='RUNNING' AND lease_until<now()) ORDER BY created_at LIMIT 1 FOR UPDATE SKIP LOCKED
            ) UPDATE report_export_job j SET status='RUNNING',lease_until=now()+interval '10 minutes',attempt=attempt+1
            FROM eligible WHERE j.id=eligible.id RETURNING j.id,j.event_id,j.requested_by,j.attempt,j.side,j.query,j.gift_status,j.currency,j.method,j.group_label,j.station,j.cashier,j.date_from,j.date_through,j.sort_order,j.local_since,j.local_until,j.ungrouped,j.unstationed
            """));
        if(jobs==null || jobs.isEmpty()) return;
        var job=jobs.getFirst();
        long event=((Number)job.get("event_id")).longValue(),actor=((Number)job.get("requested_by")).longValue();
        try {
            access.permission(event,actor,"report.export");
            var criteria=filter(job);
            var result=gifts.report(event,criteria);
            String name=(String)db.one("SELECT name FROM wedding WHERE id=?",event).get("name");
            byte[] output=GiftWorkbook.render(event,name,criteria,result);
            transactions.executeWithoutResult(tx->{
                access.permission(event,actor,"report.export");
                if(db.update("""
                    UPDATE report_export_job SET status='READY',workbook=?,rows_exported=?,expires_at=now()+interval '1 day'
                    WHERE id=? AND status='RUNNING' AND attempt=?
                    """,output,result.gifts().size(),job.get("id"),job.get("attempt"))==1)
                    weddings.audit(event,actor,"REPORT_EXPORTED",ExportAudit.detail("QUEUED_GIFT_BOOK","XLSX",result.gifts().size(),criteria));
            });
        } catch(AccessDeniedException ex) {
            db.update("UPDATE report_export_job SET status='DENIED' WHERE id=? AND attempt=?",job.get("id"),job.get("attempt"));
        } catch(IOException | RuntimeException ex) {
            db.update("""
                UPDATE report_export_job SET status=CASE WHEN attempt>=3 THEN 'FAILED' ELSE 'QUEUED' END,
                    available_at=now()+attempt*interval '15 seconds' WHERE id=? AND attempt=?
                """,job.get("id"),job.get("attempt"));
        }
    }
}
