package com.attendance.dto;

import java.time.LocalDateTime;

public record PayrollRunResponse(
        Long id,
        Integer payrollYear,
        Integer payrollMonth,
        String status,
        Integer employeeCount,
        Integer reviewRequiredCount,
        LocalDateTime generatedAt
) {}
