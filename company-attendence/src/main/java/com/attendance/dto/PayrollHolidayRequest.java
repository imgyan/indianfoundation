package com.attendance.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

public record PayrollHolidayRequest(
        @NotNull LocalDate holidayDate,
        @NotBlank @Size(max = 120) String name,
        @Size(max = 500) String notes
) {
}
