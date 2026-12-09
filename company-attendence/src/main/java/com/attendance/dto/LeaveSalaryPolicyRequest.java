package com.attendance.dto;

import jakarta.validation.constraints.NotNull;

public record LeaveSalaryPolicyRequest(
        @NotNull Boolean paid
) {
}
