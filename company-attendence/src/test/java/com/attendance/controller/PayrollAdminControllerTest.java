package com.attendance.controller;

import com.attendance.entity.Employee;
import com.attendance.entity.PayrollRun;
import com.attendance.entity.PayrollRecord;
import com.attendance.repository.EmployeeRepository;
import com.attendance.repository.PayrollRunRepository;
import com.attendance.repository.PayrollRecordRepository;
import com.attendance.repository.PayrollAuditLogRepository;
import com.attendance.service.ActiveSessionService;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.time.LocalDate;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class PayrollAdminControllerTest {

    private static final String ADMIN_ID = "TEST-PAYROLL-ADMIN";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private EmployeeRepository employeeRepository;

    @Autowired
    private PayrollRunRepository runRepository;

    @Autowired
    private PayrollRecordRepository recordRepository;

    @Autowired
    private PayrollAuditLogRepository auditRepository;

    @Autowired
    private ActiveSessionService activeSessionService;

    private MockHttpSession adminSession;

    @BeforeEach
    void setUp() {
        adminSession = new MockHttpSession();
        activeSessionService.activate(ADMIN_ID, adminSession.getId());
    }

    @AfterEach
    void cleanUp() {
        activeSessionService.removeIfCurrent(
                ADMIN_ID, adminSession.getId());
    }

    private MockHttpServletRequestBuilder adminGet(String path) {
        return get(path)
                .session(adminSession)
                .with(user(ADMIN_ID).roles("ADMIN"));
    }

    private MockHttpServletRequestBuilder adminPost(String path) {
        return post(path)
                .session(adminSession)
                .with(user(ADMIN_ID).roles("ADMIN"))
                .with(csrf());
    }

    private Employee createEmployee(LocalDate joiningDate) {
        String suffix = UUID.randomUUID().toString()
                .replace("-", "").substring(0, 12);

        Employee employee = new Employee();
        employee.setEmployeeId("PAYAPI-" + suffix);
        employee.setUsername("payapi-" + suffix);
        employee.setPassword("test-password");
        employee.setName("Payroll API Test Employee");
        employee.setDepartment("Testing");
        employee.setDesignation("Tester");
        employee.setRole("EMPLOYEE");
        employee.setActive(true);
        employee.setJoiningDate(joiningDate.atStartOfDay());

        return employeeRepository.saveAndFlush(employee);
    }

    private String salaryRequest(Long employeeId, String effectiveFrom) {
        return """
                {
                  "employeeId": %d,
                  "effectiveFrom": "%s",
                  "calculationMethod": "FIXED_MONTHLY",
                  "baseAmount": 25000.00,
                  "notes": "Payroll API integration test",
                  "components": [
                    {
                      "name": "HRA",
                      "componentType": "EARNING",
                      "amount": 5000.00
                    }
                  ]
                }
                """.formatted(employeeId, effectiveFrom);
    }

    private void createSalaryStructure(
            Employee employee, String effectiveFrom) throws Exception {

        mockMvc.perform(
                        adminPost("/api/admin/salaries")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(salaryRequest(
                                        employee.getId(), effectiveFrom)))
                .andExpect(status().isCreated());
    }

    @Test
    void adminCanGenerateListAndRetrievePayrollRun() throws Exception {
        int year = 2091;
        int month = 1;

        Employee employee = createEmployee(
                LocalDate.of(year, month, 1));

        createSalaryStructure(
                employee, LocalDate.of(year, month, 1).toString());

        mockMvc.perform(
                        adminPost("/api/admin/payroll/runs")
                                .param("year", String.valueOf(year))
                                .param("month", String.valueOf(month)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNumber())
                .andExpect(jsonPath("$.payrollYear").value(year))
                .andExpect(jsonPath("$.payrollMonth").value(month))
                .andExpect(jsonPath("$.status").value("CALCULATED"))
                .andExpect(jsonPath("$.employeeCount").isNumber());

        Long runId = runRepository
                .findByPayrollYearAndPayrollMonth(year, month)
                .orElseThrow(() -> new AssertionError(
                        "Payroll run was not persisted."))
                .getId();

        mockMvc.perform(adminGet("/api/admin/payroll/runs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray());

        String detail = mockMvc.perform(
                        adminGet("/api/admin/payroll/runs/" + runId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.run.id").value(runId))
                .andExpect(jsonPath("$.records").isArray())
                .andReturn()
                .getResponse()
                .getContentAsString();

        assertTrue(detail.contains(employee.getEmployeeId()));
        assertTrue(detail.contains("\"netAmount\":30000.00"));

        mockMvc.perform(
                        adminPost("/api/admin/payroll/runs")
                                .param("year", String.valueOf(year))
                                .param("month", String.valueOf(month)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void invalidPayrollMonthMustBeRejected() throws Exception {
        mockMvc.perform(
                        adminPost("/api/admin/payroll/runs")
                                .param("year", "2092")
                                .param("month", "13"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void employeeMustNotAccessAdminPayrollEndpoints() throws Exception {
        MockHttpSession employeeSession = new MockHttpSession();
        String employeeId = "TEST-PAYROLL-EMPLOYEE";

        activeSessionService.activate(
                employeeId, employeeSession.getId());

        try {
            mockMvc.perform(get("/api/admin/payroll/runs")
                            .session(employeeSession)
                            .with(user(employeeId).roles("EMPLOYEE")))
                    .andExpect(status().isForbidden());
        } finally {
            activeSessionService.removeIfCurrent(
                    employeeId, employeeSession.getId());
        }
    }

    @Test
    void unknownPayrollRunMustReturnNotFound() throws Exception {
        mockMvc.perform(adminGet("/api/admin/payroll/runs/999999999"))
                .andExpect(status().isNotFound());
    }


    private PayrollRun createGeneratedRun(int year, int month)
            throws Exception {
        Employee employee = createEmployee(
                LocalDate.of(year, month, 1));

        createSalaryStructure(
                employee, LocalDate.of(year, month, 1).toString());

        mockMvc.perform(
                        adminPost("/api/admin/payroll/runs")
                                .param("year", String.valueOf(year))
                                .param("month", String.valueOf(month)))
                .andExpect(status().isCreated());

        return runRepository
                .findByPayrollYearAndPayrollMonth(year, month)
                .orElseThrow(() -> new AssertionError(
                        "Generated payroll run was not persisted."));
    }

    @Test
    void recalculationMustWriteAuditAndRefreshPayrollRun()
            throws Exception {
        PayrollRun run = createGeneratedRun(2093, 1);

        mockMvc.perform(
                        adminPost("/api/admin/payroll/runs/"
                                + run.getId() + "/recalculate")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                        {"reason":"Recalculation integration test"}
                                        """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CALCULATED"));

        var audit = auditRepository
                .findByPayrollRun_IdOrderByCreatedAtDesc(run.getId());

        assertTrue(audit.stream().anyMatch(
                entry -> "RECALCULATED".equals(entry.getAction())));
        assertTrue(audit.stream().anyMatch(
                entry -> "Recalculation integration test"
                        .equals(entry.getReason())));
    }

    @Test
    void approvalMustWriteAuditAndLockPayrollRun()
            throws Exception {
        PayrollRun run = createGeneratedRun(2094, 1);

        mockMvc.perform(
                        adminPost("/api/admin/payroll/runs/"
                                + run.getId() + "/approve")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                        {"reason":"Approval integration test"}
                                        """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"));

        mockMvc.perform(
                        adminPost("/api/admin/payroll/runs/"
                                + run.getId() + "/recalculate")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                        {"reason":"Must not recalculate"}
                                        """))
                .andExpect(status().isBadRequest());

        PayrollRun saved = runRepository.findById(run.getId())
                .orElseThrow();

        assertEquals("APPROVED", saved.getStatus());

        var audit = auditRepository
                .findByPayrollRun_IdOrderByCreatedAtDesc(run.getId());

        assertTrue(audit.stream().anyMatch(
                entry -> "APPROVED".equals(entry.getAction())));
    }

    @Test
    void approvalMustBeBlockedWhenAnEmployeeNeedsReview()
            throws Exception {
        PayrollRun run = createGeneratedRun(2095, 1);

        PayrollRecord record = recordRepository
                .findByPayrollRun_IdOrderByEmployeeNameSnapshotAsc(run.getId())
                .stream()
                .filter(r -> !"EXCLUDED".equalsIgnoreCase(
                        r.getCalculationStatus()))
                .findFirst()
                .orElseThrow(() -> new AssertionError(
                        "Expected an included payroll record."));

        record.setReviewRequired(true);
        record.setReviewReason("Test unresolved review");
        record.setNetAmount(null);
        recordRepository.saveAndFlush(record);

        mockMvc.perform(
                        adminPost("/api/admin/payroll/runs/"
                                + run.getId() + "/approve")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                        {"reason":"Approval should be blocked"}
                                        """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message")
                        .value(org.hamcrest.Matchers.containsString(
                                "Approval blocked")));

        assertNotEquals(
                "APPROVED",
                runRepository.findById(run.getId())
                        .orElseThrow().getStatus());
    }

}
