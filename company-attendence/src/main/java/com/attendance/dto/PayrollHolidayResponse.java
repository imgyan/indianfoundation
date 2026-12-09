package com.attendance.dto;

import java.time.LocalDate;
import java.time.LocalDateTime;

public record PayrollHolidayResponse(
        Long id,
        LocalDate holidayDate,
        String name,
        String notes,
        boolean active,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
) {
}
