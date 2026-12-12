package com.attendance.service;

import static org.junit.jupiter.api.Assertions.*;

import com.attendance.dto.ManualPayslipRequest;
import com.attendance.entity.Employee;
import com.attendance.entity.ManualPayslip;
import com.attendance.repository.EmployeeRepository;
import com.attendance.repository.ManualPayslipRepository;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class ManualPayslipServiceTest {

    @Autowired
    private ManualPayslipService payslipService;

    @Autowired
    private EmployeeRepository employeeRepository;

    @Autowired
    private ManualPayslipRepository payslipRepository;

    @Autowired
    private ManualPayslipPdfService pdfService;

    private Employee createEmployee() {
        String suffix = UUID.randomUUID().toString().replace("-", "");

        Employee employee = new Employee();
        employee.setEmployeeId("PAY-" + suffix);
        employee.setUsername("pay-" + suffix);
        employee.setPassword("test-password");
        employee.setName("Payslip Test Employee");
        employee.setDepartment("Testing");
        employee.setDesignation("Tester");
        employee.setRole("EMPLOYEE");
        employee.setActive(true);

        return employeeRepository.saveAndFlush(employee);
    }

    private Authentication adminAuthentication() {
        return UsernamePasswordAuthenticationToken.authenticated(
                "payslip-admin",
                "test-password",
                List.of(new SimpleGrantedAuthority("ROLE_ADMIN")));
    }

    private Authentication employeeAuthentication() {
        return UsernamePasswordAuthenticationToken.authenticated(
                "payslip-employee",
                "test-password",
                List.of(new SimpleGrantedAuthority("ROLE_EMPLOYEE")));
    }

    private ManualPayslipRequest request(int month, int year) {
        return new ManualPayslipRequest(
                month, year, null,
                new BigDecimal("30000.00"),
                new BigDecimal("10000.00"),
                new BigDecimal("2000.00"),
                new BigDecimal("1500.00"),
                new BigDecimal("5000.00"),
                new BigDecimal("1000.00"),
                new BigDecimal("1800.00"),
                new BigDecimal("500.00"),
                new BigDecimal("200.00"),
                new BigDecimal("1000.00"),
                new BigDecimal("100.00"),
                "Manual salary confirmation");
    }

    @Test
    void createsDraftAndCalculatesAllTotalsManually() {
        Employee employee = createEmployee();

        ManualPayslip saved = payslipService.createDraft(
                adminAuthentication(),
                employee.getEmployeeId(),
                request(12, 2026));

        assertEquals("DRAFT", saved.getStatus());
        assertEquals(employee.getEmployeeId(), saved.getEmployeeIdSnapshot());
        assertEquals(employee.getName(), saved.getEmployeeNameSnapshot());
        assertEquals(employee.getDepartment(), saved.getEmployeeDepartmentSnapshot());

        assertEquals(new BigDecimal("49500.00"), saved.getGrossSalary());
        assertEquals(new BigDecimal("3600.00"), saved.getTotalDeductions());
        assertEquals(new BigDecimal("45900.00"), saved.getNetSalary());

        assertNull(saved.getPdfFileName());
        assertNull(saved.getIssuedAt());
    }

    @Test
    void rejectsDuplicateNonVoidPayslipForSameEmployeeAndMonth() {
        Employee employee = createEmployee();

        payslipService.createDraft(
                adminAuthentication(),
                employee.getEmployeeId(),
                request(12, 2026));

        assertThrows(IllegalArgumentException.class, () ->
                payslipService.createDraft(
                        adminAuthentication(),
                        employee.getEmployeeId(),
                        request(12, 2026)));
    }

    @Test
    void rejectsNonAdminDraftCreation() {
        Employee employee = createEmployee();

        assertThrows(AccessDeniedException.class, () ->
                payslipService.createDraft(
                        employeeAuthentication(),
                        employee.getEmployeeId(),
                        request(12, 2026)));
    }

    @Test
    void issuesPayslipAndGeneratesPrivatePdf() throws Exception {
        Employee employee = createEmployee();

        ManualPayslip draft = payslipService.createDraft(
                adminAuthentication(),
                employee.getEmployeeId(),
                request(12, 2026));

        ManualPayslip issued = payslipService.issue(
                adminAuthentication(), draft.getId());

        assertEquals("ISSUED", issued.getStatus());
        assertNotNull(issued.getIssueDate());
        assertNotNull(issued.getIssuedAt());
        assertEquals("payslip-admin", issued.getIssuedBy());
        assertNotNull(issued.getPdfFileName());

        var resource = pdfService.load(issued.getPdfFileName());
        assertTrue(resource.exists());
        assertTrue(resource.contentLength() > 0);
    }

    @Test
    void doesNotAllowEditingIssuedPayslip() {
        Employee employee = createEmployee();

        ManualPayslip draft = payslipService.createDraft(
                adminAuthentication(),
                employee.getEmployeeId(),
                request(12, 2026));

        ManualPayslip issued = payslipService.issue(
                adminAuthentication(), draft.getId());

        assertThrows(IllegalArgumentException.class, () ->
                payslipService.updateDraft(
                        adminAuthentication(),
                        issued.getId(),
                        request(12, 2026)));
    }

    @Test
    void correctionVoidsOriginalOnlyWhenReplacementIsIssued() {
        Employee employee = createEmployee();

        ManualPayslip originalDraft = payslipService.createDraft(
                adminAuthentication(),
                employee.getEmployeeId(),
                request(12, 2026));

        ManualPayslip original = payslipService.issue(
                adminAuthentication(), originalDraft.getId());

        ManualPayslip correction = payslipService.createCorrectionDraft(
                adminAuthentication(),
                original.getId(),
                request(12, 2026));

        assertEquals("DRAFT", correction.getStatus());
        assertEquals(original.getId(), correction.getCorrectsPayslipIdSnapshot());

        ManualPayslip stillIssued = payslipRepository.findById(original.getId())
                .orElseThrow();
        assertEquals("ISSUED", stillIssued.getStatus());

        ManualPayslip corrected = payslipService.issue(
                adminAuthentication(), correction.getId());

        ManualPayslip voidedOriginal = payslipRepository.findById(original.getId())
                .orElseThrow();

        assertEquals("ISSUED", corrected.getStatus());
        assertEquals("VOID", voidedOriginal.getStatus());
        assertEquals(corrected.getId(),
                voidedOriginal.getCorrectedByPayslipIdSnapshot());
        assertNotNull(voidedOriginal.getVoidReason());
        assertNotNull(corrected.getPdfFileName());
    }

    @Test
    void correctionDraftCannotChangeOriginalSalaryPeriod() {
        Employee employee = createEmployee();

        ManualPayslip draft = payslipService.createDraft(
                adminAuthentication(),
                employee.getEmployeeId(),
                request(12, 2026));

        ManualPayslip original = payslipService.issue(
                adminAuthentication(), draft.getId());

        ManualPayslip correction = payslipService.createCorrectionDraft(
                adminAuthentication(),
                original.getId(),
                request(12, 2026));

        ManualPayslipRequest wrongPeriod = request(11, 2026);

        assertThrows(IllegalArgumentException.class, () ->
                payslipService.updateDraft(
                        adminAuthentication(),
                        correction.getId(),
                        wrongPeriod));
    }

    @Test
    void historicalPayslipSurvivesPermanentEmployeeDeletion() {
        Employee employee = createEmployee();
        String employeeId = employee.getEmployeeId();
        String employeeName = employee.getName();

        ManualPayslip draft = payslipService.createDraft(
                adminAuthentication(),
                employeeId,
                request(12, 2026));

        Long payslipId = draft.getId();

        employeeRepository.delete(employee);
        employeeRepository.flush();

        ManualPayslip historical = payslipRepository.findById(payslipId)
                .orElseThrow();

        assertEquals(employeeId, historical.getEmployeeIdSnapshot());
        assertEquals(employeeName, historical.getEmployeeNameSnapshot());
    }

    @Test
    void adminCanVoidIssuedPayslipWithReason() {
        Employee employee = createEmployee();
        ManualPayslip draft = payslipService.createDraft(
                adminAuthentication(), employee.getEmployeeId(), request(12, 2026));
        ManualPayslip issued = payslipService.issue(
                adminAuthentication(), draft.getId());

        ManualPayslip voided = payslipService.voidPayslip(
                adminAuthentication(), issued.getId(), "Incorrect salary details");

        assertEquals("VOID", voided.getStatus());
        assertEquals("Incorrect salary details", voided.getVoidReason());
        assertNotNull(voided.getVoidedAt());
        assertEquals("payslip-admin", voided.getVoidedBy());
    }

    @Test
    void voidPayslipRejectsBlankAndOverlongReasons() {
        Employee employee = createEmployee();
        ManualPayslip draft = payslipService.createDraft(
                adminAuthentication(), employee.getEmployeeId(), request(12, 2026));
        ManualPayslip issued = payslipService.issue(
                adminAuthentication(), draft.getId());

        assertThrows(IllegalArgumentException.class, () ->
                payslipService.voidPayslip(
                        adminAuthentication(), issued.getId(), "   "));

        assertThrows(IllegalArgumentException.class, () ->
                payslipService.voidPayslip(
                        adminAuthentication(), issued.getId(), "R".repeat(1001)));

        assertEquals("ISSUED",
                payslipRepository.findById(issued.getId()).orElseThrow().getStatus());
    }

    @Test
    void nonAdminCannotVoidPayslip() {
        assertThrows(AccessDeniedException.class, () ->
                payslipService.voidPayslip(
                        employeeAuthentication(), 999L, "Test reason"));
    }

    @Test
    void alreadyVoidedOrCorrectedPayslipCannotBeVoidedAgain() {
        Employee employee = createEmployee();
        ManualPayslip draft = payslipService.createDraft(
                adminAuthentication(), employee.getEmployeeId(), request(12, 2026));
        ManualPayslip issued = payslipService.issue(
                adminAuthentication(), draft.getId());

        payslipService.voidPayslip(
                adminAuthentication(), issued.getId(), "Original issue");

        assertThrows(IllegalArgumentException.class, () ->
                payslipService.voidPayslip(
                        adminAuthentication(), issued.getId(), "Try again"));

        ManualPayslip secondDraft = payslipService.createDraft(
                adminAuthentication(), employee.getEmployeeId(), request(11, 2026));
        ManualPayslip secondIssued = payslipService.issue(
                adminAuthentication(), secondDraft.getId());
        ManualPayslip correction = payslipService.createCorrectionDraft(
                adminAuthentication(), secondIssued.getId(), request(11, 2026));
        payslipService.issue(adminAuthentication(), correction.getId());

        assertThrows(IllegalArgumentException.class, () ->
                payslipService.voidPayslip(
                        adminAuthentication(), secondIssued.getId(), "Separate void"));
    }

}
