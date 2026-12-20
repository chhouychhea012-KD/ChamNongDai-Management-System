package com.assignment.chamnongdai.service;

import com.assignment.chamnongdai.controller.AdminController;
import com.assignment.chamnongdai.repository.Store;
import com.assignment.chamnongdai.security.Access;
import java.security.Principal;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.ui.ExtendedModelMap;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class SuperAdminOverviewTest {
    @Test void aNormalAdminCannotRequestTheSuperAdminViewEvenWithTheOverviewParameter() {
        Store db=mock(Store.class);
        when(db.rows(contains("WHERE email=? AND enabled"),any())).thenReturn(List.of(Map.of("id",2L,"role","ADMIN")));
        var access=new Access(db);
        var overview=mock(SuperAdminOverview.class);
        var controller=new AdminController(db,access,null,null,null,null,null,null,null,overview);
        Principal principal=()->"admin@example.test";
        assertThrows(AccessDeniedException.class,()->controller.index(principal,new ExtendedModelMap(),"","","",1,"newest","overview"));
        verifyNoInteractions(overview);
    }

    @Test void theServiceRejectsUnauthorizedActorsBeforeReadingAnyMetrics() {
        Store db=mock(Store.class);
        var notices=mock(NotificationService.class);
        var overview=new SuperAdminOverview(db,new PlatformService(db),notices);
        assertThrows(AccessDeniedException.class,()->overview.load(42));
        verify(db).exists(contains("AND enabled"),eq(42L),eq(true));
        verifyNoMoreInteractions(db);
        verifyNoInteractions(notices);
    }

    @Test void existingDirectoryRequestsRemainOnTheExistingAdminPage() {
        Store db=mock(Store.class);
        Access access=mock(Access.class);
        PlatformService platform=mock(PlatformService.class);
        IdentityService identity=mock(IdentityService.class);
        SuperAdminOverview overview=mock(SuperAdminOverview.class);
        when(access.user(any())).thenReturn(Map.of("role","SUPER_ADMIN"));
        when(access.id(any())).thenReturn(1L);
        when(db.one(anyString(),any(Object[].class))).thenReturn(Map.of());
        when(platform.directory(anyLong(),anyString(),anyString(),anyString(),anyInt(),anyString())).thenReturn(List.of());
        var controller=new AdminController(db,access,null,null,platform,identity,null,null,null,overview);
        assertEquals("admin/index",controller.index(()->"owner@example.test",new ExtendedModelMap(),"","","",1,"newest","users"));
        assertEquals("admin/index",controller.index(()->"owner@example.test",new ExtendedModelMap(),"search","","",1,"newest",""));
        verifyNoInteractions(overview);
    }
}
