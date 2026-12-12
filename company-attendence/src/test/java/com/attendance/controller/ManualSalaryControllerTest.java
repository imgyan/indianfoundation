package com.attendance.controller;

import com.attendance.entity.Employee;
import com.attendance.repository.EmployeeRepository;
import com.attendance.service.SalaryManagementService;
import com.attendance.service.SalaryCsvExportService;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

import java.util.Optional;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ManualSalaryControllerTest {

    private SalaryManagementService salaryService;
    private EmployeeRepository employeeRepository;
    private SalaryCsvExportService csvExportService;
    private ManualSalaryController controller;

    @BeforeEach
    void setUp() {
        salaryService = mock(SalaryManagementService.class);
        employeeRepository = mock(EmployeeRepository.class);
        csvExportService = mock(SalaryCsvExportService.class);
        controller = new ManualSalaryController(
                salaryService, employeeRepository, csvExportService);
    }

    private UsernamePasswordAuthenticationToken employeeAuth(String username) {
        return new UsernamePasswordAuthenticationToken(
                username,
                "password",
                List.of(new SimpleGrantedAuthority("ROLE_EMPLOYEE")));
    }

    private UsernamePasswordAuthenticationToken adminAuth() {
        return new UsernamePasswordAuthenticationToken(
                "admin",
                "password",
                List.of(new SimpleGrantedAuthority("ROLE_ADMIN")));
    }

    @Test
    void employeeSalaryUsesAuthenticatedEmployeeIdentity() {
        Employee employee = new Employee();
        employee.setEmployeeId("EMP001");
        employee.setUsername("employee1");
        employee.setActive(true);

        when(employeeRepository.findByEmployeeIdOrUsername(
                "employee1", "employee1"))
                .thenReturn(Optional.of(employee));

        var response = controller.getMySalary(employeeAuth("employee1"));

        assertEquals(200, response.getStatusCode().value());

        verify(salaryService).getEmployeeStructures("EMP001");
        verify(salaryService, never()).getEmployeeStructures("employee1");
    }

    @Test
    void employeeSalaryRejectsMissingEmployee() {
        when(employeeRepository.findByEmployeeIdOrUsername(
                "unknown", "unknown"))
                .thenReturn(Optional.empty());

        assertThrows(
                AccessDeniedException.class,
                () -> controller.getMySalary(employeeAuth("unknown")));

        verifyNoInteractions(salaryService);
    }

    @Test
    void employeeSalaryRejectsInactiveEmployee() {
        Employee employee = new Employee();
        employee.setEmployeeId("EMP002");
        employee.setActive(false);

        when(employeeRepository.findByEmployeeIdOrUsername(
                "employee2", "employee2"))
                .thenReturn(Optional.of(employee));

        assertThrows(
                AccessDeniedException.class,
                () -> controller.getMySalary(employeeAuth("employee2")));

        verifyNoInteractions(salaryService);
    }@Test
    void employeeRevisionHistoryUsesAuthenticatedEmployeeIdentity() {
        Employee employee = new Employee();
        employee.setEmployeeId("EMP003");
        employee.setActive(true);

        when(employeeRepository.findByEmployeeIdOrUsername(
                "employee3", "employee3"))
                .thenReturn(Optional.of(employee));

        var response = controller.getMySalaryRevisions(
                employeeAuth("employee3"));

        assertEquals(200, response.getStatusCode().value());
        verify(salaryService).getEmployeeRevisions("EMP003");
    }

    @Test
    void nonAdminCannotViewAnotherEmployeesSalary() {
        assertThrows(
                AccessDeniedException.class,
                () -> controller.getEmployeeSalary(
                        employeeAuth("employee1"), "EMP999"));

        verifyNoInteractions(salaryService);
    }

    @Test
    void nonAdminCannotViewSalaryRevisionHistory() {
        assertThrows(
                AccessDeniedException.class,
                () -> controller.getEmployeeSalaryRevisions(
                        employeeAuth("employee1"), "EMP999"));

        verifyNoInteractions(salaryService);
    }

    @Test
    void adminCanViewSpecifiedEmployeeSalary() {
        when(salaryService.getEmployeeStructures("EMP999"))
                .thenReturn(List.of());

        var response = controller.getEmployeeSalary(
                adminAuth(), "EMP999");

        assertEquals(200, response.getStatusCode().value());
        verify(salaryService).getEmployeeStructures("EMP999");
    }
}
