package com.assignment.chamnongdai.service;

import com.assignment.chamnongdai.config.RequestCorrelation;
import com.assignment.chamnongdai.repository.Store;
import com.assignment.chamnongdai.security.Access;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class EventAuditDirectory {
    public record Page(List<Map<String,Object>> rows,boolean hasNext,long throughId) {}
    private final Store db;
    private final Access access;

    public EventAuditDirectory(Store db,Access access) { this.db=db; this.access=access; }

    public Page page(long event,long actor,AuditFilter filter,int page) {
        String role=access.require(event,actor,"OWNER","MANAGER","FINANCE","CASHIER");
        if (page<1) throw new IllegalArgumentException("Invalid page");
        long cutoff=cutoff(event,filter);
        var rows=query(event,"CASHIER".equals(role)?actor:null,filter,cutoff,page);
        boolean more=rows.size()>50;
        var visible=rows.subList(0,Math.min(50,rows.size()));
        record(event,actor,"VIEW",visible.size());
        return new Page(visible,more,cutoff);
    }

    @Transactional(rollbackFor=IOException.class)
    public byte[] export(long event,long actor,AuditFilter filter) throws IOException {
        access.require(event,actor,"OWNER","FINANCE");
        var rows=query(event,null,filter,cutoff(event,filter),0);
        var columns=List.of("id","actor_id","action","created_at","correlation_id");
        var sheet=new WorkbookExport.Sheet("Audit",columns,rows.stream().map(r->columns.stream().map(r::get).toList()).toList());
        byte[] bytes=WorkbookExport.bytes(List.of(sheet));
        access.require(event,actor,"OWNER","FINANCE");
        record(event,actor,"EXPORT",rows.size());
        return bytes;
    }

    private long cutoff(long event,AuditFilter filter) {
        if (filter.throughId()!=null) return filter.throughId();
        return ((Number)db.one("SELECT coalesce(max(id),0) AS high FROM audit_log WHERE event_id=?",event).get("high")).longValue();
    }

    private List<Map<String,Object>> query(long event,Long own,AuditFilter f,long cutoff,int page) {
        var sql=new StringBuilder("""
            SELECT a.id,a.actor_id,a.action,a.created_at AT TIME ZONE 'Asia/Phnom_Penh' AS created_at,
                   a.correlation_id,u.display_name
            """);
        if (page>0) sql.append(",a.detail ");
        sql.append("FROM audit_log a LEFT JOIN app_user u ON u.id=a.actor_id WHERE a.event_id=? AND a.id<=?");
        var args=new ArrayList<Object>(List.of(event,cutoff));
        if (own!=null) { sql.append(" AND a.actor_id=?"); args.add(own); }
        f.append(sql,args);
        sql.append(" ORDER BY a.id DESC");
        if (page>0) { sql.append(" LIMIT 51 OFFSET ?"); args.add((page-1L)*50); }
        return db.rows(sql.toString(),args.toArray());
    }

    private void record(long event,long actor,String operation,int count) {
        db.update("INSERT INTO event_audit_access(event_id,actor_id,operation,row_count,correlation_id) VALUES(?,?,?,?,?)",
            event,actor,operation,count,RequestCorrelation.current());
    }
}
