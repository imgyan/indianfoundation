package com.attendance.security;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import com.attendance.service.ActiveSessionService;

class SingleActiveSessionFilterTest {

    private final ActiveSessionService activeSessionService =
            mock(ActiveSessionService.class);

    private final SingleActiveSessionFilter filter =
            new SingleActiveSessionFilter(activeSessionService);

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    private void authenticate() {
        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(
                        "EMP-TEST-01",
                        "",
                        List.of(new SimpleGrantedAuthority("ROLE_EMPLOYEE"))));
    }

    @Test
    void currentSessionShouldBeAllowed() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpSession session = new MockHttpSession();
        request.setServletPath("/api/attendance/today");
        request.setSession(session);

        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();
        AtomicBoolean reachedController = new AtomicBoolean(false);

        authenticate();
        when(activeSessionService.isCurrent("EMP-TEST-01", session.getId()))
                .thenReturn(true);

        filter.doFilter(request, response, (req, res) -> {
            reachedController.set(true);
        });

        assertTrue(reachedController.get());
        assertEquals(200, response.getStatus());
        verify(activeSessionService).isCurrent("EMP-TEST-01", session.getId());
    }

    @Test
    void replacedSessionShouldReceiveUnauthorizedAndBeInvalidated() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpSession session = new MockHttpSession();
        request.setServletPath("/api/attendance/today");
        request.setSession(session);

        MockHttpServletResponse response = new MockHttpServletResponse();
        AtomicBoolean reachedController = new AtomicBoolean(false);

        authenticate();
        when(activeSessionService.isCurrent("EMP-TEST-01", session.getId()))
                .thenReturn(false);

        filter.doFilter(request, response, (req, res) -> {
            reachedController.set(true);
        });

        assertFalse(reachedController.get());
        assertEquals(401, response.getStatus());
        assertTrue(session.isInvalid());
        assertNull(SecurityContextHolder.getContext().getAuthentication());
        assertTrue(response.getContentAsString().contains("signed in on another device"));
    }

    @Test
    void staticDashboardPageShouldBypassActiveSessionFilter() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setServletPath("/dashboard.html");

        MockHttpServletResponse response = new MockHttpServletResponse();
        AtomicBoolean reachedPage = new AtomicBoolean(false);

        authenticate();

        filter.doFilter(request, response, (req, res) -> {
            reachedPage.set(true);
        });

        assertTrue(reachedPage.get());
        assertEquals(200, response.getStatus());
        verifyNoInteractions(activeSessionService);
    }

    @Test
    void loginEndpointShouldNotBeBlocked() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setServletPath("/api/auth/login");

        MockHttpServletResponse response = new MockHttpServletResponse();
        AtomicBoolean reachedController = new AtomicBoolean(false);

        authenticate();

        filter.doFilter(request, response, (req, res) -> {
            reachedController.set(true);
        });

        assertTrue(reachedController.get());
        verifyNoInteractions(activeSessionService);
    }

    @Test
    void csrfEndpointShouldNotBeBlocked() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setServletPath("/api/auth/csrf");

        MockHttpServletResponse response = new MockHttpServletResponse();
        AtomicBoolean reachedController = new AtomicBoolean(false);

        authenticate();

        filter.doFilter(request, response, (req, res) -> {
            reachedController.set(true);
        });

        assertTrue(reachedController.get());
        verifyNoInteractions(activeSessionService);
    }
}
