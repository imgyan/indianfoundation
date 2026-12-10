package com.attendance.controller;

import com.attendance.dto.PayrollRecordResponse;
import com.attendance.dto.PayrollRunDetailResponse;
import com.attendance.dto.PayrollRunResponse;
import com.attendance.entity.PayrollRecord;
import com.attendance.entity.PayrollRun;
import com.attendance.repository.PayrollRecordRepository;
import com.attendance.repository.PayrollRunRepository;
import com.attendance.service.PayrollGenerationService;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Comparator;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/admin/payroll")
public class PayrollAdminController {

    private final PayrollGenerationService payrollService;
    private final PayrollRunRepository runRepository;
    private final PayrollRecordRepository recordRepository;

    public PayrollAdminController(
            PayrollGenerationService payrollService,
            PayrollRunRepository runRepository,
            PayrollRecordRepository recordRepository) {
        this.payrollService = payrollService;
        this.runRepository = runRepository;
        this.recordRepository = recordRepository;
    }

    @PostMapping("/runs")
    public ResponseEntity<?> generatePayroll(
            @RequestParam int year,
            @RequestParam int month) {
        try {
            PayrollRun run = payrollService.generate(year, month);
            return ResponseEntity.status(HttpStatus.CREATED)
                    .body(toRunResponse(run));
        } catch (IllegalArgumentException ex) {
            return ResponseEntity.badRequest()
                    .body(Map.of("message", safeMessage(ex)));
        } catch (IllegalStateException ex) {
            return ResponseEntity.badRequest()
                    .body(Map.of("message", safeMessage(ex)));
        } catch (DataIntegrityViolationException ex) {
            if (runRepository.existsByPayrollYearAndPayrollMonth(year, month)) {
                return ResponseEntity.status(HttpStatus.CONFLICT)
                        .body(Map.of(
                                "message",
                                "A payroll run for this month was created by another request. Refresh payroll history."));
            }
            throw ex;
        }
    }

    @GetMapping("/runs")
    public List<PayrollRunResponse> getPayrollRuns() {
        return runRepository.findAll().stream()
                .sorted(
                        Comparator.comparing(PayrollRun::getPayrollYear)
                                .thenComparing(PayrollRun::getPayrollMonth)
                                .reversed()
                )
                .map(this::toRunResponse)
                .toList();
    }

    @GetMapping("/runs/{id}")
    public ResponseEntity<PayrollRunDetailResponse> getPayrollRun(
            @PathVariable Long id) {

        return runRepository.findById(id)
                .map(run -> {
                    List<PayrollRecordResponse> records =
                            recordRepository
                                    .findByPayrollRun_IdOrderByEmployeeNameSnapshotAsc(
                                            id)
                                    .stream()
                                    .map(this::toRecordResponse)
                                    .toList();

                    return ResponseEntity.ok(
                            new PayrollRunDetailResponse(
                                    toRunResponse(run), records));
                })
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    private PayrollRunResponse toRunResponse(PayrollRun run) {
        return new PayrollRunResponse(
                run.getId(),
                run.getPayrollYear(),
                run.getPayrollMonth(),
                run.getStatus(),
                run.getEmployeeCount(),
                run.getReviewRequiredCount(),
                run.getGeneratedAt()
        );
    }

    private PayrollRecordResponse toRecordResponse(PayrollRecord record) {
        return new PayrollRecordResponse(
                record.getId(),
                record.getEmployeeIdSnapshot(),
                record.getEmployeeNameSnapshot(),
                record.getEmployeeDepartmentSnapshot(),
                record.getJoiningDateSnapshot(),
                record.getLastWorkingDateSnapshot(),
                record.getCalculationStatus(),
                record.getBasicAmount(),
                record.getEarningAmount(),
                record.getDeductionAmount(),
                record.getGrossAmount(),
                record.getUnpaidLeaveDeduction(),
                record.getNetAmount(),
                record.getScheduledWorkingDays(),
                record.getPayableDays(),
                record.isReviewRequired(),
                record.getReviewReason(),
                record.getCalculatedAt()
        );
    }

    private String safeMessage(Exception ex) {
        return ex.getMessage() == null
                ? "Unable to process the payroll request."
                : ex.getMessage();
    }
}
