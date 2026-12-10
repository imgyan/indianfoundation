package com.attendance.controller;

import com.attendance.repository.PayrollRecordRepository;
import com.attendance.repository.PayrollRunRepository;
import com.attendance.service.PayrollGenerationService;

import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.*;

class PayrollAdminControllerConcurrencyTest {

    @Test
    void concurrentDuplicatePayrollGenerationReturnsConflict() {
        PayrollGenerationService service =
                mock(PayrollGenerationService.class);
        PayrollRunRepository runRepository =
                mock(PayrollRunRepository.class);
        PayrollRecordRepository recordRepository =
                mock(PayrollRecordRepository.class);

        when(service.generate(2093, 2))
                .thenThrow(new DataIntegrityViolationException(
                        "Unique payroll period constraint"));
        when(runRepository.existsByPayrollYearAndPayrollMonth(2093, 2))
                .thenReturn(true);

        PayrollAdminController controller = new PayrollAdminController(
                service, runRepository, recordRepository);

        ResponseEntity<?> response =
                controller.generatePayroll(2093, 2);

        assertEquals(HttpStatus.CONFLICT, response.getStatusCode());
        assertEquals(
                "A payroll run for this month was created by another request. Refresh payroll history.",
                ((Map<?, ?>) response.getBody()).get("message"));

        verify(runRepository)
                .existsByPayrollYearAndPayrollMonth(2093, 2);
    }
}
