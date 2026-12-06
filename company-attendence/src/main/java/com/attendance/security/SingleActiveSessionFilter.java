package com.attendance.security;

import java.io.IOException;

import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import com.attendance.service.ActiveSessionService;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

public class SingleActiveSessionFilter extends OncePerRequestFilter {

    private static final String SESSION_REPLACED_MESSAGE =
            "{\"message\":\"Your account was signed in on another device. Please sign in again.\"}";

    private final ActiveSessionService activeSessionService;

    public SingleActiveSessionFilter(ActiveSessionService activeSessionService) {
        this.activeSessionService = activeSessionService;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getServletPath();

        // A previous device must be allowed to authenticate again.
        // Enforce active sessions on APIs. Let static pages load so their
        // JavaScript can handle a 401 and redirect the displaced browser.
        return !path.startsWith("/api/")
                || "/api/auth/login".equals(path)
                || "/api/auth/csrf".equals(path);
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain) throws ServletException, IOException {

        Authentication authentication =
                SecurityContextHolder.getContext().getAuthentication();

        if (authentication == null
                || !authentication.isAuthenticated()
                || authentication instanceof AnonymousAuthenticationToken) {
            filterChain.doFilter(request, response);
            return;
        }

        HttpSession session = request.getSession(false);

        boolean validSession = session != null
                && activeSessionService.isCurrent(
                        authentication.getName(), session.getId());

        if (validSession) {
            filterChain.doFilter(request, response);
            return;
        }

        // This browser is no longer the active device for this account.
        SecurityContextHolder.clearContext();

        if (session != null) {
            try {
                session.invalidate();
            } catch (IllegalStateException ignored) {
                // The session may already have expired.
            }
        }

        response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        response.setCharacterEncoding("UTF-8");
        response.setContentType("application/json");
        response.getWriter().write(SESSION_REPLACED_MESSAGE);
    }
}
