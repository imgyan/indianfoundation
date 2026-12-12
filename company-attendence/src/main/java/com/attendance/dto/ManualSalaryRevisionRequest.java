package com.attendance.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ManualSalaryRevisionRequest(

        @NotNull
        @Valid
        ManualSalaryStructureRequest salary,

        @NotBlank
        @Size(max = 1000)
        String reason

) {}
