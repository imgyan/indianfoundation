package com.attendance.repository;

import com.attendance.entity.PayrollRun;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

public interface PayrollRunRepository
        extends JpaRepository<PayrollRun, Long> {

    Optional<PayrollRun> findByPayrollYearAndPayrollMonth(
        Integer payrollYear,
        Integer payrollMonth
    );

    boolean existsByPayrollYearAndPayrollMonth(
        Integer payrollYear,
        Integer payrollMonth
    );
}
