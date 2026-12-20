package com.assignment.chamnongdai.service;

import com.assignment.chamnongdai.repository.Store;
import com.assignment.chamnongdai.security.Access;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.access.AccessDeniedException;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

class CustomerNavigationTest {
    private final Store db=mock(Store.class);
    private final Access access=mock(Access.class);
    private final WorkspaceService spaces=mock(WorkspaceService.class);
    private final CustomerNavigation navigation=new CustomerNavigation(db,access,spaces);
    private Map<String,Object> wedding(long id,long workspace,String role) {
        return Map.of("id",id,"workspace_id",workspace,"name","Fixture wedding","status","ACTIVE",
            "event_role",role,"show_invitations",true,"show_seating",false);
    }
    private void available(List<Map<String,Object>> events,List<Map<String,Object>> workspaces) {
        when(db.rows(anyString(),eq(1L),eq(1L),eq(1L))).thenReturn(events);
        when(spaces.directory(1L)).thenReturn(workspaces);
        when(access.financialReadPermissions(anyLong(),eq(1L))).thenReturn(Set.of());
    }
    @Test void revokedRememberedWeddingIsNeverUsedToBuildLinks() {
        available(List.of(wedding(42L,9L,"RECEPTION")),List.of());
        var request=new MockHttpServletRequest(); request.setServletPath("/profile");
        request.getSession().setAttribute("customer.navigation.event",999L);
        var nav=navigation.context(1L,request);
        assertEquals(42L,((Map<?,?>)nav.get("event")).get("id"));
        assertFalse((boolean)nav.get("owner")); assertFalse((boolean)nav.get("finance"));
        assertTrue((boolean)nav.get("attendance"));
        verify(access,never()).financialReadPermissions(999L,1L);
    }
    @Test void directModuleRouteOverridesAnotherTabsRememberedContext() {
        available(List.of(wedding(42L,9L,"OWNER"),wedding(43L,10L,"VIEWER")),List.of());
        var request=new MockHttpServletRequest(); request.setServletPath("/events/43/guests");
        request.getSession().setAttribute("customer.navigation.event",42L);
        when(access.financialReadPermissions(43L,1L)).thenReturn(Set.of("gift.read.all"));
        var nav=navigation.context(1L,request);
        assertEquals(43L,((Map<?,?>)nav.get("event")).get("id"));
        assertTrue((boolean)nav.get("gifts")); assertFalse((boolean)nav.get("reports"));
        assertFalse((boolean)nav.get("owner")); assertFalse((boolean)nav.get("finance"));
    }
    @Test void workspaceWithoutAccessibleWeddingDoesNotReuseAnotherWorkspacesLinks() {
        var space=Map.<String,Object>of("id",10L,"name","Workspace","access_role","MEMBER","history_allowed",false);
        available(List.of(wedding(42L,9L,"OWNER")),List.of(space));
        var request=new MockHttpServletRequest(); request.setServletPath("/workspaces/10/settings");
        request.getSession().setAttribute("customer.navigation.event",42L);
        var nav=navigation.context(1L,request);
        assertFalse((boolean)nav.get("hasEvent")); assertTrue((boolean)nav.get("hasSpace"));
        assertFalse((boolean)nav.get("history"));
    }
    @Test void unauthorizedSelectionDoesNotReplaceTheCurrentContext() {
        available(List.of(wedding(42L,9L,"OWNER")),List.of());
        var request=new MockHttpServletRequest(); request.getSession().setAttribute("customer.navigation.event",42L);
        assertThrows(AccessDeniedException.class,()->navigation.select(1L,999L,null,request));
        assertEquals(42L,request.getSession().getAttribute("customer.navigation.event"));
        doThrow(new AccessDeniedException("Workspace access denied")).when(spaces).scope(99L,1L,false);
        assertThrows(AccessDeniedException.class,()->navigation.select(1L,null,99L,request));
        assertEquals(42L,request.getSession().getAttribute("customer.navigation.event"));
    }
    @Test void contextSelectionUsesOnlyAuthorizedInternalDestinations() {
        available(List.of(wedding(42L,9L,"OWNER")),List.of());
        var request=new MockHttpServletRequest();
        assertEquals("/events/42",navigation.select(1L,42L,null,request));
        assertThrows(IllegalArgumentException.class,()->navigation.select(1L,42L,9L,request));
        assertThrows(IllegalArgumentException.class,()->navigation.select(1L,null,null,request));
    }
}
