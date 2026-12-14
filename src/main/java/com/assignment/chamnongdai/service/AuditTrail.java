package com.assignment.chamnongdai.service;

import com.assignment.chamnongdai.config.RequestCorrelation;
import com.assignment.chamnongdai.repository.Store;
import java.util.Map;
import java.util.Set;
import tools.jackson.databind.json.JsonMapper;

/** Explicit operational metadata. Profile values and financial credentials are never included in state maps. */
public final class AuditTrail {
    private static final Set<String> SAFE=Set.of("status","role","enabled","attended","version","lifecycle","family_history",
            "receipt_prefix","count_review","currency","usd","khr","permissions","scheduled_stations","base_currency",
            "rate","locale","archived","side","group_id","invited","owner_id","relationship_id","amount","recipient_id","role_id","count","payment_id","backup","verification");
    private static final JsonMapper JSON=JsonMapper.builder().build();
    private AuditTrail(){}
    private static String state(Map<String,?> values){
        if(values==null)return null;
        if(!SAFE.containsAll(values.keySet()))throw new IllegalArgumentException("Unsupported audit state");
        return JSON.writeValueAsString(values);
    }
    private static final java.util.regex.Pattern PRIVATE=java.util.regex.Pattern.compile(
            "(?i)(?:https?://|[\\w.+-]+@[\\w.-]+\\.\\w+|(?:password|token|secret|authorization|account number|bearer)\\s*[:= ]|\\d{8,}|[A-Za-z0-9_+/=-]{32,})");
    static String reason(String reason){
        if(reason==null || reason.isBlank())return null;
        return reason.length()>500 || PRIVATE.matcher(reason).find()?"[redacted]":reason.replaceAll("[\\p{Cntrl}]"," ").strip();
    }
    public static void record(Store db,Long event,Long actor,String action,String detail,String targetType,Object target,
                              String outcome,Map<String,?> before,Map<String,?> after,String reason){
        String safeReason=reason(reason);
        if(reason!=null && !reason.isEmpty())detail=detail.replace(reason,safeReason==null?"":safeReason);
        db.update("""
            INSERT INTO audit_log(event_id,actor_id,action,detail,correlation_id,target_type,target_id,outcome,before_state,after_state,change_reason)
            VALUES(?,?,?,?,?,?,?,?,?::jsonb,?::jsonb,?)
            """,event,actor,action,detail,RequestCorrelation.current(),targetType,target==null?null:target.toString(),
                    outcome,state(before),state(after),safeReason);
    }
    public static void target(Store db,Long event,long actor,String action,String detail,String type,Object id){
        record(db,event,actor,action,detail,type,id,"SUCCESS",null,null,null);
    }
    static void workspaceMember(Store db,long space,long actor,String action,long member,Map<String,?> before,Map<String,?> after){
        workspace(db,space,actor,action,"WORKSPACE_MEMBER",member,"SUCCESS",null,before,after,null);
    }

    public static void workspace(Store db,long space,long actor,String action,String type,long target,String outcome,
                                 String detail,Map<String,?> before,Map<String,?> after,String reason){
        db.update("""
            INSERT INTO workspace_audit(workspace_id,actor_id,action,target_type,target_id,outcome,detail,
                    correlation_id,before_state,after_state,change_reason)
            VALUES(?,?,?,?,?,?,?,?,?::jsonb,?::jsonb,?)
            """,space,actor,action,type,target,outcome,detail,RequestCorrelation.current(),state(before),state(after),reason(reason));
    }
}
