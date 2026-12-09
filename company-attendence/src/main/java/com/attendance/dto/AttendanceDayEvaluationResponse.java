package com.attendance.dto;

import java.time.LocalDate;

public record AttendanceDayEvaluationResponse(
        String employeeId,
        String employeeName,
        LocalDate attendanceDate,
        long totalMinutes,
        int sessionCount,
        int openSessionCount,
        int invalidSessionCount,
        String attendanceStatus,
        boolean automaticCheckoutPresent,
        boolean requiresAdminReview) {
}
