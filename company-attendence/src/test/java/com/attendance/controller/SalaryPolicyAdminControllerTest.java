package com.attendance.controller;

import com.attendance.service.ActiveSessionService;
import com.attendance.repository.PayrollHolidayRepository;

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

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class SalaryPolicyAdminControllerTest {

    private static final String ADMIN_ID = "TEST-POLICY-ADMIN";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ActiveSessionService activeSessionService;

    @Autowired
    private PayrollHolidayRepository holidayRepository;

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

    private MockHttpServletRequestBuilder adminPut(String path) {
        return put(path)
                .session(adminSession)
                .with(user(ADMIN_ID).roles("ADMIN"))
                .with(csrf());
    }

    private MockHttpServletRequestBuilder adminPatch(String path) {
        return patch(path)
                .session(adminSession)
                .with(user(ADMIN_ID).roles("ADMIN"))
                .with(csrf());
    }

    @Test
    void adminCanReadAllSalaryPolicies() throws Exception {
        mockMvc.perform(adminGet("/api/admin/salary-policies/calendar"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.weeklyOffDays").isArray());

        mockMvc.perform(adminGet("/api/admin/salary-policies/holidays"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray());

        mockMvc.perform(adminGet("/api/admin/salary-policies/leave"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(4));

        mockMvc.perform(adminGet("/api/admin/salary-policies/attendance"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fullDayMinimumMinutes").value(480))
                .andExpect(jsonPath("$.halfDayMinimumMinutes").value(240))
                .andExpect(jsonPath("$.automaticCheckoutRequiresReview")
                        .value(true));
    }

    @Test
    void employeeCannotAccessSalaryPolicyEndpoints() throws Exception {
        String employeeId = "TEST-POLICY-EMPLOYEE";
        MockHttpSession employeeSession = new MockHttpSession();

        activeSessionService.activate(employeeId, employeeSession.getId());

        try {
            mockMvc.perform(get("/api/admin/salary-policies/leave")
                            .session(employeeSession)
                            .with(user(employeeId).roles("EMPLOYEE")))
                    .andExpect(status().isForbidden());
        } finally {
            activeSessionService.removeIfCurrent(
                    employeeId, employeeSession.getId());
        }
    }

    @Test
    void adminCanUpdateWeeklyOffDays() throws Exception {
        mockMvc.perform(
                        adminPut("/api/admin/salary-policies/calendar")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                        {
                                          "weeklyOffDays": ["SUNDAY", "MONDAY"]
                                        }
                                        """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.weeklyOffDays.length()").value(2));
    }

    @Test
    void adminCanCreateAndDeactivateHolidayAndDuplicateDateIsRejected()
            throws Exception {

        String date = LocalDate.now().plusDays(1000)
                .plusDays(Math.abs(UUID.randomUUID().hashCode() % 500))
                .toString();

        String request = """
                {
                  "holidayDate": "%s",
                  "name": "Policy API Test Holiday",
                  "notes": "Automated integration test"
                }
                """.formatted(date);

        mockMvc.perform(
                        adminPost("/api/admin/salary-policies/holidays")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(request))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name")
                        .value("Policy API Test Holiday"))
                .andExpect(jsonPath("$.active").value(true));

        long holidayId = holidayRepository
                .findByHolidayDate(LocalDate.parse(date))
                .orElseThrow()
                .getId();

        mockMvc.perform(
                        adminPost("/api/admin/salary-policies/holidays")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(request))
                .andExpect(status().isBadRequest());

        mockMvc.perform(
                        adminPatch("/api/admin/salary-policies/holidays/"
                                + holidayId + "/active")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                        {"active": false}
                                        """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false));
    }

    @Test
    void adminCanChangeLeavePaymentPolicy() throws Exception {
        mockMvc.perform(
                        adminPut("/api/admin/salary-policies/leave/CASUAL")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                        {"paid": false}
                                        """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.leaveType").value("CASUAL"))
                .andExpect(jsonPath("$.paid").value(false));
    }

    @Test
    void attendancePolicyRejectsHalfDayThresholdNotBelowFullDay()
            throws Exception {

        mockMvc.perform(
                        adminPut("/api/admin/salary-policies/attendance")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                        {
                                          "fullDayMinimumMinutes": 480,
                                          "halfDayMinimumMinutes": 480,
                                          "automaticCheckoutRequiresReview": true
                                        }
                                        """))
                .andExpect(status().isBadRequest());
    }

    @Test
    void attendancePolicyAcceptsValidThresholds() throws Exception {
        mockMvc.perform(
                        adminPut("/api/admin/salary-policies/attendance")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                        {
                                          "fullDayMinimumMinutes": 480,
                                          "halfDayMinimumMinutes": 240,
                                          "automaticCheckoutRequiresReview": true
                                        }
                                        """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fullDayMinimumMinutes").value(480))
                .andExpect(jsonPath("$.halfDayMinimumMinutes").value(240))
                .andExpect(jsonPath("$.automaticCheckoutRequiresReview")
                        .value(true));
    }

    @Test
    void invalidHolidayRequestReturnsValidationError() throws Exception {
        mockMvc.perform(
                        adminPost("/api/admin/salary-policies/holidays")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                        {
                                          "holidayDate": null,
                                          "name": "",
                                          "notes": ""
                                        }
                                        """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors").isNotEmpty());
    }
}
