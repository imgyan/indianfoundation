package com.attendance.controller;

import com.attendance.dto.PayrollRecordResponse;
import com.attendance.dto.PayrollActionRequest;
import com.attendance.dto.PayrollAuditResponse;
import com.attendance.dto.PayrollRunDetailResponse;
import com.attendance.dto.PayrollRunResponse;
import com.attendance.entity.Employee;
import com.attendance.entity.PayrollAuditLog;
import com.attendance.entity.PayrollRecord;
import com.attendance.entity.PayrollRun;
import com.attendance.repository.EmployeeRepository;
import com.attendance.repository.PayrollAuditLogRepository;
import com.attendance.repository.PayrollRecordRepository;
import com.attendance.repository.PayrollRunRepository;
import com.attendance.service.PayrollGenerationService;
import com.attendance.service.PayrollGenerationWorkflowService;

import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.annotation.Transactional;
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

    @Autowired
    private PayrollGenerationWorkflowService generationWorkflow;

    @Autowired
    private EmployeeRepository employeeRepository;

    @Autowired
    private PayrollAuditLogRepository auditRepository;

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
            PayrollRun run;

            if (generationWorkflow != null) {
                Employee actor = currentAdmin();
                run = generationWorkflow.generate(year, month, actor);
            } else {
                // Retains compatibility with the existing direct-construction
                // concurrency test.
                run = payrollService.generate(year, month);
                Employee actor = currentAdmin();
                writeAudit(
                        run,
                        actor,
                        "GENERATED",
                        "Payroll run generated for " + year + "-" + month + ".",
                        null,
                        run.getStatus(),
                        "Included employees: " + run.getEmployeeCount()
                                + "; review-required records: "
                                + run.getReviewRequiredCount());
            }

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

    @PostMapping("/runs/{id}/recalculate")
    @Transactional
    public ResponseEntity<?> recalculatePayroll(
            @PathVariable Long id,
            @Valid @RequestBody PayrollActionRequest request) {
        try {
            PayrollRun before = runRepository.findByIdForUpdate(id).orElse(null);
            if (before == null) {
                return ResponseEntity.notFound().build();
            }

            if ("APPROVED".equalsIgnoreCase(before.getStatus())) {
                return ResponseEntity.badRequest().body(
                        Map.of("message",
                                "Approved payroll cannot be recalculated."));
            }

            String previousStatus = before.getStatus();
            PayrollRun updated = payrollService.recalculate(id);
            Employee actor = currentAdmin();

            writeAudit(
                    updated,
                    actor,
                    "RECALCULATED",
                    request.reason().trim(),
                    previousStatus,
                    updated.getStatus(),
                    "Included employees: " + updated.getEmployeeCount()
                            + "; review-required records: "
                            + updated.getReviewRequiredCount());

            return ResponseEntity.ok(toRunResponse(updated));
        } catch (IllegalArgumentException | IllegalStateException ex) {
            return ResponseEntity.badRequest()
                    .body(Map.of("message", safeMessage(ex)));
        }
    }

    @PostMapping("/runs/{id}/approve")
    @Transactional
    public ResponseEntity<?> approvePayroll(
            @PathVariable Long id,
            @Valid @RequestBody PayrollActionRequest request) {

        PayrollRun run = runRepository.findByIdForUpdate(id).orElse(null);
        if (run == null) {
            return ResponseEntity.notFound().build();
        }

        if ("APPROVED".equalsIgnoreCase(run.getStatus())) {
            return ResponseEntity.badRequest().body(
                    Map.of("message", "This payroll run is already approved."));
        }

        List<PayrollRecord> records =
                recordRepository.findByPayrollRun_IdOrderByEmployeeNameSnapshotAsc(id);

        List<PayrollRecord> included = records.stream()
                .filter(record ->
                        !"EXCLUDED".equalsIgnoreCase(record.getCalculationStatus()))
                .toList();

        if (included.isEmpty()) {
            return ResponseEntity.badRequest().body(
                    Map.of("message", "Payroll cannot be approved without included employee records."));
        }

        boolean unresolved = included.stream().anyMatch(record ->
                record.isReviewRequired() || record.getNetAmount() == null);

        if (unresolved) {
            return ResponseEntity.badRequest().body(
                    Map.of("message", "Approval blocked. Resolve every included employee review and recalculate payroll first."));
        }

        String previousStatus = run.getStatus();
        run.setStatus("APPROVED");
        run = runRepository.save(run);

        Employee actor = currentAdmin();
        writeAudit(
                run,
                actor,
                "APPROVED",
                request.reason().trim(),
                previousStatus,
                "APPROVED",
                "Approved employee records: " + included.size());

        return ResponseEntity.ok(toRunResponse(run));
    }

    @GetMapping("/runs/{id}/audit")
    public ResponseEntity<?> getPayrollAudit(@PathVariable Long id) {
        if (!runRepository.existsById(id)) {
            return ResponseEntity.notFound().build();
        }

        List<PayrollAuditResponse> audit = auditRepository
                .findByPayrollRun_IdOrderByCreatedAtDesc(id)
                .stream()
                .map(entry -> new PayrollAuditResponse(
                        entry.getId(),
                        entry.getActorEmployeeId(),
                        entry.getActorName(),
                        entry.getAction(),
                        entry.getReason(),
                        entry.getPreviousStatus(),
                        entry.getNewStatus(),
                        entry.getDetails(),
                        entry.getCreatedAt()))
                .toList();

        return ResponseEntity.ok(audit);
    }

    private Employee currentAdmin() {
        Authentication authentication =
                SecurityContextHolder.getContext().getAuthentication();

        if (authentication == null || !authentication.isAuthenticated()
                || authentication.getAuthorities().stream()
                        .noneMatch(authority ->
                                "ROLE_ADMIN".equals(authority.getAuthority()))) {
            throw new IllegalStateException("Authenticated admin identity is unavailable.");
        }

        return employeeRepository.findByEmployeeId(authentication.getName())
                .filter(employee -> "ADMIN".equalsIgnoreCase(employee.getRole()))
                .orElseGet(() -> {
                    Employee actor = new Employee();
                    actor.setEmployeeId(authentication.getName());
                    actor.setName(authentication.getName());
                    actor.setRole("ADMIN");
                    return actor;
                });
    }

    private void writeAudit(
            PayrollRun run,
            Employee actor,
            String action,
            String reason,
            String previousStatus,
            String newStatus,
            String details) {

        PayrollAuditLog entry = new PayrollAuditLog();
        entry.setPayrollRun(run);
        entry.setActorEmployeeId(actor.getEmployeeId());
        entry.setActorName(actor.getName());
        entry.setAction(action);
        entry.setReason(reason);
        entry.setPreviousStatus(previousStatus);
        entry.setNewStatus(newStatus);
        entry.setDetails(details);
        auditRepository.save(entry);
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
                record.getExclusionReason(),
                record.getCalculatedAt()
        );
    }

    private String safeMessage(Exception ex) {
        return ex.getMessage() == null
                ? "Unable to process the payroll request."
                : ex.getMessage();
    }
}
