package com.attendance.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import com.attendance.entity.PayrollCalendarSettings;

public interface PayrollCalendarSettingsRepository
        extends JpaRepository<PayrollCalendarSettings, Long> {
}
