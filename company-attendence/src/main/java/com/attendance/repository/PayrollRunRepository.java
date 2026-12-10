package com.attendance.repository;

import com.attendance.entity.PayrollRun;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;
import java.util.Optional;

public interface PayrollRunRepository
        extends JpaRepository<PayrollRun, Long> {

    Optional<PayrollRun> findByPayrollYearAndPayrollMonth(
        Integer payrollYear,
        Integer payrollMonth
    );

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from PayrollRun r where r.id = :id")
    Optional<PayrollRun> findByIdForUpdate(@Param("id") Long id);

    boolean existsByPayrollYearAndPayrollMonth(
        Integer payrollYear,
        Integer payrollMonth
    );
}
