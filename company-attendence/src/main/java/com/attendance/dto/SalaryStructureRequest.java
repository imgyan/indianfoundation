package com.attendance.dto;

import com.attendance.entity.SalaryCalculationMethod;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record SalaryStructureRequest(

        @NotNull
        @Positive
        Long employeeId,

        @NotNull
        LocalDate effectiveFrom,

        @NotNull
        SalaryCalculationMethod calculationMethod,

        @NotNull
        @DecimalMin("0.01")
        @Digits(integer = 10, fraction = 2)
        BigDecimal baseAmount,

        @Size(max = 1000)
        String notes,

        List<@Valid SalaryComponentRequest> components

) {}
