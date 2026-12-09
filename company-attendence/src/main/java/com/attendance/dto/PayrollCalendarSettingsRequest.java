package com.attendance.dto;

import jakarta.validation.constraints.NotNull;
import java.time.DayOfWeek;
import java.util.Set;

public record PayrollCalendarSettingsRequest(
        @NotNull Set<DayOfWeek> weeklyOffDays
) {
}
