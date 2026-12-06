package com.attendance.controller;

import com.attendance.entity.Employee;
import com.attendance.repository.EmployeeRepository;
import com.attendance.service.ActiveSessionService;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthenticationManager authenticationManager;
    private final SecurityContextRepository securityContextRepository;
    private final EmployeeRepository employeeRepository;
    private final ActiveSessionService activeSessionService;

    public AuthController(
            AuthenticationManager authenticationManager,
            SecurityContextRepository securityContextRepository,
            EmployeeRepository employeeRepository,
            ActiveSessionService activeSessionService) {

        this.authenticationManager = authenticationManager;
        this.securityContextRepository = securityContextRepository;
        this.employeeRepository = employeeRepository;
        this.activeSessionService = activeSessionService;
    }

    @GetMapping("/csrf")
    public Map<String, String> csrf(CsrfToken csrfToken) {
        return Map.of("token", csrfToken.getToken());
    }

    @PostMapping("/login")
    public ResponseEntity<?> login(
            @RequestBody LoginRequest request,
            HttpServletRequest httpRequest,
            HttpServletResponse httpResponse) {

        if (request == null
                || request.loginId() == null
                || request.password() == null
                || request.loginId().isBlank()
                || request.password().isBlank()) {

            return ResponseEntity.badRequest()
                    .body(Map.of("message",
                            "Employee ID/Username and password are required."));
        }

        final Authentication authentication;

        try {
            authentication = authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(
                            request.loginId().trim(),
                            request.password()));

        } catch (AuthenticationException ex) {
            SecurityContextHolder.clearContext();

            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("message",
                            "Invalid Employee ID/Username or password."));
        }

        HttpSession newSession = null;
        String employeeId = null;
        boolean activeSessionActivationAttempted = false;

        try {
            Employee employee = employeeRepository
                    .findByEmployeeId(authentication.getName())
                    .orElseThrow(() ->
                            new IllegalStateException("Authenticated employee not found"));

            employeeId = employee.getEmployeeId();

            // Only after successful authentication, replace this browser's old session.
            HttpSession oldSession = httpRequest.getSession(false);

            SecurityContextHolder.clearContext();

            if (oldSession != null) {
                try {
                    oldSession.invalidate();
                } catch (IllegalStateException ignored) {
                    // The old session may already have expired.
                }
            }

            // Give this login a fresh session ID.
            newSession = httpRequest.getSession(true);

            // Register the new session before persisting its authenticated context.
            activeSessionActivationAttempted = true;
            activeSessionService.activate(employeeId, newSession.getId());

            SecurityContext context =
                    SecurityContextHolder.createEmptyContext();

            context.setAuthentication(authentication);
            SecurityContextHolder.setContext(context);

            securityContextRepository.saveContext(
                    context, httpRequest, httpResponse);

            return ResponseEntity.ok(Map.of(
                    "message", "Login successful",
                    "employeeId", employee.getEmployeeId(),
                    "username", employee.getUsername(),
                    "name", employee.getName(),
                    "role", employee.getRole()));

        } catch (Exception ex) {
            SecurityContextHolder.clearContext();

            // Clean up only this attempted session. Never remove a newer login.
            if (activeSessionActivationAttempted
                    && employeeId != null
                    && newSession != null) {
                try {
                    activeSessionService.removeIfCurrent(
                            employeeId, newSession.getId());
                } catch (Exception cleanupException) {
                    // Preserve the original login failure.
                }
            }

            if (newSession != null) {
                try {
                    newSession.invalidate();
                } catch (IllegalStateException ignored) {
                    // The new session may already have expired.
                }
            }

            // Do not expose internal database or server errors.
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                    .body(Map.of("message",
                            "Unable to establish your login session. Please try again."));
        }
    }

    @GetMapping("/me")
    public ResponseEntity<?> currentUser(Authentication authentication) {

        if (authentication == null || !authentication.isAuthenticated()) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("message", "Not logged in"));
        }

        return employeeRepository.findByEmployeeId(authentication.getName())
                .map(employee -> ResponseEntity.ok(Map.of(
                        "employeeId", employee.getEmployeeId(),
                        "username", employee.getUsername(),
                        "name", employee.getName(),
                        "email", employee.getEmail() == null ? "" : employee.getEmail(),
                        "department", employee.getDepartment() == null ? "" : employee.getDepartment(),
                        "designation", employee.getDesignation() == null ? "" : employee.getDesignation(),
                        "role", employee.getRole())))
                .orElseGet(() -> ResponseEntity.status(HttpStatus.NOT_FOUND)
                        .body(Map.of("message", "Employee not found")));
    }

    @PostMapping("/logout")
    public ResponseEntity<?> logout(
            HttpServletRequest request,
            HttpServletResponse response) {

        Authentication authentication =
                SecurityContextHolder.getContext().getAuthentication();

        HttpSession session = request.getSession(false);

        try {
            if (authentication != null && session != null) {
                activeSessionService.removeIfCurrent(
                        authentication.getName(),
                        session.getId());
            }
        } finally {
            SecurityContextHolder.clearContext();

            if (session != null) {
                try {
                    session.invalidate();
                } catch (IllegalStateException ignored) {
                    // The session may already have expired.
                }
            }
        }

        return ResponseEntity.ok(Map.of("message", "Logout successful"));
    }

    public record LoginRequest(String loginId, String password) {
    }
}
