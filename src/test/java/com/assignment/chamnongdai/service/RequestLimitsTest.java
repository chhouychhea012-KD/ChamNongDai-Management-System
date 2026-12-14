package com.assignment.chamnongdai.service;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class RequestLimitsTest {
    @Test void bucketsIsolateActorsAndSuccessfulLoginCanClearOwnAttempts() {
        var limits=new RequestLimits();
        assertTrue(limits.allow("a",1,60));
        assertFalse(limits.allow("a",1,60));
        assertTrue(limits.allow("b",1,60));
        limits.clear("a");
        assertTrue(limits.allow("a",1,60));
    }

    @Test void progressiveDelaysExpireAndSuccessfulSignInStartsFresh() {
        var clock = org.mockito.Mockito.mock(java.time.Clock.class);
        org.mockito.Mockito.when(clock.instant()).thenReturn(java.time.Instant.ofEpochSecond(1000));
        var limits = new RequestLimits(clock);
        for (int i=0; i<3; i++) limits.loginFailed("a");
        assertEquals(0, limits.retryAfter("a"));
        limits.loginFailed("a");
        assertEquals(5, limits.retryAfter("a"));
        assertEquals(0, limits.retryAfter("b"));
        org.mockito.Mockito.when(clock.instant()).thenReturn(java.time.Instant.ofEpochSecond(1005));
        assertEquals(0, limits.retryAfter("a"));
        limits.loginFailed("a");
        assertEquals(10, limits.retryAfter("a"));
        limits.loginSucceeded("a");
        assertEquals(0, limits.retryAfter("a"));
        for (int i=0; i<15; i++) limits.loginFailed("b");
        assertEquals(300, limits.retryAfter("b"));
        org.mockito.Mockito.when(clock.instant()).thenReturn(java.time.Instant.ofEpochSecond(2000));
        limits.loginFailed("b");
        assertEquals(0, limits.retryAfter("b"));
    }

    @Test void savedNavigationKeepsOnlyLocalPagePathsAndHonorsRole() {
        var destinations = new com.assignment.chamnongdai.security.LoginDestination();
        var response = new org.springframework.mock.web.MockHttpServletResponse();
        var request = new org.springframework.mock.web.MockHttpServletRequest("GET", "/app/events/27/guests");
        request.setContextPath("/app");
        request.setServerName("untrusted.example");
        destinations.saveRequest(request, response);
        var session = request.getSession();
        assertEquals("/events/27/guests", destinations.consume(session, false));
        assertEquals("/dashboard", destinations.consume(session, false));
        for (var uri : java.util.List.of("/admin/directory", "//untrusted.example", "/events/%2Fhidden", "/invite/private", "/profile/../admin")) {
            request.setRequestURI("/app" + uri);
            destinations.saveRequest(request, response);
            assertEquals("/dashboard", destinations.consume(session, false));
        }
        request.setRequestURI("/app/profile");
        request.setQueryString("token=private");
        destinations.saveRequest(request, response);
        assertEquals("/dashboard", destinations.consume(session, false));
        request.setQueryString(null);
        request.setMethod("POST");
        destinations.saveRequest(request, response);
        assertEquals("/dashboard", destinations.consume(session, false));
    }
}

