package com.attendance.dto;

import java.time.LocalDateTime;

public record AttendanceSalaryPolicyResponse(
        int fullDayMinimumMinutes,
        int halfDayMinimumMinutes,
        boolean automaticCheckoutRequiresReview,
        LocalDateTime updatedAt
) {
}
