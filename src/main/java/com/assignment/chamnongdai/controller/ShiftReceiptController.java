package com.assignment.chamnongdai.controller;

import com.assignment.chamnongdai.repository.Store;
import com.assignment.chamnongdai.security.Access;
import java.security.Principal;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@Controller
@RequestMapping("/events/{event}/cash/shifts")
public class ShiftReceiptController {
    private static final int PAGE_SIZE = 50;
    private final Store db;
    private final Access access;
    private final EventPageContext pages;

    public ShiftReceiptController(Store db, Access access, EventPageContext pages) {
        this.db = db;
        this.access = access;
        this.pages = pages;
    }

    @GetMapping("/{shift}/receipts")
    public String receipts(@PathVariable long event, @PathVariable long shift,
                           @RequestParam(defaultValue="1") int page, Principal principal, Model model) {
        long actor = access.id(principal);
        String role = access.require(event, actor, "OWNER", "MANAGER", "FINANCE", "CASHIER");
        if (page < 1) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        var shifts = db.rows("""
                SELECT s.id, s.opened_at AT TIME ZONE 'Asia/Phnom_Penh' AS opened,
                       coalesce(s.station_name_at_open, st.name) AS station, u.display_name AS cashier
                FROM cashier_shift s JOIN station st ON st.id=s.station_id JOIN app_user u ON u.id=s.user_id
                WHERE s.event_id=? AND s.id=? AND (?=false OR s.user_id=?)
                """, event, shift, role.equals("CASHIER"), actor);
        if (shifts.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        var receipts = db.rows("""
                SELECT r.gift_id, r.giver, r.recorded_at AT TIME ZONE 'Asia/Phnom_Penh' AS recorded,
                       r.usd, r.khr, r.pending_usd, r.pending_khr,
                       (SELECT count(*) FROM adjustment a JOIN payment p ON p.id=a.payment_id
                        WHERE p.gift_id=g.id AND a.status IN ('PENDING','AUTHORIZED')) AS pending
                FROM gift g JOIN gift_receipt r ON r.event_id=g.event_id AND r.gift_id=g.id AND r.version=1
                WHERE g.event_id=? AND g.shift_at_receipt=? AND (?=false OR g.created_by=?)
                ORDER BY g.id DESC LIMIT ? OFFSET ?
                """, event, shift, role.equals("CASHIER"), actor, PAGE_SIZE + 1, ((long)page - 1) * PAGE_SIZE);
        pages.populate(event, actor, model);
        model.addAttribute("shift", shifts.getFirst());
        model.addAttribute("receipts", receipts.subList(0, Math.min(PAGE_SIZE, receipts.size())));
        model.addAttribute("page", page);
        model.addAttribute("hasNext", receipts.size() > PAGE_SIZE);
        return "event/shift-receipts";
    }
}
