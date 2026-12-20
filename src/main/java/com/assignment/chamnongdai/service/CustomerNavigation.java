package com.assignment.chamnongdai.service;

import com.assignment.chamnongdai.repository.Store;
import com.assignment.chamnongdai.security.Access;
import jakarta.servlet.http.HttpServletRequest;
import java.util.*;
import java.util.regex.Pattern;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Presentation context only. Every remembered selection is re-authorized on each rendered page. */
@Service
@Transactional(readOnly=true)
public class CustomerNavigation {
    private static final String EVENT="customer.navigation.event", SPACE="customer.navigation.workspace";
    private static final Pattern EVENT_PATH=Pattern.compile("^/events/(\\d+)(?:/.*)?$");
    private static final Pattern SPACE_PATH=Pattern.compile("^/workspaces/(\\d+)(?:/.*)?$");
    private final Store db;
    private final Access access;
    private final WorkspaceService workspaces;
    public CustomerNavigation(Store db,Access access,WorkspaceService workspaces) {
        this.db=db; this.access=access; this.workspaces=workspaces;
    }
    private List<Map<String,Object>> events(long actor) {
        return db.rows("""
            SELECT w.id,w.workspace_id,w.name,w.status,w.show_invitations,w.show_seating,
              CASE WHEN w.owner_id=? THEN 'OWNER' ELSE m.role END AS event_role
            FROM wedding w LEFT JOIN event_member m ON m.event_id=w.id AND m.user_id=?
            WHERE w.owner_id=? OR m.user_id IS NOT NULL
            ORDER BY (w.status IN ('ACTIVE','PREPARING','READY','DRAFT')) DESC,w.event_date DESC,w.id DESC
            """,actor,actor,actor);
    }
    private static Long id(Object value) { return value instanceof Number n ? n.longValue() : null; }
    private static Long pathId(Pattern pattern,String path) {
        var match=pattern.matcher(path);
        if (!match.matches()) return null;
        try { return Long.valueOf(match.group(1)); } catch (NumberFormatException ignored) { return null; }
    }
    private static Map<String,Object> find(List<Map<String,Object>> rows,Long selected) {
        if (selected==null) return null;
        return rows.stream().filter(row -> selected.equals(id(row.get("id")))).findFirst().orElse(null);
    }
    public Map<String,Object> context(long actor,HttpServletRequest request) {
        var weddings=events(actor);
        var spaces=workspaces.directory(actor);
        var session=request.getSession();
        Long routeEvent=pathId(EVENT_PATH,request.getServletPath());
        Long routeSpace=pathId(SPACE_PATH,request.getServletPath());
        var space=find(spaces,routeSpace!=null ? routeSpace : id(session.getAttribute(SPACE)));
        var wedding=find(weddings,routeEvent!=null ? routeEvent : id(session.getAttribute(EVENT)));
        if (routeSpace!=null && (wedding==null || !routeSpace.equals(id(wedding.get("workspace_id"))))) wedding=null;
        if (wedding==null) {
            Long spaceId=space==null ? null : id(space.get("id"));
            wedding=weddings.stream().filter(row -> spaceId==null || spaceId.equals(id(row.get("workspace_id")))).findFirst().orElse(null);
        }
        if (wedding!=null) {
            space=find(spaces,id(wedding.get("workspace_id")));
            session.setAttribute(EVENT,id(wedding.get("id")));
        } else session.removeAttribute(EVENT);
        if (space==null && routeEvent==null && routeSpace==null && !spaces.isEmpty()) space=spaces.getFirst();
        if (space!=null) session.setAttribute(SPACE,id(space.get("id"))); else session.removeAttribute(SPACE);
        String role=wedding==null ? "" : (String)wedding.get("event_role");
        Set<String> grants=wedding==null ? Set.of() : access.financialReadPermissions(id(wedding.get("id")),actor);
        var nav=new HashMap<String,Object>();
        nav.put("events",weddings); nav.put("spaces",spaces);
        nav.put("event",wedding==null ? Map.of() : wedding); nav.put("space",space==null ? Map.of() : space);
        nav.put("hasEvent",wedding!=null); nav.put("hasSpace",space!=null);
        nav.put("owner",role.equals("OWNER")); nav.put("manage",Set.of("OWNER","MANAGER").contains(role));
        nav.put("finance",Set.of("OWNER","MANAGER","FINANCE").contains(role));
        nav.put("record",Set.of("OWNER","MANAGER","CASHIER").contains(role));
        nav.put("guests",wedding!=null && !role.equals("FAMILY_MEMBER"));
        nav.put("attendance",Set.of("OWNER","MANAGER","CASHIER","RECEPTION").contains(role));
        nav.put("guestOps",Set.of("OWNER","MANAGER","RECEPTION").contains(role));
        nav.put("gifts",role.equals("CASHIER") || grants.contains("gift.read.all"));
        nav.put("reports",grants.contains("report.read")); nav.put("cashier",role.equals("CASHIER"));
        nav.put("history",space!=null && Boolean.TRUE.equals(space.get("history_allowed")));
        return nav;
    }
    public String select(long actor,Long eventId,Long workspaceId,HttpServletRequest request) {
        if ((eventId==null)==(workspaceId==null)) throw new IllegalArgumentException("Choose one navigation context");
        var session=request.getSession();
        if (eventId!=null) {
            var wedding=find(events(actor),eventId);
            if (wedding==null) throw new AccessDeniedException("Event access denied");
            session.setAttribute(EVENT,eventId);
            session.removeAttribute(SPACE);
            return "/events/"+eventId;
        }
        workspaces.scope(workspaceId,actor,false);
        session.setAttribute(SPACE,workspaceId); session.removeAttribute(EVENT);
        return "/workspaces/"+workspaceId;
    }
}
