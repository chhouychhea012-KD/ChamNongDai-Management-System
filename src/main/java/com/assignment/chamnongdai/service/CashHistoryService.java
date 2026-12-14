package com.assignment.chamnongdai.service;

import com.assignment.chamnongdai.repository.Store;
import com.assignment.chamnongdai.security.Access;
import java.io.IOException;
import java.time.LocalDate;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class CashHistoryService {
    private final Store db;private final Access access;private final WeddingService weddings;
    public CashHistoryService(Store db,Access access,WeddingService weddings){this.db=db;this.access=access;this.weddings=weddings;}
    public record Filter(String status,Long station,Long cashier,LocalDate from,LocalDate through){
        public Filter {
            status=Rules.choice(Objects.toString(status,"ALL"),"ALL","OPEN","REVIEW","CLOSED");
            if(from!=null && through!=null && from.isAfter(through))throw new IllegalArgumentException("Invalid date range");
        }
    }
    private static final String SCOPE="""
            WHERE s.event_id=? AND (NOT ? OR s.user_id=?) AND (?='ALL' OR s.status=?)
              AND (cast(? AS bigint) IS NULL OR s.station_id=?) AND (cast(? AS bigint) IS NULL OR s.user_id=?)
              AND (cast(? AS date) IS NULL OR (s.opened_at AT TIME ZONE 'Asia/Phnom_Penh')::date>=?)
              AND (cast(? AS date) IS NULL OR (s.opened_at AT TIME ZONE 'Asia/Phnom_Penh')::date<=?)
            """;
    private static final List<String> SHIFT=List.of("id","station","cashier","status","opened","closed","opening_usd","opening_khr",
            "expected_usd","expected_khr","actual_usd","actual_khr","variance_usd","variance_khr","reviewer","holder","received","count_version");
    private static final List<String> COUNTS=List.of("shift","count_version","counted","actor","expected_usd","expected_khr","actual_usd",
            "actual_khr","usd_notes","khr_notes","reason");
    public record History(List<Map<String,Object>> shifts,List<Map<String,Object>> counts,List<String> shiftColumns,List<String> countColumns){}
    public History history(long event,long actor,Filter f){
        access.require(event,actor,"OWNER","MANAGER","FINANCE","CASHIER");
        Object[] params={event,"CASHIER".equals(access.eventRole(event,actor)),actor,f.status(),f.status(),f.station(),f.station(),f.cashier(),f.cashier(),f.from(),f.from(),f.through(),f.through()};
        var shifts=db.rows("""
                SELECT s.id,coalesce(s.station_name_at_open,st.name) station,u.display_name cashier,s.status,
                  s.opened_at AT TIME ZONE 'Asia/Phnom_Penh' opened,s.closed_at AT TIME ZONE 'Asia/Phnom_Penh' closed,
                  s.opening_usd,s.opening_khr,b.expected_usd,b.expected_khr,s.actual_usd,s.actual_khr,s.variance_usd,s.variance_khr,
                  reviewer.display_name reviewer,holder.display_name holder,c.received_at AT TIME ZONE 'Asia/Phnom_Penh' received,
                  (SELECT max(sc.id) FROM shift_count sc WHERE sc.shift_id=s.id) count_version
                FROM cashier_shift s JOIN cashier_shift_balance b ON b.id=s.id JOIN station st ON st.id=s.station_id JOIN app_user u ON u.id=s.user_id
                LEFT JOIN app_user reviewer ON reviewer.id=s.reviewed_by LEFT JOIN final_shift_custody c ON c.shift_id=s.id
                LEFT JOIN app_user holder ON holder.id=c.holder_id
                """+SCOPE+" ORDER BY s.id DESC",params);
        var counts=db.rows("""
                SELECT s.id shift,c.id count_version,c.counted_at AT TIME ZONE 'Asia/Phnom_Penh' counted,u.display_name actor,
                c.expected_usd,c.expected_khr,c.actual_usd,c.actual_khr,c.usd_notes::text usd_notes,c.khr_notes::text khr_notes,c.reason
                FROM cashier_shift s JOIN shift_count c ON c.shift_id=s.id JOIN app_user u ON u.id=c.counted_by
                """+SCOPE+" ORDER BY s.id DESC,c.id",params);
        return new History(shifts,counts,SHIFT,COUNTS);
    }
    private WorkbookExport.Sheet sheet(String name,List<String> cols,List<Map<String,Object>> data){
        return new WorkbookExport.Sheet(name,cols,data.stream().map(r->cols.stream().map(k->Objects.requireNonNullElse(r.get(k),"")).toList()).toList());
    }
    public byte[] workbook(long event,long actor,Filter f) throws IOException{
        var h=history(event,actor,f);
        byte[] bytes=WorkbookExport.bytes(List.of(sheet("Shifts",SHIFT,h.shifts()),sheet("Count history",COUNTS,h.counts())));
        access.require(event,actor,"OWNER","MANAGER","FINANCE","CASHIER");
        weddings.audit(event,actor,"CASH_HISTORY_EXPORTED",ExportAudit.detail("CASH_HISTORY","XLSX",h.shifts().size()+h.counts().size(),f));
        return bytes;
    }
    public Map<String,Object> receipt(long event,long actor,long id){
        access.require(event,actor,"OWNER","MANAGER","FINANCE","CASHIER");
        return db.one("""
                SELECT h.*,maker.display_name maker,reviewer.display_name reviewer,receiver.display_name receiver,
                  coalesce(sa.name,src.station_name_at_open,ss.name) source,coalesce(da.name,dst.station_name_at_open,ds.name,h.recipient) destination
                FROM handover h JOIN app_user maker ON maker.id=h.requested_by LEFT JOIN app_user reviewer ON reviewer.id=h.confirmed_by
                LEFT JOIN app_user receiver ON receiver.id=h.acknowledged_by LEFT JOIN custody_account sa ON sa.id=h.source_account
                LEFT JOIN custody_account da ON da.id=h.destination_account LEFT JOIN cashier_shift src ON src.id=h.shift_id
                LEFT JOIN cashier_shift dst ON dst.id=h.destination_shift LEFT JOIN station ss ON ss.id=src.station_id LEFT JOIN station ds ON ds.id=dst.station_id
                WHERE h.event_id=? AND h.id=? AND (NOT ? OR h.requested_by=? OR coalesce(da.custodian_id,dst.user_id)=?)
                """,event,id,"CASHIER".equals(access.eventRole(event,actor)),actor,actor);
    }
}
