package com.attendance.dto;

import java.util.List;

public record PayrollRunDetailResponse(
        PayrollRunResponse run,
        List<PayrollRecordResponse> records
) {}
