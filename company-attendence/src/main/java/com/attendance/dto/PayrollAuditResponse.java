package com.attendance.dto;

import java.time.LocalDateTime;

public record PayrollAuditResponse(
        Long id,
        String actorEmployeeId,
        String actorName,
        String action,
        String reason,
        String previousStatus,
        String newStatus,
        String details,
        LocalDateTime createdAt
) {}
