package com.attendance.dto;

import jakarta.validation.constraints.NotNull;

public record PayrollHolidayActiveRequest(
        @NotNull Boolean active
) {
}
