package com.assignment.chamnongdai.service;

import com.assignment.chamnongdai.repository.Store;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class SettingsGovernance {
    private final Store db;
    private final PlatformService platform;
    private final WeddingService weddings;
    public SettingsGovernance(Store db,PlatformService platform,WeddingService weddings){
        this.db=db;this.platform=platform;this.weddings=weddings;
    }
    public Map<String,Object> catalog(long actor){
        platform.authorize(actor,true);
        return Map.of("presets",db.rows("SELECT * FROM master_preset ORDER BY kind,code"),
                "revisions",db.rows("SELECT r.*,u.display_name FROM master_preset_revision r JOIN app_user u ON u.id=r.actor ORDER BY r.id DESC LIMIT 50"));
    }
    public void preset(long actor,String kind,String code,String en,String km,boolean active){
        platform.authorize(actor,true);
        kind=Rules.choice(kind,"GROUP","RELATION","ITEM","EXPENSE","METHOD","CURRENCY");
        code=Rules.text(code,32).toUpperCase(Locale.ROOT);
        if(!code.matches("[A-Z][A-Z0-9_]{0,31}"))throw new IllegalArgumentException("Invalid stable code");
        en=Rules.text(en,80);km=Rules.text(km,80);
        db.rows("SELECT code FROM master_preset WHERE kind=? ORDER BY code FOR UPDATE",kind);
        var prior=db.rows("SELECT to_jsonb(m)::text AS snapshot FROM master_preset m WHERE kind=? AND code=?",kind,code);
        if(Set.of("METHOD","CURRENCY").contains(kind)){
            if(prior.isEmpty()) throw new IllegalArgumentException("Unsupported financial code");
            if(!active&&!db.exists("SELECT code FROM master_preset WHERE kind=? AND active AND code<>?",kind,code))
                throw new IllegalArgumentException("Keep at least one active option");
        }
        if(kind.equals("ITEM") && code.equals("OTHER") && !active)throw new IllegalArgumentException("Keep the fallback item category active");
        if(db.exists("SELECT code FROM master_preset WHERE kind=? AND code<>? AND lower(normalize(name_en))=lower(normalize(?))",kind,code,en))
            throw new IllegalArgumentException("A preset with this name already exists");
        db.update("""
            INSERT INTO master_preset(kind,code,name_en,name_km,active) VALUES(?,?,?,?,?)
            ON CONFLICT(kind,code) DO UPDATE SET name_en=excluded.name_en,name_km=excluded.name_km,active=excluded.active
            """,kind,code,en,km,active);
        if(kind.equals("CURRENCY"))db.update("UPDATE currency_definition SET active=? WHERE code=?",active,code);
        db.update("""
            INSERT INTO master_preset_revision(kind,code,before_value,after_value,actor)
            SELECT kind,code,?::jsonb,to_jsonb(m),? FROM master_preset m WHERE kind=? AND code=?
            """,prior.isEmpty()?null:prior.getFirst().get("snapshot"),actor,kind,code);
    }
    public static Set<String> paymentMethods(Store db,long event){
        var methods=new HashSet<String>();
        for(var row:db.rows("SELECT code FROM event_financial_preset WHERE event_id=? AND kind='METHOD'",event))
            methods.add((String)row.get("code"));
        return methods;
    }
    static void addGroups(Store db,long event){
        db.update("""
            INSERT INTO guest_group(event_id,name,name_km,master_code,display_order)
            SELECT ?,p.name_en,p.name_km,p.code,p.sort_order FROM master_preset p WHERE p.kind='GROUP' AND p.active
              AND NOT EXISTS(SELECT 1 FROM guest_group g WHERE g.event_id=? AND lower(normalize(g.name))=lower(normalize(p.name_en)))
            ON CONFLICT DO NOTHING
            """,event,event);
    }
    public void apply(long event,long actor){
        weddings.state(weddings.lock(event,actor,"OWNER"),"DRAFT","PREPARING","READY");
        addGroups(db,event);
        db.update("""
            INSERT INTO guest_relationship(event_id,label,name_km,master_code)
            SELECT ?,name_en,name_km,code FROM master_preset WHERE kind='RELATION' AND active ON CONFLICT DO NOTHING
            """,event);
        db.update("""
            INSERT INTO planning_category(event_id,name,name_km,master_code)
            SELECT ?,name_en,name_km,code FROM master_preset WHERE kind='EXPENSE' AND active ON CONFLICT DO NOTHING
            """,event);
        // The fallback stays attached to the originally received category even if its label changes in the catalog.
        db.update("""
            INSERT INTO event_item_category(event_id,name,khmer_name,master_code)
            SELECT ?,name_en,name_km,code FROM master_preset WHERE kind='ITEM' AND active AND code<>'OTHER' ON CONFLICT DO NOTHING
            """,event);
        weddings.auditTarget(event,actor,"MASTER_PRESETS_APPLIED","Approved group, relationship, expense and item defaults","EVENT",event);
    }
    public Map<String,Object> finance(long event,long actor){
        var wedding=weddings.lock(event,actor,"OWNER");
        return Map.of("policy",wedding,"history",db.rows("""
            SELECT p.*,u.display_name FROM event_policy_revision p JOIN app_user u ON u.id=p.actor WHERE p.event_id=? ORDER BY p.id DESC LIMIT 40
            """,event),"offered",db.rows("SELECT kind,code FROM event_financial_preset WHERE event_id=? ORDER BY kind,code",event));
    }
    public void financial(long event,long actor,String prefix,String countReview,boolean reset,boolean confirmed){
        var before=weddings.lock(event,actor,"OWNER");
        weddings.state(before,"DRAFT","PREPARING","READY");
        if(reset&&!confirmed)throw new IllegalArgumentException("Confirm the change before continuing");
        prefix=reset?null:Rules.optional(prefix,12);
        if(prefix!=null&&!prefix.matches("[A-Z0-9]{1,12}"))throw new IllegalArgumentException("Use uppercase letters and digits for the receipt prefix");
        countReview=reset?"VARIANCE":Rules.choice(countReview,"VARIANCE","ALL_COUNTS");
        if(Objects.equals(prefix,before.get("receipt_prefix"))&&countReview.equals(before.get("count_review")))return;
        db.update("UPDATE wedding SET receipt_prefix=?,count_review=?,status=CASE WHEN status='READY' THEN 'PREPARING' ELSE status END WHERE id=?",prefix,countReview,event);
        recordFinancial(db,event,actor,before);
        var after=db.one("SELECT receipt_prefix,count_review FROM wedding WHERE id=?",event);
        var prior=new java.util.LinkedHashMap<String,Object>();
        prior.put("receipt_prefix",before.get("receipt_prefix"));prior.put("count_review",before.get("count_review"));
        AuditTrail.record(db,event,actor,"FINANCIAL_POLICY_CHANGED","Receipt and cash review policy","EVENT",event,
                "SUCCESS",prior,after,reset?"Reset to event defaults":null);
    }
    static void recordFinancial(Store db,long event,long actor,Map<String,Object> before){
        db.update("""
            WITH change AS (
                SELECT jsonb_build_object('usd',?::boolean,'khr',?::boolean,'currency',?::text,'receipt_prefix',?::text,'count_review',?::text) AS old,
                       jsonb_build_object('usd',accept_usd,'khr',accept_khr,'currency',base_currency,'receipt_prefix',receipt_prefix,'count_review',count_review) AS new
                FROM wedding WHERE id=?)
            INSERT INTO event_policy_revision(event_id,actor,before_value,after_value) SELECT ?,?,old,new FROM change WHERE old<>new
            """,before.get("accept_usd"),before.get("accept_khr"),before.get("base_currency"),before.get("receipt_prefix"),before.get("count_review"),event,event,actor);
    }
}
