package com.assignment.chamnongdai.controller;

import com.assignment.chamnongdai.repository.Store;
import com.assignment.chamnongdai.security.Access;
import java.util.Set;
import org.springframework.stereotype.Component;
import org.springframework.ui.Model;

@Component
class EventPageContext {
    private final Store db;
    private final Access access;

    EventPageContext(Store db, Access access) {
        this.db = db;
        this.access = access;
    }

    String populate(long event, long actor, Model model) {
        String role = access.eventRole(event, actor);
        var permissions = access.financialReadPermissions(event, actor);
        boolean seesRates = Set.of("OWNER", "MANAGER", "FINANCE", "CASHIER").contains(role)
                || permissions.contains("report.read");
        var wedding = seesRates
                ? db.one("SELECT w.*,event_fx_at(w.id,now()) AS active_fx FROM wedding w WHERE w.id=?", event)
                : db.one("""
                        SELECT id, event_code, show_seating, show_invitations, name, status, ceremony_code, bride, groom, event_date, host_name,
                               venue, venue_address, event_contact FROM wedding WHERE id=?
                        """, event);
        if (seesRates) wedding.put("fx", wedding.get("active_fx"));
        model.addAttribute("seesRates", seesRates);
        model.addAttribute("event", wedding);
        model.addAttribute("eventRole", role);
        model.addAttribute("actorId", actor);
        model.addAttribute("canManage", Set.of("OWNER", "MANAGER").contains(role));
        model.addAttribute("canRecord", Set.of("OWNER", "MANAGER", "CASHIER").contains(role));
        model.addAttribute("canReview", Set.of("OWNER", "MANAGER", "FINANCE").contains(role));
        model.addAttribute("canFinance", Set.of("OWNER", "MANAGER", "FINANCE").contains(role));
        model.addAttribute("readGifts", role.equals("CASHIER") || permissions.contains("gift.read.all"));
        model.addAttribute("readReports", permissions.contains("report.read"));
        model.addAttribute("exportReports", permissions.contains("report.export"));
        model.addAttribute("canGuests", Set.of("OWNER", "MANAGER", "CASHIER", "RECEPTION").contains(role));
        return role;
    }
}
