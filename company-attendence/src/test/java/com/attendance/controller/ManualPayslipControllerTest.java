package com.attendance.controller;

import com.attendance.entity.Employee;
import com.attendance.entity.ManualPayslip;
import com.attendance.repository.EmployeeRepository;
import com.attendance.service.ManualPayslipPdfService;
import com.attendance.service.ManualPayslipService;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.Resource;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ManualPayslipControllerTest {

    private ManualPayslipService payslipService;
    private ManualPayslipPdfService pdfService;
    private EmployeeRepository employeeRepository;
    private ManualPayslipController controller;

    @BeforeEach
    void setUp() {
        payslipService = mock(ManualPayslipService.class);
        pdfService = mock(ManualPayslipPdfService.class);
        employeeRepository = mock(EmployeeRepository.class);
        controller = new ManualPayslipController(
                payslipService, pdfService, employeeRepository);
    }

    private UsernamePasswordAuthenticationToken employeeAuth(String username) {
        return new UsernamePasswordAuthenticationToken(
                username, "password",
                List.of(new SimpleGrantedAuthority("ROLE_EMPLOYEE")));
    }

    private UsernamePasswordAuthenticationToken adminAuth() {
        return new UsernamePasswordAuthenticationToken(
                "admin", "password",
                List.of(new SimpleGrantedAuthority("ROLE_ADMIN")));
    }

    private Employee activeEmployee(String employeeId, String username) {
        Employee employee = new Employee();
        employee.setEmployeeId(employeeId);
        employee.setUsername(username);
        employee.setActive(true);
        return employee;
    }

    private ManualPayslip payslip(Long id, String employeeId, String status) {
        ManualPayslip payslip = new ManualPayslip();
        payslip.setId(id);
        payslip.setEmployeeIdSnapshot(employeeId);
        payslip.setSalaryMonth(11);
        payslip.setSalaryYear(2026);
        payslip.setStatus(status);
        return payslip;
    }

    @Test
    void employeeListUsesAuthenticatedEmployeeIdentity() {
        Employee employee = activeEmployee("EMP001", "employee1");
        when(employeeRepository.findByEmployeeIdOrUsername("employee1", "employee1"))
                .thenReturn(Optional.of(employee));
        when(payslipService.getEmployeePayslips("EMP001")).thenReturn(List.of());

        var response = controller.getMyPayslips(employeeAuth("employee1"));

        assertEquals(200, response.getStatusCode().value());
        verify(payslipService).getEmployeePayslips("EMP001");
        verify(payslipService, never()).getEmployeePayslips("employee1");
    }

    @Test
    void employeeHistoryUsesAuthenticatedEmployeeIdentity() {
        Employee employee = activeEmployee("EMP002", "employee2");
        when(employeeRepository.findByEmployeeIdOrUsername("employee2", "employee2"))
                .thenReturn(Optional.of(employee));
        when(payslipService.getEmployeePayslipHistory("EMP002")).thenReturn(List.of());

        var response = controller.getMyPayslipHistory(employeeAuth("employee2"));

        assertEquals(200, response.getStatusCode().value());
        verify(payslipService).getEmployeePayslipHistory("EMP002");
        verify(payslipService, never()).getEmployeePayslipHistory("employee2");
    }

    @Test
    void employeeCannotViewAnotherEmployeesPayslip() {
        Employee employee = activeEmployee("EMP001", "employee1");
        when(employeeRepository.findByEmployeeIdOrUsername("employee1", "employee1"))
                .thenReturn(Optional.of(employee));
        when(payslipService.getPayslip(20L))
                .thenReturn(payslip(20L, "EMP999", "ISSUED"));

        assertThrows(AccessDeniedException.class,
                () -> controller.getMyPayslip(employeeAuth("employee1"), 20L));
    }

    @Test
    void employeeCannotViewDraftPayslip() {
        Employee employee = activeEmployee("EMP001", "employee1");
        when(employeeRepository.findByEmployeeIdOrUsername("employee1", "employee1"))
                .thenReturn(Optional.of(employee));
        when(payslipService.getPayslip(21L))
                .thenReturn(payslip(21L, "EMP001", "DRAFT"));

        assertThrows(AccessDeniedException.class,
                () -> controller.getMyPayslip(employeeAuth("employee1"), 21L));
    }

    @Test
    void employeeCannotViewVoidedPayslip() {
        Employee employee = activeEmployee("EMP001", "employee1");
        when(employeeRepository.findByEmployeeIdOrUsername("employee1", "employee1"))
                .thenReturn(Optional.of(employee));
        when(payslipService.getPayslip(22L))
                .thenReturn(payslip(22L, "EMP001", "VOID"));

        assertThrows(AccessDeniedException.class,
                () -> controller.getMyPayslip(employeeAuth("employee1"), 22L));
    }

    @Test
    void employeeCannotDownloadAnotherEmployeesPdf() {
        Employee employee = activeEmployee("EMP001", "employee1");
        when(employeeRepository.findByEmployeeIdOrUsername("employee1", "employee1"))
                .thenReturn(Optional.of(employee));
        when(payslipService.getPayslip(23L))
                .thenReturn(payslip(23L, "EMP999", "ISSUED"));

        assertThrows(AccessDeniedException.class,
                () -> controller.downloadMyPdf(employeeAuth("employee1"), 23L));

        verifyNoInteractions(pdfService);
    }

    @Test
    void employeeCannotDownloadDraftPdf() {
        Employee employee = activeEmployee("EMP001", "employee1");
        when(employeeRepository.findByEmployeeIdOrUsername("employee1", "employee1"))
                .thenReturn(Optional.of(employee));
        when(payslipService.getPayslip(24L))
                .thenReturn(payslip(24L, "EMP001", "DRAFT"));

        assertThrows(AccessDeniedException.class,
                () -> controller.downloadMyPdf(employeeAuth("employee1"), 24L));

        verifyNoInteractions(pdfService);
    }

    @Test
    void employeeCannotDownloadVoidedPdf() {
        Employee employee = activeEmployee("EMP001", "employee1");
        when(employeeRepository.findByEmployeeIdOrUsername("employee1", "employee1"))
                .thenReturn(Optional.of(employee));
        when(payslipService.getPayslip(25L))
                .thenReturn(payslip(25L, "EMP001", "VOID"));

        assertThrows(AccessDeniedException.class,
                () -> controller.downloadMyPdf(employeeAuth("employee1"), 25L));

        verifyNoInteractions(pdfService);
    }

    @Test
    void inactiveEmployeeCannotAccessPayslips() {
        Employee employee = activeEmployee("EMP001", "employee1");
        employee.setActive(false);
        when(employeeRepository.findByEmployeeIdOrUsername("employee1", "employee1"))
                .thenReturn(Optional.of(employee));

        assertThrows(AccessDeniedException.class,
                () -> controller.getMyPayslips(employeeAuth("employee1")));

        verifyNoInteractions(payslipService);
    }

    @Test
    void nonAdminCannotViewAdminPayslip() {
        assertThrows(AccessDeniedException.class,
                () -> controller.getAdminPayslip(employeeAuth("employee1"), 30L));

        verifyNoInteractions(payslipService);
    }

    @Test
    void nonAdminCannotIssuePayslip() {
        assertThrows(AccessDeniedException.class,
                () -> controller.issue(employeeAuth("employee1"), 30L));

        verifyNoInteractions(payslipService);
    }

    @Test
    void employeeCanDownloadOwnIssuedPdf() throws Exception {
        Employee employee = activeEmployee("EMP001", "employee1");
        ManualPayslip issued = payslip(31L, "EMP001", "ISSUED");
        issued.setPdfFileName("payslip-12345678-1234-1234-1234-123456789abc.pdf");
        Resource resource = mock(Resource.class);

        when(employeeRepository.findByEmployeeIdOrUsername("employee1", "employee1"))
                .thenReturn(Optional.of(employee));
        when(payslipService.getPayslip(31L)).thenReturn(issued);
        when(pdfService.load(issued.getPdfFileName())).thenReturn(resource);

        var response = controller.downloadMyPdf(employeeAuth("employee1"), 31L);

        assertEquals(200, response.getStatusCode().value());
        assertEquals(resource, response.getBody());
        verify(pdfService).load(issued.getPdfFileName());
    }
}
