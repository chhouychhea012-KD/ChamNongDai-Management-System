package com.assignment.chamnongdai.controller;
import com.assignment.chamnongdai.repository.Store;
import com.assignment.chamnongdai.security.Access;
import com.assignment.chamnongdai.service.CeremonyService;
import java.security.Principal;
import java.time.LocalDate;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

@Controller
public class CeremonyController {
    private final Access access;
    private final Store db;
    private final CeremonyService ceremonies;
    public CeremonyController(Access access,Store db,CeremonyService ceremonies){this.access=access;this.db=db;this.ceremonies=ceremonies;}
    @GetMapping("/calendar")
    public String calendar(@RequestParam(required=false) LocalDate date,@RequestParam(defaultValue="MONTH") String period,Principal p,Model m) {
        if (p == null) return "redirect:/login";
        m.addAllAttributes(ceremonies.calendar(access.id(p),date,period));
        return "dashboard/calendar";
    }
    @GetMapping("/admin/ceremony-types")
    public String types(Principal p,Model m) {
        access.admin(p,true);
        m.addAttribute("types",db.rows("SELECT * FROM ceremony_type ORDER BY name_en"));
        m.addAttribute("groupDefaults",db.rows("SELECT * FROM ceremony_group_default ORDER BY ceremony_code,position,id"));
        return "admin/ceremony-types";
    }
    @PostMapping("/admin/ceremony-types/groups")
    public String groups(@RequestParam String ceremony,@RequestParam String en,@RequestParam String km,@RequestParam String side,
                         @RequestParam int position,@RequestParam(defaultValue="false") boolean active,Principal p) {
        ceremonies.groupDefault(access.id(p),ceremony,en,km,side,position,active);
        return "redirect:/admin/ceremony-types";
    }
    @PostMapping("/admin/ceremony-types/template")
    public String template(@RequestParam String ceremony,@RequestParam(defaultValue="") String en,@RequestParam(defaultValue="") String km,
                           @RequestParam(defaultValue="false") boolean seating,@RequestParam(defaultValue="false") boolean invitations,Principal p) {
        ceremonies.template(access.id(p),ceremony,en,km,seating,invitations);
        return "redirect:/admin/ceremony-types";
    }
    @PostMapping("/admin/ceremony-types/fields")
    public String field(@RequestParam String ceremony,@RequestParam String code,@RequestParam String label,@RequestParam String kind,
                        @RequestParam(defaultValue="") String choices,@RequestParam int position,@RequestParam(defaultValue="false") boolean required,Principal p) {
        ceremonies.field(access.id(p),ceremony,code,label,kind,choices,position,required);
        return "redirect:/admin/ceremony-types";
    }
    @PostMapping("/events/{event}/setup/fields")
    public String fieldValue(@PathVariable long event,@RequestParam long field,@RequestParam String value,Principal p) {
        ceremonies.fieldValue(event,access.id(p),field,value);
        return "redirect:/events/"+event+"/setup";
    }
    @PostMapping("/admin/ceremony-types")
    public String type(@ModelAttribute CeremonyService.Type form,Principal p) {
        ceremonies.saveType(access.id(p),form);
        return "redirect:/admin/ceremony-types";
    }
    @GetMapping("/events/{event}/setup")
    public String setup(@PathVariable long event,Principal p,Model m) {
        long actor=access.id(p);
        access.require(event,actor,"OWNER","MANAGER");
        m.addAttribute("event",db.one("""
            SELECT *,ceremony_timezone(id) AS timezone,to_char(ceremony_start AT TIME ZONE ceremony_timezone(id),'YYYY-MM-DD"T"HH24:MI') AS start_local,
                to_char(ceremony_end AT TIME ZONE ceremony_timezone(id),'YYYY-MM-DD"T"HH24:MI') AS end_local FROM wedding WHERE id=?
            """,event));
        m.addAttribute("owner","OWNER".equals(access.eventRole(event,actor)));
        m.addAttribute("staff",db.rows("""
            SELECT u.id,u.display_name FROM app_user u JOIN wedding w ON w.id=?
            WHERE u.enabled AND (u.id=w.owner_id OR EXISTS(SELECT 1 FROM event_member WHERE event_id=w.id AND user_id=u.id))
            ORDER BY u.display_name,u.id
            """,event));
        m.addAttribute("stations",db.rows("SELECT id,name FROM station WHERE event_id=? AND enabled ORDER BY name",event));
        m.addAttribute("schedule",db.rows("""
            SELECT s.id,u.display_name,st.name,s.notes,s.assigned_role,s.starts_at AT TIME ZONE ceremony_timezone(s.event_id) AS start_time,
                s.ends_at AT TIME ZONE ceremony_timezone(s.event_id) AS end_time FROM staff_schedule s JOIN app_user u ON u.id=s.staff_id
                JOIN station st ON st.id=s.station_id WHERE s.event_id=? ORDER BY s.starts_at,s.id
            """,event));
        m.addAttribute("stationGaps",db.rows("""
            SELECT st.name FROM station st JOIN wedding w ON w.id=st.event_id
            LEFT JOIN LATERAL (
                SELECT range_agg(tstzrange(s.starts_at,s.ends_at,'[)')) AS periods
                FROM staff_schedule s JOIN app_user u ON u.id=s.staff_id AND u.enabled AND u.lifecycle='ACTIVE'
                WHERE s.station_id=st.id AND s.event_id=w.id AND (s.staff_id=w.owner_id OR EXISTS(
                    SELECT 1 FROM event_member m WHERE m.event_id=w.id AND m.user_id=s.staff_id AND m.role IN ('MANAGER','CASHIER')))
            ) staffing ON true
            WHERE st.event_id=? AND st.enabled AND (
                staffing.periods IS NULL OR CASE WHEN w.ceremony_start IS NOT NULL AND w.ceremony_end IS NOT NULL THEN
                    NOT (staffing.periods @> tstzrange(w.ceremony_start,w.ceremony_end,'[)'))
                ELSE NOT (staffing.periods && tstzrange(w.event_date::timestamp AT TIME ZONE ceremony_timezone(w.id),
                    (w.event_date+1)::timestamp AT TIME ZONE ceremony_timezone(w.id),'[)')) END)
            ORDER BY st.name,st.id
            """,event));
        m.addAttribute("fields",db.rows("""
            SELECT f.*,v.value,EXISTS(SELECT 1 FROM event_required_field r WHERE r.event_id=w.id AND r.field_id=f.id) AS required FROM wedding w JOIN ceremony_field f ON f.ceremony_code=w.ceremony_code
            LEFT JOIN ceremony_field_value v ON v.field_id=f.id AND v.event_id=w.id WHERE w.id=? AND f.active ORDER BY f.position,f.id
            """,event));
        return "event/setup";
    }
    @PostMapping("/events/{event}/setup/settings")
    public String settings(@PathVariable long event,@ModelAttribute CeremonyService.Settings form,Principal p) {
        ceremonies.settings(event,access.id(p),form);
        return "redirect:/events/"+event+"/setup";
    }
    @PostMapping("/events/{event}/setup/profile")
    public String profile(@PathVariable long event,@ModelAttribute CeremonyService.Profile form,Principal p) {
        ceremonies.profile(event,access.id(p),form);
        return "redirect:/events/"+event+"/setup";
    }
    @PostMapping("/events/{event}/setup/schedule")
    public String schedule(@PathVariable long event,@ModelAttribute CeremonyService.Schedule form,Principal p) {
        ceremonies.schedule(event,access.id(p),form);
        return "redirect:/events/"+event+"/setup";
    }
    @PostMapping("/events/{event}/setup/schedule/remove")
    public String remove(@PathVariable long event,@RequestParam long id,Principal p) {
        ceremonies.unschedule(event,access.id(p),id);
        return "redirect:/events/"+event+"/setup";
    }
}
