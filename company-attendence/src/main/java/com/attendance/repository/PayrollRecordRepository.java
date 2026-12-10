package com.attendance.repository;

import com.attendance.entity.PayrollRecord;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface PayrollRecordRepository
        extends JpaRepository<PayrollRecord, Long> {

    List<PayrollRecord> findByEmployee_Id(Long employeeId);

    List<PayrollRecord> findByPayrollRun_IdOrderByEmployeeNameSnapshotAsc(
        Long payrollRunId
    );

    boolean existsByPayrollRun_IdAndEmployeeIdSnapshot(
        Long payrollRunId,
        String employeeIdSnapshot
    );

    long countByPayrollRun_IdAndReviewRequiredTrue(Long payrollRunId);
}
