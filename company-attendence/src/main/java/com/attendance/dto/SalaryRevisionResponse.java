package com.attendance.dto;

import com.attendance.entity.SalaryCalculationMethod;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record SalaryRevisionResponse(
        Long id,
        Integer revisionNumber,
        LocalDate effectiveFrom,
        LocalDate effectiveTo,
        SalaryCalculationMethod calculationMethod,
        BigDecimal baseAmount,
        String currency,
        String notes,
        List<SalaryComponentResponse> components
) {}
