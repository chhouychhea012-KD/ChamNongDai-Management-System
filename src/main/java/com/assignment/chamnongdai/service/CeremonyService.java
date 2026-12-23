package com.assignment.chamnongdai.service;

import com.assignment.chamnongdai.repository.Store;
import com.assignment.chamnongdai.security.Access;
import java.time.*;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class CeremonyService {
    private static final ZoneId ZONE=ZoneId.of("Asia/Phnom_Penh");
    private final Store db;
    private final Access access;
    private final PlatformService platform;
    private final WeddingService weddings;
    public CeremonyService(Store db,Access access,PlatformService platform,WeddingService weddings) {
        this.db=db; this.access=access; this.platform=platform; this.weddings=weddings;
    }
    public record Profile(String host,String brideKm,String groomKm,String parents,String story) {}
    public record Schedule(long staff,long station,LocalDateTime start,LocalDateTime end,String notes) {}
    private ZoneId eventZone(long event) {
        return ZoneId.of((String)db.one("SELECT ceremony_timezone(?) AS zone",event).get("zone"));
    }
    private LocalDate calendarDate(Object raw) {
        if (raw == null) throw new IllegalArgumentException("Calendar entry has no date");
        if (raw instanceof LocalDate local) return local;
        if (raw instanceof java.sql.Date sqlDate) return sqlDate.toLocalDate();
        if (raw instanceof java.sql.Timestamp timestamp) return timestamp.toInstant().atZone(ZONE).toLocalDate();
        String value=raw.toString();
        return LocalDate.parse(value.length() >= 10 ? value.substring(0,10) : value);
    }

    private OffsetDateTime localTime(LocalDateTime value,ZoneId zone) {
        if (value==null) return null;
        var offsets=zone.getRules().getValidOffsets(value);
        if (offsets.size()!=1) throw new IllegalArgumentException("Select an unambiguous local time in the event timezone.");
        return value.atOffset(offsets.getFirst());
    }
    public record Settings(Boolean usd,Boolean khr,String currency,String locale,Boolean scheduledStations,
                           LocalDateTime start,LocalDateTime end,String address,Integer expected) {}
    public void settings(long event,long actor,Settings form) {
        var before=weddings.lock(event,actor,"OWNER","MANAGER");
        weddings.state(before,"DRAFT","PREPARING","READY");
        if(!Boolean.TRUE.equals(form.usd)&&!Boolean.TRUE.equals(form.khr)) throw new IllegalArgumentException("Accept at least one currency");
        if(Boolean.TRUE.equals(form.usd)&&!db.exists("SELECT code FROM event_financial_preset WHERE event_id=? AND kind='CURRENCY' AND code='USD'",event)
                || Boolean.TRUE.equals(form.khr)&&!db.exists("SELECT code FROM event_financial_preset WHERE event_id=? AND kind='CURRENCY' AND code='KHR'",event))
            throw new IllegalArgumentException("Choose a currency accepted by this event");
        if (form.start != null && !form.start.toLocalDate().equals(LocalDate.parse(before.get("event_date").toString())))
            throw new IllegalArgumentException("Start time must match the ceremony date");
        if(form.end!=null && (form.start==null || !form.end.isAfter(form.start))) throw new IllegalArgumentException("End time must follow start time");
        if(form.expected!=null) Rules.count(form.expected);
        var zone=eventZone(event);
        db.update("""
            UPDATE wedding SET accept_usd=?,accept_khr=?,base_currency=?,event_locale=?,scheduled_stations=?,
                ceremony_start=?,ceremony_end=?,venue_address=?,expected_people=?,status=CASE WHEN status='READY' THEN 'PREPARING' ELSE status END
                WHERE id=?
            """,Boolean.TRUE.equals(form.usd),Boolean.TRUE.equals(form.khr),Rules.choice(form.currency,"USD","KHR"),Rules.choice(form.locale,"en","km"),Boolean.TRUE.equals(form.scheduledStations),
            localTime(form.start,zone),localTime(form.end,zone),
            Rules.optional(form.address,300),form.expected,event);
        ScopedSettings.remember(db,"EVENT",event,actor,"locale",form.locale);
        SettingsGovernance.recordFinancial(db,event,actor,before);
        AuditTrail.record(db,event,actor,"OPERATING_SETTINGS_UPDATED","Operating settings updated","EVENT",event,"SUCCESS",
                Map.of("usd",before.get("accept_usd"),"khr",before.get("accept_khr"),"base_currency",before.get("base_currency"),"scheduled_stations",before.get("scheduled_stations")),
                Map.of("usd",Boolean.TRUE.equals(form.usd),"khr",Boolean.TRUE.equals(form.khr),"base_currency",form.currency,"scheduled_stations",Boolean.TRUE.equals(form.scheduledStations)),null);
    }
    public record Type(String code,String nameEn,String nameKm,boolean active) {}
    public void groupDefault(long actor,String ceremony,String en,String km,String side,int position,boolean active) {
        platform.authorize(actor,true);
        db.one("SELECT code FROM ceremony_type WHERE code=?",ceremony);
        if(position<0 || position>999) throw new IllegalArgumentException("Invalid display order");
        db.update("""
            INSERT INTO ceremony_group_default(ceremony_code,name_en,name_km,side,position,active) VALUES(?,?,?,?,?,?)
            ON CONFLICT(ceremony_code,name_en) DO UPDATE SET name_km=excluded.name_km,side=excluded.side,position=excluded.position,active=excluded.active
            """,ceremony,Rules.text(en,120),Rules.text(km,120),Rules.choice(side,"BRIDE","GROOM","SHARED"),position,active);
        AuditTrail.target(db,null,actor,"CEREMONY_GROUP_TEMPLATE","Ceremony group defaults updated","CEREMONY_TYPE",ceremony);
    }
    public void template(long actor,String ceremony,String en,String km,boolean seating,boolean invitations) {
        platform.authorize(actor,true);
        if (db.update("""
            UPDATE ceremony_type SET host_label_en=?,host_label_km=?,show_seating=?,show_invitations=?
            WHERE code=? AND active
            """,Rules.optional(en,100),Rules.optional(km,100),seating,invitations,ceremony)!=1)
            throw new IllegalArgumentException("Record not found");
        weddings.auditTarget(null,actor,"CEREMONY_TEMPLATE_UPDATED",ceremony,"CEREMONY_TYPE",ceremony);
    }
    public void field(long actor,String ceremony,String code,String label,String kind,String choices,int position) {
        field(actor,ceremony,code,label,kind,choices,position,false);
    }
    public void field(long actor,String ceremony,String code,String label,String kind,String choices,int position,boolean required) {
        platform.authorize(actor,true);
        code=Rules.text(code,32).toUpperCase(Locale.ROOT);
        if(!code.matches("[A-Z][A-Z0-9_]*") || position<0 || position>999) throw new IllegalArgumentException("Invalid field code or display order");
        Rules.choice(kind,"TEXT","DATE","NUMBER","CHOICE");
        choices="CHOICE".equals(kind)?Rules.text(choices,500):null;
        if(choices!=null && Arrays.stream(choices.split(",",-1)).anyMatch(v->v.isBlank() || v.trim().length()>80))
            throw new IllegalArgumentException("Enter comma-separated choices of up to 80 characters each");
        db.one("SELECT code FROM ceremony_type WHERE code=? AND active",ceremony);
        long id=db.insert("INSERT INTO ceremony_field(ceremony_code,code,label,kind,choices,position,required_at_activation) VALUES(?,?,?,?,?,?,?)",
            ceremony,code,Rules.text(label,100),kind,choices,position,required);
        weddings.auditTarget(null,actor,"CEREMONY_FIELD_ADDED",Long.toString(id),"CEREMONY_FIELD",id);
    }
    public void fieldValue(long event,long actor,long field,String value) {
        var e=weddings.lock(event,actor,"OWNER","MANAGER");
        weddings.state(e,"DRAFT","PREPARING","READY","ACTIVE");
        var definition=db.one("SELECT kind,choices FROM ceremony_field WHERE id=? AND ceremony_code=? AND active",field,e.get("ceremony_code"));
        value=Rules.text(value,240);
        try {
            switch((String)definition.get("kind")) {
                case "DATE" -> LocalDate.parse(value);
                case "NUMBER" -> {
                    if(!value.matches("-?[0-9]{1,16}([.][0-9]{1,6})?")) throw new IllegalArgumentException("Enter a decimal number");
                }
                case "CHOICE" -> Rules.choice(value,Arrays.stream(((String)definition.get("choices")).split(",")).map(String::trim).toArray(String[]::new));
                default -> { }
            }
        } catch(java.time.format.DateTimeParseException ex) {throw new IllegalArgumentException("Enter an ISO date");}
        db.update("""
            INSERT INTO ceremony_field_value(event_id,field_id,value) VALUES(?,?,?) ON CONFLICT(event_id,field_id)
            DO UPDATE SET value=excluded.value
            """,event,field,value);
        weddings.auditTarget(event,actor,"CEREMONY_FIELD_UPDATED",Long.toString(field),"CEREMONY_FIELD",field);
    }
    public void saveType(long actor,Type type) {
        platform.authorize(actor,true);
        String code=Rules.text(type.code,32).toUpperCase(Locale.ROOT);
        if(!code.matches("[A-Z][A-Z0-9_]{1,31}")) throw new IllegalArgumentException("Use a stable code with letters, numbers or underscores");
        if(code.equals("WEDDING") && !type.active) throw new IllegalArgumentException("The default wedding type must stay enabled");
        db.update("""
            INSERT INTO ceremony_type(code,name_en,name_km,active) VALUES(?,?,?,?)
            ON CONFLICT(code) DO UPDATE SET name_en=excluded.name_en,name_km=excluded.name_km,active=excluded.active
            """,code,Rules.text(type.nameEn,100),Rules.text(type.nameKm,100),type.active);
        weddings.auditTarget(null,actor,"CEREMONY_TYPE_UPDATED",code,"CEREMONY_TYPE",code);
    }
    public void profile(long id,long actor,Profile p) {
        var e=weddings.lock(id,actor,"OWNER","MANAGER");
        weddings.state(e,"DRAFT","PREPARING","READY","ACTIVE");
        if("WEDDING".equals(e.get("ceremony_code"))) db.update("""
            UPDATE wedding SET bride_km=?,groom_km=?,family_parents=?,family_story=? WHERE id=?
            """,Rules.optional(p.brideKm,120),Rules.optional(p.groomKm,120),Rules.optional(p.parents,300),Rules.optional(p.story,1200),id);
        else db.update("UPDATE wedding SET host_name=? WHERE id=?",Rules.text(p.host,160),id);
        weddings.auditTarget(id,actor,"CEREMONY_PROFILE_UPDATED","Private profile","EVENT",id);
    }
    public void schedule(long event,long actor,Schedule s) {
        weddings.state(weddings.lock(event,actor,"OWNER"),"DRAFT","PREPARING","READY","ACTIVE");
        String role=access.eventRole(event,s.staff);
        db.one("SELECT id FROM station WHERE event_id=? AND id=? AND enabled",event,s.station);
        if(s.start==null || s.end==null || !s.end.isAfter(s.start)) throw new IllegalArgumentException("End time must follow the start time");
        var zone=eventZone(event);
        var start=localTime(s.start,zone);
        var end=localTime(s.end,zone);
        if(db.exists("SELECT id FROM staff_schedule WHERE event_id=? AND staff_id=? AND starts_at<? AND ends_at>?",
            event,s.staff,end,start)) throw new IllegalArgumentException("This staff member already has an overlapping assignment");
        long key=db.insert("""
            INSERT INTO staff_schedule(event_id,staff_id,station_id,starts_at,ends_at,notes,assigned_by,assigned_role) VALUES(?,?,?,?,?,?,?,?)
            """,event,s.staff,s.station,start,end,Rules.optional(s.notes,240),actor,role);
        db.update("INSERT INTO user_notice(recipient,event_id,message,source_key) VALUES(?,?,?,?)",s.staff,event,
            "Your ceremony work schedule was updated.","staff-schedule-"+key);
        weddings.auditTarget(event,actor,"STAFF_SCHEDULED",Long.toString(key),"STAFF_SCHEDULE",key);
    }
    public void unschedule(long event,long actor,long id) {
        weddings.state(weddings.lock(event,actor,"OWNER"),"DRAFT","PREPARING","READY","ACTIVE");
        if(db.update("DELETE FROM staff_schedule WHERE event_id=? AND id=?",event,id)!=1) throw new IllegalArgumentException("Schedule unavailable");
        weddings.auditTarget(event,actor,"SCHEDULE_CANCELLED",Long.toString(id),"STAFF_SCHEDULE",id);
    }
    public Map<String,Object> calendar(long actor,LocalDate date,String period) {
        if(date==null) date=LocalDate.now(ZONE);
        String view=Rules.choice(period==null?"MONTH":period.toUpperCase(Locale.ROOT),"DAY","WEEK","MONTH","YEAR");
        LocalDate from=switch(view) {
            case "DAY" -> date;
            case "WEEK" -> date.minusDays(date.getDayOfWeek().getValue()-1L);
            case "MONTH" -> date.withDayOfMonth(1);
            default -> date.withDayOfYear(1);
        };
        LocalDate until=switch(view) {
            case "DAY" -> from.plusDays(1);
            case "WEEK" -> from.plusWeeks(1);
            case "MONTH" -> from.plusMonths(1);
            default -> from.plusYears(1);
        };
        var entries=db.rows("""
            WITH allowed AS (
                SELECT w.id,w.name,w.event_date,CASE WHEN w.owner_id=? THEN 'OWNER' ELSE m.role END AS role
                FROM wedding w LEFT JOIN event_member m ON m.event_id=w.id AND m.user_id=?
                WHERE w.owner_id=? OR m.user_id IS NOT NULL
            ), entries AS (
                SELECT id AS event_id,event_date AS day,'Ceremony' AS kind,name AS title,name,NULL::time AS start_time FROM allowed
                UNION ALL SELECT w.id,t.due_date,'Task',t.title,w.name,NULL::time FROM allowed w JOIN plan_task t ON t.event_id=w.id AND NOT t.archived
                WHERE w.role IN ('OWNER','MANAGER') OR t.assignee=?
                UNION ALL SELECT w.id,(s.starts_at AT TIME ZONE 'Asia/Phnom_Penh')::date,'Staff schedule',st.name,w.name,
                      (s.starts_at AT TIME ZONE 'Asia/Phnom_Penh')::time FROM allowed w JOIN staff_schedule s ON s.event_id=w.id
                      JOIN station st ON st.id=s.station_id WHERE w.role IN ('OWNER','MANAGER') OR s.staff_id=?
            ) SELECT * FROM entries WHERE day>=? AND day<? ORDER BY day,start_time NULLS FIRST,event_id,title
            """,actor,actor,actor,actor,actor,from,until);
        Map<LocalDate,List<Map<String,Object>>> byDay=new LinkedHashMap<>();
        for(var entry:entries) {
            LocalDate day=calendarDate(entry.get("day"));
            byDay.computeIfAbsent(day,ignored->new ArrayList<>()).add(entry);
        }

        // The month view is a complete Sunday-to-Saturday grid.  Day/week views
        // use the same day records, which keeps the filtering and navigation
        // semantics identical across all views.
        LocalDate gridFrom=from;
        LocalDate gridUntil=until.minusDays(1);
        if("MONTH".equals(view)) {
            gridFrom=from.minusDays(from.getDayOfWeek().getValue()%7L);
            gridUntil=until.minusDays(1);
            gridUntil=gridUntil.plusDays(6L-gridUntil.getDayOfWeek().getValue()%7L);
        }
        List<Map<String,Object>> days=new ArrayList<>();
        for(LocalDate day=gridFrom; !day.isAfter(gridUntil); day=day.plusDays(1)) {
            var dayEntries=byDay.getOrDefault(day,List.of());
            days.add(Map.of("date",day,"inPeriod",!day.isBefore(from)&&!day.isAfter(until.minusDays(1)),
                "entries",dayEntries,"count",dayEntries.size()));
        }
        long ceremonyCount=entries.stream().filter(e->"Ceremony".equals(e.get("kind"))).count();
        long taskCount=entries.stream().filter(e->"Task".equals(e.get("kind"))).count();
        long scheduleCount=entries.stream().filter(e->"Staff schedule".equals(e.get("kind"))).count();
        long span=until.toEpochDay()-from.toEpochDay();
        var result=new LinkedHashMap<String,Object>();
        result.put("date",date); result.put("period",view); result.put("from",from); result.put("until",until.minusDays(1));
        result.put("entries",entries); result.put("days",days); result.put("entryCount",entries.size());
        result.put("ceremonyCount",ceremonyCount); result.put("taskCount",taskCount); result.put("scheduleCount",scheduleCount);
        result.put("previous",from.minusDays(span)); result.put("next",until);
        return result;
    }
}
