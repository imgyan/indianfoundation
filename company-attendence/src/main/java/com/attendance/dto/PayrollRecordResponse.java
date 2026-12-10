package com.attendance.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

public record PayrollRecordResponse(
        Long id,
        String employeeId,
        String employeeName,
        String department,
        LocalDate joiningDate,
        LocalDate lastWorkingDate,
        String calculationStatus,
        BigDecimal basicAmount,
        BigDecimal earningAmount,
        BigDecimal deductionAmount,
        BigDecimal grossAmount,
        BigDecimal unpaidLeaveDeduction,
        BigDecimal netAmount,
        BigDecimal scheduledWorkingDays,
        BigDecimal payableDays,
        boolean reviewRequired,
        String reviewReason,
        String exclusionReason,
        LocalDateTime calculatedAt
) {}
