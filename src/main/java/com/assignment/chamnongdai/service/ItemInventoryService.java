package com.assignment.chamnongdai.service;

import com.assignment.chamnongdai.repository.Store;
import com.assignment.chamnongdai.security.Access;
import java.math.BigDecimal;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class ItemInventoryService {
    private final Store db;
    private final Access access;
    private final WeddingService weddings;
    private final GiftIdentityService identities;
    public ItemInventoryService(Store db,Access access,WeddingService weddings,GiftIdentityService identities){this.identities=identities;this.db=db;this.access=access;this.weddings=weddings;}
    public record Update(long item,String category,int quantity,String estimatedAmount,String currency,String status,
                         String location,String recipient,String reason,String description,Long version,
                         java.time.LocalDate valuationDate,String valuationSource) {
        public Update(long item,String category,int quantity,String estimatedAmount,String currency,String status,String location,
                      String recipient,String reason,String description,Long version){
            this(item,category,quantity,estimatedAmount,currency,status,location,recipient,reason,description,version,null,null);
        }
        public Update(long item,String category,int quantity,String estimatedAmount,String currency,String status,String location,String recipient,String reason){
            this(item,category,quantity,estimatedAmount,currency,status,location,recipient,reason,null,null);
        }
    }
    public Map<String,Object> list(long event,long actor,String q,int page){return list(event,actor,q,null,null,page);}
    @Transactional(readOnly=true,isolation=org.springframework.transaction.annotation.Isolation.REPEATABLE_READ)
    public Map<String,Object> list(long event,long actor,String q,Long category,String status,int page){
        access.require(event,actor,"OWNER","MANAGER","FINANCE");
        if(page<1) throw new IllegalArgumentException("Invalid page");
        if(status!=null && !status.isEmpty())Rules.choice(status,"RECEIVED","STORED","HANDED_OVER","PARTIAL","RETURNED");
        else status=null;
        String selection="""
            FROM gift_item i JOIN effective_gift g ON g.id=i.gift_id LEFT JOIN event_item_category c ON c.id=i.item_category_id
            WHERE i.event_id=? AND (i.description ILIKE ? OR g.giver_name ILIKE ?)
            AND (cast(? AS bigint) IS NULL OR i.item_category_id=?) AND (cast(? AS text) IS NULL OR i.custody_status=?)
            """;
        Object[] args={event,"%"+q+"%","%"+q+"%",category,category,status,status};
        var paged=new ArrayList<>(Arrays.asList(args));paged.add((page-1L)*30);
        var rows=db.rows("SELECT i.*,g.giver_name,coalesce(c.name,i.category) category_label,c.khmer_name "+selection+
            " ORDER BY i.id DESC LIMIT 31 OFFSET ?",paged.toArray());
        var summary=db.rows("""
            SELECT coalesce(c.name,i.category) category_label,c.khmer_name,i.unit,i.custody_status,count(*) AS lots,sum(i.quantity) AS units,
            coalesce(sum(i.estimated_amount) FILTER(WHERE i.estimate_currency='USD'),0) estimated_usd,
            coalesce(sum(i.estimated_amount) FILTER(WHERE i.estimate_currency='KHR'),0) estimated_khr
            """+selection+" GROUP BY 1,2,3,4 ORDER BY 1,3,4",args);
        var model=new HashMap<String,Object>();
        model.put("categories",db.rows("SELECT * FROM event_item_category WHERE event_id=? ORDER BY name",event));
        model.put("manager",!"FINANCE".equals(access.eventRole(event,actor)));model.put("event",db.one("SELECT id,name,status FROM wedding WHERE id=?",event));
        model.put("rows",rows.stream().limit(30).toList());model.put("q",q);model.put("page",page);model.put("hasNext",rows.size()>30);
        model.put("selectedCategory",category);model.put("selectedStatus",status);model.put("inventoryTotals",summary);
        return model;
    }

    public void category(long event,long actor,Long id,String name,boolean active){category(event,actor,id,name,active,null,null);}
    public void category(long event,long actor,Long id,String name,boolean active,String khmer,String unit) {
        weddings.state(weddings.lock(event,actor,"OWNER","MANAGER"),"DRAFT","PREPARING","READY","ACTIVE");
        name=Rules.text(name,80);
        var old=id==null?Map.<String,Object>of():db.one("SELECT * FROM event_item_category WHERE event_id=? AND id=?",event,id);
        String km=khmer==null?(String)old.get("khmer_name"):Rules.optional(khmer,80);
        String measure=unit==null?(String)old.getOrDefault("unit","PIECE"):Rules.choice(unit,"PIECE","PAIR","SET","BOX");
        if(!active && (Boolean.TRUE.equals(old.get("fallback")) || db.exists("SELECT id FROM gift_item WHERE event_id=? AND item_category_id=?",event,id)))
            throw new IllegalArgumentException("Keep the default category and categories with recorded items enabled");
        if(id==null)id=db.insert("INSERT INTO event_item_category(event_id,name,active,khmer_name,unit) VALUES(?,?,?,?,?)",event,name,active,km,measure);
        else db.update("UPDATE event_item_category SET name=?,active=?,khmer_name=?,unit=? WHERE id=? AND event_id=?",name,active,km,measure,id,event);
        weddings.auditTarget(event,actor,"ITEM_CATEGORY_UPDATED",Long.toString(id),"ITEM_CATEGORY",id);
    }
    public void update(long event,long actor,Update form) {
        weddings.state(weddings.lock(event,actor,"OWNER","MANAGER","FINANCE"),"ACTIVE","RECONCILING");
        var old=db.one("SELECT i.*,to_jsonb(i)::text AS original_record FROM gift_item i WHERE event_id=? AND id=?",event,form.item);
        if(form.version!=null && !Objects.equals(form.version,old.get("revision_no")))throw new IllegalArgumentException("Review a fresh preview.");
        String description=form.description==null?(String)old.get("description"):Rules.text(form.description,240);
        var choices=db.rows("SELECT id,name,unit,active FROM event_item_category WHERE event_id=? AND name=?",event,form.category);
        Map<String,Object> chosen=choices.isEmpty()?Map.of():choices.getFirst();
        boolean same=Objects.equals(chosen.get("id"),old.get("item_category_id"));
        if((chosen.isEmpty() && !Objects.equals(old.get("category"),form.category)) ||
                (!chosen.isEmpty() && !same && !Boolean.TRUE.equals(chosen.get("active"))))
            throw new IllegalArgumentException("Choose an enabled category");
        Object unit=same || chosen.isEmpty()?old.get("unit"):chosen.get("unit");
        String status=Rules.choice(form.status,"RECEIVED","STORED","HANDED_OVER","PARTIAL","RETURNED");
        String recipient=Rules.optional(form.recipient,160);
        boolean originalStorage=Set.of("RECEIVED","STORED").contains(old.get("custody_status"));
        if((!Objects.equals(status,old.get("custody_status")) && (!originalStorage || !Set.of("RECEIVED","STORED").contains(status)))
                || (recipient!=null && !Objects.equals(recipient,old.get("recipient"))))
            throw new IllegalArgumentException("Use an acknowledged item transfer to change physical custody");
        recipient=(String)old.get("recipient");
        if((!Objects.equals(form.quantity,old.get("quantity")) || !Objects.equals(unit,old.get("unit"))) && db.exists("""
                SELECT t.id FROM item_transfer t WHERE t.item_id=? AND NOT EXISTS(SELECT 1 FROM item_transfer_decision d WHERE d.transfer_id=t.id)
                UNION ALL SELECT b.item_id FROM item_custody_balance b JOIN gift_item i ON i.id=b.item_id
                    WHERE b.item_id=? AND b.holder<>i.initial_custodian AND b.held>0
                """,form.item,form.item))
            throw new IllegalArgumentException("Resolve transfers and return outstanding units before changing the lot quantity or unit");
        if(form.quantity<1 || form.quantity>10000) throw new IllegalArgumentException("Quantity must be between 1 and 10000");
        String estimate=Rules.optional(form.estimatedAmount,32);
        BigDecimal amount=estimate==null?null:Rules.money(estimate,form.currency,true);
        var valuationDate=form.valuationDate;
        String valuationSource=Rules.optional(form.valuationSource,240);
        if(amount!=null && valuationDate==null && valuationSource==null && old.get("estimated_amount") instanceof BigDecimal previous
                && previous.compareTo(amount)==0 && Objects.equals(form.currency,old.get("estimate_currency"))){
            valuationDate=old.get("valuation_date") instanceof java.sql.Date date?date.toLocalDate():null;
            valuationSource=(String)old.get("valuation_source");
        }else if(amount!=null && (valuationDate==null || valuationSource==null))
            throw new IllegalArgumentException("Enter a valuation date and source for the estimate");
        if(amount==null){valuationDate=null;valuationSource=null;}
        db.update("""
            UPDATE gift_item SET item_category_id=?,unit=?,valuation_date=?,valuation_source=?,category=?,quantity=?,estimated_amount=?,estimate_currency=?,custody_status=?,location=?,
                recipient=?,description=?,revision_no=revision_no+1,updated_at=now() WHERE id=? AND event_id=?
            """,chosen.isEmpty()?old.get("item_category_id"):chosen.get("id"),unit,valuationDate,valuationSource,Rules.text(form.category,80),form.quantity,amount,amount==null?null:form.currency,status,
            Rules.optional(form.location,160),recipient,description,form.item,event);
        db.update("""
                INSERT INTO item_history(item_id,event_id,actor_id,before_status,after_status,reason,before_values,after_values)
                SELECT i.id,i.event_id,?,?,?,?,cast(? AS jsonb),to_jsonb(i) FROM gift_item i WHERE i.id=? AND i.event_id=?
                """,actor,old.get("custody_status"),status,Rules.text(form.reason,240),old.get("original_record"),form.item,event);
        if(!Objects.equals(description,old.get("description")) || !Objects.equals(form.quantity,old.get("quantity")))
            identities.reviseReceipt(event,(long)old.get("gift_id"),true);
        weddings.auditTarget(event,actor,"ITEM_UPDATED",form.item+" / "+status,"GIFT_ITEM",form.item);
    }
}
