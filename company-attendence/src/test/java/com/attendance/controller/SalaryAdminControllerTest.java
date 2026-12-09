package com.attendance.controller;

import com.attendance.entity.Employee;
import com.attendance.repository.EmployeeRepository;
import com.attendance.repository.EmployeeSalaryStructureRepository;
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

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class SalaryAdminControllerTest {

    private static final String ADMIN_ID = "TEST-SALARY-ADMIN";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private EmployeeRepository employeeRepository;

    @Autowired
    private EmployeeSalaryStructureRepository structureRepository;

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
        activeSessionService.removeIfCurrent(ADMIN_ID, adminSession.getId());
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

    private Employee createEmployee() {
        String suffix = UUID.randomUUID().toString()
                .replace("-", "").substring(0, 12);

        Employee employee = new Employee();
        employee.setEmployeeId("SALAPI-" + suffix);
        employee.setUsername("salapi-" + suffix);
        employee.setPassword("test-password");
        employee.setName("Salary API Test Employee");
        employee.setDepartment("Testing");
        employee.setDesignation("Tester");
        employee.setRole("EMPLOYEE");
        employee.setActive(true);

        return employeeRepository.saveAndFlush(employee);
    }

    private String salaryRequest(Long employeeId, String effectiveFrom) {
        return """
                {
                  "employeeId": %d,
                  "effectiveFrom": "%s",
                  "calculationMethod": "FIXED_MONTHLY",
                  "baseAmount": 25000.00,
                  "notes": "Salary API integration test",
                  "components": [
                    {
                      "name": "Special Allowance",
                      "componentType": "EARNING",
                      "amount": 20000.00
                    },
                    {
                      "name": "HRA",
                      "componentType": "EARNING",
                      "amount": 5000.00
                    }
                  ]
                }
                """.formatted(employeeId, effectiveFrom);
    }

    @Test
    void adminCanListSalaryStructures() throws Exception {
        mockMvc.perform(adminGet("/api/admin/salaries"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(
                        MediaType.APPLICATION_JSON));
    }

    @Test
    void employeeMustNotAccessAdminSalaryEndpoints() throws Exception {
        MockHttpSession employeeSession = new MockHttpSession();
        String employeeId = "TEST-SALARY-EMPLOYEE";

        activeSessionService.activate(employeeId, employeeSession.getId());

        try {
            mockMvc.perform(get("/api/admin/salaries")
                            .session(employeeSession)
                            .with(user(employeeId).roles("EMPLOYEE")))
                    .andExpect(status().isForbidden());
        } finally {
            activeSessionService.removeIfCurrent(
                    employeeId, employeeSession.getId());
        }
    }

    @Test
    void adminCanCreateRetrieveAndReviseSalaryStructure() throws Exception {
        Employee employee = createEmployee();

        String createResponse = mockMvc.perform(
                        adminPost("/api/admin/salaries")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(salaryRequest(
                                        employee.getId(), "2026-01-01")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.employeeId")
                        .value(employee.getEmployeeId()))
                .andExpect(jsonPath("$.employeeName")
                        .value("Salary API Test Employee"))
                .andExpect(jsonPath("$.revisions.length()").value(1))
                .andExpect(jsonPath("$.revisions[0].baseAmount")
                        .value(25000.00))
                .andExpect(jsonPath("$.revisions[0].components.length()")
                        .value(2))
                .andReturn()
                .getResponse()
                .getContentAsString();

        long structureId = structureRepository
                .findByEmployee_Id(employee.getId())
                .orElseThrow(() -> new AssertionError(
                        "Created salary structure was not persisted."))
                .getId();

        mockMvc.perform(adminGet("/api/admin/salaries/" + structureId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(structureId))
                .andExpect(jsonPath("$.employeeId")
                        .value(employee.getEmployeeId()));

        mockMvc.perform(
                        adminPost("/api/admin/salaries/" + structureId + "/revisions")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(salaryRequest(
                                        employee.getId(), "2026-04-01")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.revisions.length()").value(2))
                .andExpect(jsonPath("$.revisions[0].revisionNumber").value(2))
                .andExpect(jsonPath("$.revisions[0].effectiveFrom")
                        .value("2026-04-01"))
                .andExpect(jsonPath("$.revisions[1].effectiveTo")
                        .value("2026-03-31"));
    }

    @Test
    void employeeCanViewOnlyTheirOwnSalaryStructure() throws Exception {
        Employee employee = createEmployee();

        mockMvc.perform(
                        adminPost("/api/admin/salaries")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(salaryRequest(
                                        employee.getId(), "2026-01-01")))
                .andExpect(status().isCreated());

        MockHttpSession employeeSession = new MockHttpSession();
        activeSessionService.activate(
                employee.getEmployeeId(), employeeSession.getId());

        try {
            mockMvc.perform(get("/api/employee/salaries/me")
                            .session(employeeSession)
                            .with(user(employee.getEmployeeId())
                                    .roles("EMPLOYEE")))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.employeeId")
                            .value(employee.getEmployeeId()))
                    .andExpect(jsonPath("$.employeeName")
                            .value("Salary API Test Employee"))
                    .andExpect(jsonPath("$.revisions.length()").value(1))
                    .andExpect(jsonPath("$.revisions[0].baseAmount")
                            .value(25000.00))
                    .andExpect(jsonPath("$.revisions[0].components.length()")
                            .value(2));
        } finally {
            activeSessionService.removeIfCurrent(
                    employee.getEmployeeId(), employeeSession.getId());
        }
    }

    @Test
    void employeeCannotSeeAnotherEmployeesSalary() throws Exception {
        Employee salaryOwner = createEmployee();
        Employee loggedInEmployee = createEmployee();

        mockMvc.perform(
                        adminPost("/api/admin/salaries")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(salaryRequest(
                                        salaryOwner.getId(), "2026-01-01")))
                .andExpect(status().isCreated());

        MockHttpSession employeeSession = new MockHttpSession();
        activeSessionService.activate(
                loggedInEmployee.getEmployeeId(), employeeSession.getId());

        try {
            mockMvc.perform(get("/api/employee/salaries/me")
                            .session(employeeSession)
                            .with(user(loggedInEmployee.getEmployeeId())
                                    .roles("EMPLOYEE")))
                    .andExpect(status().isNotFound());
        } finally {
            activeSessionService.removeIfCurrent(
                    loggedInEmployee.getEmployeeId(), employeeSession.getId());
        }
    }

    @Test
    void employeeWithoutSalaryStructureReceivesNotFound() throws Exception {
        Employee employee = createEmployee();

        MockHttpSession employeeSession = new MockHttpSession();
        activeSessionService.activate(
                employee.getEmployeeId(), employeeSession.getId());

        try {
            mockMvc.perform(get("/api/employee/salaries/me")
                            .session(employeeSession)
                            .with(user(employee.getEmployeeId())
                                    .roles("EMPLOYEE")))
                    .andExpect(status().isNotFound());
        } finally {
            activeSessionService.removeIfCurrent(
                    employee.getEmployeeId(), employeeSession.getId());
        }
    }

    @Test
    void apiRejectsBaseAmountWithExcessDecimalPlaces() throws Exception {
        Employee employee = createEmployee();

        String invalidRequest = salaryRequest(
                employee.getId(), "2026-01-01")
                .replace("\"baseAmount\": 25000.00",
                        "\"baseAmount\": 25000.001");

        mockMvc.perform(
                        adminPost("/api/admin/salaries")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(invalidRequest))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors").isNotEmpty());
    }

    @Test
    void apiRejectsComponentAmountExceedingDatabasePrecision()
            throws Exception {
        Employee employee = createEmployee();

        String invalidRequest = salaryRequest(
                employee.getId(), "2026-01-01")
                .replace("\"amount\": 20000.00",
                        "\"amount\": 10000000000.00");

        mockMvc.perform(
                        adminPost("/api/admin/salaries")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(invalidRequest))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors").isNotEmpty());
    }

    @Test
    void invalidSalaryRequestMustReturnStructuredValidationErrors()
            throws Exception {

        mockMvc.perform(
                        adminPost("/api/admin/salaries")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(salaryRequest(0L, "2026-01-01")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message")
                        .value("Please correct the invalid request fields."))
                .andExpect(jsonPath("$.errors.employeeId").isNotEmpty());
    }

    @Test
    void unknownEmployeeRequestMustReturnBadRequestWithoutCreatingStructure()
            throws Exception {

        long unknownEmployeeId = 999999999L;

        mockMvc.perform(
                        adminPost("/api/admin/salaries")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(salaryRequest(
                                        unknownEmployeeId, "2026-01-01")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").isNotEmpty());

        assertFalse(
                structureRepository.existsByEmployee_Id(unknownEmployeeId));
    }
}
