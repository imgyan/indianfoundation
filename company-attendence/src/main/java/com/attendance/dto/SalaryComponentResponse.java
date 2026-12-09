package com.attendance.dto;

import com.attendance.entity.SalaryComponentType;

import java.math.BigDecimal;

public record SalaryComponentResponse(
        Long id,
        String name,
        SalaryComponentType componentType,
        BigDecimal amount
) {}
