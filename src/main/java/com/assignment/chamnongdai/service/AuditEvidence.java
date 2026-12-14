package com.assignment.chamnongdai.service;

import com.assignment.chamnongdai.config.RequestCorrelation;
import com.assignment.chamnongdai.repository.Store;
import com.assignment.chamnongdai.security.Access;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@Transactional
public class AuditEvidence {
    private final Store db;
    private final Access access;
    private final PlatformService platform;

    public AuditEvidence(Store db, Access access, PlatformService platform){
        this.db=db; this.access=access; this.platform=platform;
    }

    public Map<String,Object> detail(Long event,long actor,long id){
        boolean restricted=false;
        String role=null;
        if(event==null){
            platform.require(actor,"audit.read");
            restricted=!db.exists("SELECT id FROM app_user WHERE id=? AND role='SUPER_ADMIN' AND enabled",actor);
        }else{
            role=access.require(event,actor,"OWNER","MANAGER","FINANCE","CASHIER");
        }
        var rows=db.rows("""
            SELECT a.id,a.event_id,a.actor_id,a.action,a.target_type,a.target_id,a.outcome,
                to_char(a.created_at AT TIME ZONE 'UTC','YYYY-MM-DD"T"HH24:MI:SS.US"Z"') issued_utc,a.correlation_id,
                CASE WHEN ? THEN NULL ELSE a.change_reason END change_reason,
                CASE WHEN ? THEN NULL ELSE a.before_state::text END previous,
                CASE WHEN ? THEN NULL ELSE a.after_state::text END resulting
            FROM audit_log a WHERE a.id=? AND a.event_id IS NOT DISTINCT FROM ?::bigint AND (? OR a.actor_id=?)
            """,restricted,restricted,restricted,id,event,!"CASHIER".equals(role),actor);
        if(rows.isEmpty())throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        var record=rows.getFirst();
        var before=fields(record.remove("previous"));
        var after=fields(record.remove("resulting"));
        record.put("prior",before); record.put("next",after);
        record.put("canSeeValues",!restricted);
        if(event!=null)read(event,actor,"VIEW",1);
        return record;
    }

    private List<Map<String,Object>> fields(Object json){
        return json==null?List.of():db.rows("SELECT key,value FROM jsonb_each_text(?::jsonb) ORDER BY key",json);
    }

    public List<Map<String,Object>> anomalies(Long event,long actor){
        if(event==null)platform.require(actor,"audit.read");
        else access.require(event,actor,"OWNER","MANAGER","FINANCE");
        var signals=db.rows("""
            SELECT signal,actor_id,target_id,occurrences,first_seen,last_seen FROM audit_anomaly
            WHERE event_id IS NOT DISTINCT FROM ?::bigint ORDER BY last_seen DESC,signal,actor_id,target_id
            """,event);
        if(event!=null)read(event,actor,"VIEW",signals.size());
        return signals;
    }
    private void read(long event,long actor,String operation,int count){
        db.update("INSERT INTO event_audit_access(event_id,actor_id,operation,row_count,correlation_id) VALUES(?,?,?,?,?)",
                event,actor,operation,count,RequestCorrelation.current());
    }
}
