package com.attendance.dto;

import java.time.LocalDateTime;

public record LeaveSalaryPolicyResponse(
        String leaveType,
        boolean paid,
        boolean active,
        LocalDateTime updatedAt
) {
}
