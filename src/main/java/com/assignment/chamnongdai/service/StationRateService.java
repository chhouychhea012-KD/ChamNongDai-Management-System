package com.assignment.chamnongdai.service;

import com.assignment.chamnongdai.repository.Store;
import com.assignment.chamnongdai.security.Access;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class StationRateService {
    private final Store db;
    private final WeddingService weddings;
    private final Access access;
    public StationRateService(Store db,WeddingService weddings,Access access){
        this.db=db; this.weddings=weddings; this.access=access;
    }

    public record StationForm(Long id,String code,String name,String location,String side,
                              boolean enabled,boolean cash,boolean bank,boolean qr) {}

    public void saveStation(long event,long user,StationForm input){
        var wedding=weddings.lock(event,user,"OWNER","MANAGER");
        weddings.state(wedding,"DRAFT","PREPARING","READY","ACTIVE");
        String name=Rules.text(input.name(),120);
        String code=Rules.text(input.code(),32).toUpperCase(Locale.ROOT);
        if(!code.matches("[A-Z0-9][A-Z0-9_-]{0,31}"))throw new IllegalArgumentException("Use letters, digits, underscores or hyphens for the station code");
        String side=Rules.optional(input.side(),10);
        if(side!=null)Rules.choice(side,"BRIDE","GROOM","SHARED");
        String location=Rules.optional(input.location(),180);
        if(db.exists("SELECT id FROM station WHERE event_id=? AND id IS DISTINCT FROM ? AND (code=? OR lower(name)=lower(?))",event,input.id(),code,name))
            throw new IllegalArgumentException("Station name and code must be unique in this event");
        if(input.id()==null){
            long station=db.insert("""
                    INSERT INTO station(event_id,code,name,location,side,enabled,cash_allowed,bank_allowed,qr_allowed)
                    VALUES(?,?,?,?,?,?,?,?,?)
                    """,event,code,name,location,side,input.enabled(),input.cash(),input.bank(),input.qr());
            weddings.auditTarget(event,user,"STATION_CREATED",station+" / "+code,"STATION",station);
            return;
        }
        var old=db.one("SELECT * FROM station WHERE event_id=? AND id=?",event,input.id());
        if(Boolean.TRUE.equals(old.get("enabled")) && !input.enabled()){
            if(db.exists("""
                    SELECT s.id FROM cashier_shift s WHERE s.station_id=? AND
                    (s.status<>'CLOSED' OR EXISTS(SELECT 1 FROM handover h WHERE h.status='PENDING'
                    AND s.id IN (h.shift_id,h.destination_shift)))
                    """,input.id()))throw new IllegalArgumentException("Resolve active shifts and transfers before disabling the station");
            if(List.of("ACTIVE","READY").contains(wedding.get("status")) &&
                    !db.exists("SELECT id FROM station WHERE event_id=? AND enabled AND id<>?",event,input.id()))
                throw new IllegalArgumentException("Keep at least one enabled station for this event");
        }
        db.update("""
                UPDATE station SET code=?,name=?,location=?,side=?,enabled=?,cash_allowed=?,bank_allowed=?,qr_allowed=?
                WHERE event_id=? AND id=?
                """,code,name,location,side,input.enabled(),input.cash(),input.bank(),input.qr(),event,input.id());
        weddings.auditTarget(event,user,"STATION_UPDATED",input.id()+" / "+code+" / enabled="+input.enabled(),"STATION",input.id());
    }

    @Transactional(readOnly=true)
    public List<Map<String,Object>> stations(long event,long user){
        access.require(event,user,"OWNER","MANAGER","FINANCE");
        return db.rows("""
                WITH receipts AS (
                  SELECT g.station_at_receipt AS station_id,
                    sum(l.amount) FILTER(WHERE l.currency='USD') AS usd,sum(l.amount) FILTER(WHERE l.currency='KHR') AS khr
                  FROM gift g JOIN payment p ON p.gift_id=g.id JOIN ledger_entry l ON l.payment_id=p.id WHERE g.event_id=? GROUP BY 1
                ), pending AS (
                  SELECT g.station_at_receipt AS station_id,count(*) AS n FROM gift g JOIN payment p ON p.gift_id=g.id
                  WHERE g.event_id=? AND p.status='PENDING' GROUP BY 1
                ), assignments AS (
                  SELECT s.station_id,string_agg(DISTINCT u.display_name,', ' ORDER BY u.display_name) AS staff
                  FROM staff_schedule s JOIN app_user u ON u.id=s.staff_id
                  WHERE s.event_id=? AND s.ends_at>now() GROUP BY s.station_id
                )
                SELECT st.*,coalesce(r.usd,0) AS confirmed_usd,coalesce(r.khr,0) AS confirmed_khr,
                    coalesce(p.n,0) AS pending,a.staff,b.status AS shift_status,u.display_name AS cashier,
                    coalesce(b.expected_usd,0) AS expected_usd,coalesce(b.expected_khr,0) AS expected_khr
                FROM station st LEFT JOIN receipts r ON r.station_id=st.id LEFT JOIN pending p ON p.station_id=st.id
                LEFT JOIN assignments a ON a.station_id=st.id LEFT JOIN cashier_shift_balance b ON b.station_id=st.id AND b.status<>'CLOSED'
                LEFT JOIN app_user u ON u.id=b.user_id WHERE st.event_id=? ORDER BY st.name,st.id
                """,event,event,event,event);
    }

    public void setRate(long event,long user,String value,LocalDateTime effective,String source){
        weddings.state(weddings.lock(event,user,"OWNER","MANAGER"),"DRAFT","PREPARING","READY","ACTIVE");
        var rate=Rules.rate(value);
        var at=effective==null?null:Timestamp.from(effective.atZone(ZoneId.of("Asia/Phnom_Penh")).toInstant());
        if(at!=null && db.exists("SELECT p.id FROM payment p JOIN gift g ON g.id=p.gift_id WHERE p.event_id=? AND g.created_at>=? LIMIT 1",event,at))
            throw new IllegalArgumentException("Choose an effective time after previously recorded payments");
        long id=db.insert("""
                INSERT INTO event_rate_history(event_id,fx,effective_at,source,changed_by)
                VALUES(?,?,coalesce(?,now()),?,?)
                """,event,rate,at,Rules.text(source,120),user);
        weddings.auditTarget(event,user,"EVENT_RATE_SET",id+" / "+rate,"RATE",id);
    }

    public void cancelRate(long event,long user,long rate,String reason){
        weddings.state(weddings.lock(event,user,"OWNER","MANAGER"),"DRAFT","PREPARING","READY","ACTIVE");
        if(!db.exists("""
                SELECT r.id FROM event_rate_history r WHERE r.event_id=? AND r.id=? AND r.effective_at>now()
                AND NOT EXISTS(SELECT 1 FROM rate_cancellation c WHERE c.rate_id=r.id)
                """,event,rate))throw new IllegalArgumentException("Only a future exchange rate can be cancelled");
        db.update("INSERT INTO rate_cancellation(rate_id,actor,reason) VALUES(?,?,?)",rate,user,Rules.text(reason,240));
        weddings.auditTarget(event,user,"EVENT_RATE_CANCELLED",Long.toString(rate),"RATE",rate);
    }

    @Transactional(readOnly=true)
    public Map<String,Object> rates(long event,long user,LocalDate from,LocalDate through){
        access.permission(event,user,"report.read");
        if(from!=null && through!=null && from.isAfter(through))throw new IllegalArgumentException("Choose an end date on or after the start date");
        var zone=ZoneId.of("Asia/Phnom_Penh");
        var start=from==null?null:Timestamp.from(from.atStartOfDay(zone).toInstant());
        var end=through==null?null:Timestamp.from(through.plusDays(1).atStartOfDay(zone).toInstant());
        var history=db.rows("""
                SELECT r.*,r.effective_at AT TIME ZONE 'Asia/Phnom_Penh' AS local_time,u.display_name,
                    c.reason,c.cancelled_at IS NULL AND r.effective_at>now() AS scheduled
                FROM event_rate_history r LEFT JOIN app_user u ON u.id=r.changed_by
                LEFT JOIN rate_cancellation c ON c.rate_id=r.id WHERE r.event_id=?
                AND (cast(? AS timestamptz) IS NULL OR r.effective_at>=?) AND (cast(? AS timestamptz) IS NULL OR r.effective_at<?)
                ORDER BY r.effective_at DESC,r.id DESC
                """,event,start,start,end,end);
        var totals=db.rows("""
                SELECT l.fx,coalesce(sum(l.amount) FILTER(WHERE l.currency='USD'),0) AS usd,
                    coalesce(sum(l.amount) FILTER(WHERE l.currency='KHR'),0) AS khr,
                    round(sum(CASE WHEN l.currency='USD' THEN l.amount ELSE round(l.amount/l.fx,12) END),2) AS equivalent_usd,
                    round(sum(CASE WHEN l.currency='KHR' THEN l.amount ELSE l.amount*l.fx END),0) AS equivalent_khr
                FROM ledger_entry l WHERE l.event_id=? AND (cast(? AS timestamptz) IS NULL OR l.created_at>=?)
                AND (cast(? AS timestamptz) IS NULL OR l.created_at<?) GROUP BY l.fx ORDER BY l.fx
                """,event,start,start,end,end);
        return Map.of("rateHistory",history,"rateTotals",totals,"activeRate",db.one("SELECT event_fx_at(?,now()) AS fx",event).get("fx"));
    }
}
