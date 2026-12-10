package com.attendance.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record PayrollActionRequest(
        @NotBlank(message = "A reason is required.")
        @Size(max = 2000, message = "Reason must not exceed 2000 characters.")
        String reason
) {}
