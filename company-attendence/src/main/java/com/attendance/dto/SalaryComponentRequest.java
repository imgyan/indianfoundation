package com.attendance.dto;

import com.attendance.entity.SalaryComponentType;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record SalaryComponentRequest(

        @NotBlank
        @Size(max = 100)
        String name,

        @NotNull
        SalaryComponentType componentType,

        @NotNull
        @DecimalMin("0.01")
        @Digits(integer = 10, fraction = 2)
        BigDecimal amount

) {}
