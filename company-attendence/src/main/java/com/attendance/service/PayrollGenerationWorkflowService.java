package com.attendance.service;

import com.attendance.entity.Employee;
import com.attendance.entity.PayrollAuditLog;
import com.attendance.entity.PayrollRun;
import com.attendance.repository.PayrollAuditLogRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PayrollGenerationWorkflowService {

    private final PayrollGenerationService payrollService;
    private final PayrollAuditLogRepository auditRepository;

    public PayrollGenerationWorkflowService(
            PayrollGenerationService payrollService,
            PayrollAuditLogRepository auditRepository) {
        this.payrollService = payrollService;
        this.auditRepository = auditRepository;
    }

    @Transactional
    public PayrollRun generate(
            int year,
            int month,
            Employee actor) {

        PayrollRun run = payrollService.generate(year, month);

        PayrollAuditLog entry = new PayrollAuditLog();
        entry.setPayrollRun(run);
        entry.setActorEmployeeId(actor.getEmployeeId());
        entry.setActorName(actor.getName());
        entry.setAction("GENERATED");
        entry.setReason(
                "Payroll run generated for " + year + "-" + month + ".");
        entry.setPreviousStatus(null);
        entry.setNewStatus(run.getStatus());
        entry.setDetails(
                "Included employees: " + run.getEmployeeCount()
                        + "; review-required records: "
                        + run.getReviewRequiredCount());

        auditRepository.save(entry);

        return run;
    }
}
