package com.attendance.service;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
class ActiveSessionServiceTest {

    private static final String EMPLOYEE_ID = "TEST-SINGLE-SESSION";

    @Autowired
    private ActiveSessionService activeSessionService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @AfterEach
    void cleanUp() {
        jdbcTemplate.update(
                "DELETE FROM account_active_session WHERE employee_id = ?",
                EMPLOYEE_ID);
    }

    @Test
    void secondLoginShouldReplaceFirstSession() {
        activeSessionService.activate(EMPLOYEE_ID, "SESSION-A");

        assertTrue(activeSessionService.isCurrent(EMPLOYEE_ID, "SESSION-A"));

        activeSessionService.activate(EMPLOYEE_ID, "SESSION-B");

        assertFalse(activeSessionService.isCurrent(EMPLOYEE_ID, "SESSION-A"));
        assertTrue(activeSessionService.isCurrent(EMPLOYEE_ID, "SESSION-B"));
    }

    @Test
    void oldSessionMustNotRemoveNewSession() {
        activeSessionService.activate(EMPLOYEE_ID, "SESSION-A");
        activeSessionService.activate(EMPLOYEE_ID, "SESSION-B");

        activeSessionService.removeIfCurrent(EMPLOYEE_ID, "SESSION-A");

        assertTrue(activeSessionService.isCurrent(EMPLOYEE_ID, "SESSION-B"));
    }

    @Test
    void currentSessionCanRemoveItself() {
        activeSessionService.activate(EMPLOYEE_ID, "SESSION-A");

        activeSessionService.removeIfCurrent(EMPLOYEE_ID, "SESSION-A");

        assertFalse(activeSessionService.isCurrent(EMPLOYEE_ID, "SESSION-A"));
    }
}
