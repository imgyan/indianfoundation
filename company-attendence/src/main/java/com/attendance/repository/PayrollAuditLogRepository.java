package com.attendance.repository;

import com.attendance.entity.PayrollAuditLog;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface PayrollAuditLogRepository
        extends JpaRepository<PayrollAuditLog, Long> {

    List<PayrollAuditLog> findByPayrollRun_IdOrderByCreatedAtDesc(
            Long payrollRunId
    );
}
