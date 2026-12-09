package com.attendance.dto;

import java.time.LocalDateTime;
import java.util.List;

public record SalaryStructureResponse(
        Long id,
        Long employeeDatabaseId,
        String employeeId,
        String employeeName,
        String department,
        String designation,
        boolean active,
        LocalDateTime createdAt,
        LocalDateTime updatedAt,
        List<SalaryRevisionResponse> revisions
) {}
