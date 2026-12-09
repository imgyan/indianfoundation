package com.attendance.dto;

import java.time.DayOfWeek;
import java.time.LocalDateTime;
import java.util.Set;

public record PayrollCalendarSettingsResponse(
        Set<DayOfWeek> weeklyOffDays,
        LocalDateTime updatedAt
) {
}
