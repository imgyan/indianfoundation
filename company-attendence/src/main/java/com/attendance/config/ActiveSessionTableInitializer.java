package com.attendance.config;

import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;

@Configuration
public class ActiveSessionTableInitializer {

    @Bean
    public ApplicationRunner initializeActiveSessionTable(JdbcTemplate jdbcTemplate) {
        return args -> {
            jdbcTemplate.execute(
                "CREATE TABLE IF NOT EXISTS account_active_session (" +
                "employee_id VARCHAR(255) NOT NULL PRIMARY KEY, " +
                "session_id VARCHAR(128) NOT NULL, " +
                "updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP" +
                ")"
            );

            System.out.println("Active account session table initialized.");
        };
    }
}
