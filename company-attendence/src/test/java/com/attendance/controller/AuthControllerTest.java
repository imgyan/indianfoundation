package com.attendance.controller;

import com.attendance.entity.Employee;
import com.attendance.repository.EmployeeRepository;
import com.attendance.service.ActiveSessionService;

import jakarta.servlet.http.HttpSession;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.SecurityContextRepository;

import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class AuthControllerTest {

    private final AuthenticationManager authenticationManager =
            mock(AuthenticationManager.class);

    private final SecurityContextRepository securityContextRepository =
            mock(SecurityContextRepository.class);

    private final EmployeeRepository employeeRepository =
            mock(EmployeeRepository.class);

    private final ActiveSessionService activeSessionService =
            mock(ActiveSessionService.class);

    private final AuthController controller = new AuthController(
            authenticationManager,
            securityContextRepository,
            employeeRepository,
            activeSessionService);

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    private Employee employee() {
        Employee employee = new Employee();
        employee.setEmployeeId("EMP-LOGIN-01");
        employee.setUsername("loginuser");
        employee.setName("Test Employee");
        employee.setRole("EMPLOYEE");
        employee.setActive(true);
        return employee;
    }

    @Test
    void successfulLoginMustActivateSessionBeforeSavingSecurityContext() {
        Authentication authentication = mock(Authentication.class);
        when(authentication.getName()).thenReturn("EMP-LOGIN-01");
        when(authenticationManager.authenticate(any(Authentication.class)))
                .thenReturn(authentication);
        when(employeeRepository.findByEmployeeId("EMP-LOGIN-01"))
                .thenReturn(Optional.of(employee()));

        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpServletResponse response = new MockHttpServletResponse();

        var result = controller.login(
                new AuthController.LoginRequest("loginuser", "password"),
                request,
                response);

        assertEquals(HttpStatus.OK, result.getStatusCode());

        HttpSession session = request.getSession(false);
        assertNotNull(session);
        assertFalse(((MockHttpSession) session).isInvalid());

        var order = inOrder(activeSessionService, securityContextRepository);
        order.verify(activeSessionService)
                .activate("EMP-LOGIN-01", session.getId());
        order.verify(securityContextRepository)
                .saveContext(any(SecurityContext.class), eq(request), eq(response));
    }

    @Test
    void activationFailureMustInvalidateSessionAndClearContext() {
        Authentication authentication = mock(Authentication.class);
        when(authentication.getName()).thenReturn("EMP-LOGIN-01");
        when(authenticationManager.authenticate(any(Authentication.class)))
                .thenReturn(authentication);
        when(employeeRepository.findByEmployeeId("EMP-LOGIN-01"))
                .thenReturn(Optional.of(employee()));

        MockHttpServletRequest request = new MockHttpServletRequest();
        AtomicReference<MockHttpSession> createdSession = new AtomicReference<>();

        doAnswer(invocation -> {
            createdSession.set((MockHttpSession) request.getSession(false));
            throw new RuntimeException("Database unavailable");
        }).when(activeSessionService)
                .activate(eq("EMP-LOGIN-01"), anyString());

        MockHttpServletResponse response = new MockHttpServletResponse();

        var result = controller.login(
                new AuthController.LoginRequest("loginuser", "password"),
                request,
                response);

        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, result.getStatusCode());
        assertNull(SecurityContextHolder.getContext().getAuthentication());

        assertNotNull(createdSession.get());
        assertTrue(createdSession.get().isInvalid());
        assertNull(request.getSession(false));

        verify(activeSessionService)
                .removeIfCurrent(eq("EMP-LOGIN-01"), anyString());
        verify(securityContextRepository, never())
                .saveContext(any(SecurityContext.class), any(), any());
    }

    @Test
    void invalidCredentialsMustNotInvalidateExistingSession() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpSession existingSession = new MockHttpSession();
        request.setSession(existingSession);

        MockHttpServletResponse response = new MockHttpServletResponse();

        when(authenticationManager.authenticate(any(Authentication.class)))
                .thenThrow(new BadCredentialsException("Invalid credentials"));

        var result = controller.login(
                new AuthController.LoginRequest("loginuser", "wrong-password"),
                request,
                response);

        assertEquals(HttpStatus.UNAUTHORIZED, result.getStatusCode());
        assertFalse(existingSession.isInvalid());

        verifyNoInteractions(employeeRepository);
        verifyNoInteractions(activeSessionService);
        verifyNoInteractions(securityContextRepository);
    }
}
