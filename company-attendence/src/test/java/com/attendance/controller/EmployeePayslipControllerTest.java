package com.attendance.controller;

import com.attendance.entity.Employee;
import com.attendance.entity.PayrollRecord;
import com.attendance.entity.PayrollRun;
import com.attendance.repository.EmployeeRepository;
import com.attendance.repository.PayrollRecordRepository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

import java.lang.reflect.Field;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class EmployeePayslipControllerTest {

    private EmployeeRepository employeeRepository;
    private PayrollRecordRepository payrollRecordRepository;
    private EmployeePayslipController controller;

    private Employee employee;
    private Authentication employeeAuth;

    @BeforeEach
    void setUp() {
        employeeRepository = mock(EmployeeRepository.class);
        payrollRecordRepository = mock(PayrollRecordRepository.class);

        controller = new EmployeePayslipController(
                employeeRepository, payrollRecordRepository);

        employee = new Employee();
        employee.setId(10L);
        employee.setEmployeeId("EMP-TEST-10");
        employee.setUsername("employee10");
        employee.setName("Test Employee");
        employee.setRole("EMPLOYEE");
        employee.setActive(true);

        employeeAuth = new UsernamePasswordAuthenticationToken(
                "EMP-TEST-10",
                "password",
                List.of(new SimpleGrantedAuthority("ROLE_EMPLOYEE")));

        when(employeeRepository.findByEmployeeIdOrUsername(
                "EMP-TEST-10", "EMP-TEST-10"))
                .thenReturn(Optional.of(employee));
    }

    private PayrollRecord record(
            Long id, String runStatus, boolean reviewRequired,
            BigDecimal netAmount, String calculationStatus) throws Exception {

        PayrollRun run = new PayrollRun();
        run.setPayrollYear(2026);
        run.setPayrollMonth(11);
        run.setStatus(runStatus);

        PayrollRecord record = new PayrollRecord();
        setId(record, id);
        record.setPayrollRun(run);
        record.setEmployee(employee);
        record.setEmployeeIdSnapshot("EMP-TEST-10");
        record.setEmployeeNameSnapshot("Test Employee");
        record.setEmployeeDepartmentSnapshot("Testing");
        record.setBasicAmount(new BigDecimal("25000.00"));
        record.setEarningAmount(new BigDecimal("5000.00"));
        record.setGrossAmount(new BigDecimal("30000.00"));
        record.setDeductionAmount(new BigDecimal("1000.00"));
        record.setUnpaidLeaveDeduction(new BigDecimal("500.00"));
        record.setNetAmount(netAmount);
        record.setReviewRequired(reviewRequired);
        record.setCalculationStatus(calculationStatus);

        return record;
    }

    private void setId(Object entity, Long id) throws Exception {
        Field field = entity.getClass().getDeclaredField("id");
        field.setAccessible(true);
        field.set(entity, id);
    }

    @Test
    void listReturnsOnlyApprovedFinalPayslips() throws Exception {
        PayrollRecord approved = record(
                1L, "APPROVED", false,
                new BigDecimal("28500.00"), "CALCULATED");

        PayrollRecord draft = record(
                2L, "DRAFT", false,
                new BigDecimal("28500.00"), "CALCULATED");

        PayrollRecord underReview = record(
                3L, "APPROVED", true, null, "CALCULATED");

        PayrollRecord excluded = record(
                4L, "APPROVED", false,
                new BigDecimal("0.00"), "EXCLUDED");

        when(payrollRecordRepository.findByEmployee_Id(10L))
                .thenReturn(List.of(approved, draft, underReview, excluded));

        var response = controller.listMyPayslips(employeeAuth);

        assertEquals(200, response.getStatusCode().value());

        @SuppressWarnings("unchecked")
        List<EmployeePayslipController.PayslipSummary> result =
                (List<EmployeePayslipController.PayslipSummary>)
                        response.getBody();

        assertNotNull(result);
        assertEquals(1, result.size());
        assertEquals(1L, result.get(0).id());
        assertEquals("November 2026", result.get(0).period());
        assertEquals(new BigDecimal("28500.00"),
                result.get(0).netAmount());
    }

    @Test
    void employeeCanDownloadOwnApprovedPayslipPdf() throws Exception {
        PayrollRecord approved = record(
                21L, "APPROVED", false,
                new BigDecimal("28500.00"), "CALCULATED");

        when(payrollRecordRepository.findByEmployee_Id(10L))
                .thenReturn(List.of(approved));

        var response = controller.downloadMyPayslip(21L, employeeAuth);

        assertEquals(200, response.getStatusCode().value());
        assertEquals(MediaType.APPLICATION_PDF,
                response.getHeaders().getContentType());
        assertTrue(response.getHeaders()
                .getContentDisposition().isAttachment());

        byte[] pdf = response.getBody();
        assertNotNull(pdf);
        assertTrue(pdf.length > 100);
        assertEquals('%', (char) pdf[0]);
        assertEquals('P', (char) pdf[1]);
        assertEquals('D', (char) pdf[2]);
        assertEquals('F', (char) pdf[3]);
    }

    @Test
    void employeeCannotDownloadAnotherEmployeesPayslip() {
        when(payrollRecordRepository.findByEmployee_Id(10L))
                .thenReturn(List.of());

        var response = controller.downloadMyPayslip(99L, employeeAuth);

        assertEquals(404, response.getStatusCode().value());
    }

    @Test
    void employeeCannotDownloadDraftOrReviewRequiredPayslip()
            throws Exception {

        PayrollRecord draft = record(
                31L, "DRAFT", false,
                new BigDecimal("28500.00"), "CALCULATED");

        PayrollRecord review = record(
                32L, "APPROVED", true, null, "CALCULATED");

        when(payrollRecordRepository.findByEmployee_Id(10L))
                .thenReturn(List.of(draft, review));

        assertEquals(404, controller.downloadMyPayslip(
                31L, employeeAuth).getStatusCode().value());

        assertEquals(404, controller.downloadMyPayslip(
                32L, employeeAuth).getStatusCode().value());
    }

    @Test
    void adminCannotUseEmployeePayslipEndpoint() {
        Authentication adminAuth = new UsernamePasswordAuthenticationToken(
                "ADMIN-1",
                "password",
                List.of(new SimpleGrantedAuthority("ROLE_ADMIN")));

        var response = controller.listMyPayslips(adminAuth);

        assertEquals(403, response.getStatusCode().value());
        verifyNoInteractions(employeeRepository);
        verifyNoInteractions(payrollRecordRepository);
    }
}
