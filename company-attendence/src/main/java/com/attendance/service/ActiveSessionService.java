package com.attendance.service;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ActiveSessionService {

    private final JdbcTemplate jdbcTemplate;

    public ActiveSessionService(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    /**
     * Atomically registers this as the only active session for the account.
     */
    @Transactional
    public void activate(String employeeId, String sessionId) {
        jdbcTemplate.update(
                "INSERT INTO account_active_session " +
                "(employee_id, session_id, updated_at) " +
                "VALUES (?, ?, CURRENT_TIMESTAMP) " +
                "ON DUPLICATE KEY UPDATE " +
                "session_id = ?, updated_at = CURRENT_TIMESTAMP",
                employeeId, sessionId, sessionId);
    }

    public boolean isCurrent(String employeeId, String sessionId) {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM account_active_session " +
                "WHERE employee_id = ? AND session_id = ?",
                Integer.class, employeeId, sessionId);

        return count != null && count > 0;
    }

    /**
     * An old session cannot remove a newer session.
     */
    @Transactional
    public void removeIfCurrent(String employeeId, String sessionId) {
        jdbcTemplate.update(
                "DELETE FROM account_active_session " +
                "WHERE employee_id = ? AND session_id = ?",
                employeeId, sessionId);
    }
}
