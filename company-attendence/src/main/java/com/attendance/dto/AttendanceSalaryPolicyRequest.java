package com.attendance.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public record AttendanceSalaryPolicyRequest(
        @Min(1) @Max(1440) int fullDayMinimumMinutes,
        @Min(1) @Max(1440) int halfDayMinimumMinutes,
        @NotNull Boolean automaticCheckoutRequiresReview
) {
}
