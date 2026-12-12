package com.attendance.repository;

import com.attendance.entity.ManualPayslip;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;

import java.util.List;
import java.util.Optional;

public interface ManualPayslipRepository extends JpaRepository<ManualPayslip, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from ManualPayslip p where p.id = :id")
    Optional<ManualPayslip> findByIdForUpdate(@Param("id") Long id);


    List<ManualPayslip> findByEmployeeIdSnapshotAndStatusOrderBySalaryYearDescSalaryMonthDesc(
            String employeeIdSnapshot, String status);

    List<ManualPayslip> findBySalaryYearAndSalaryMonthOrderByEmployeeNameSnapshotAsc(
            Integer salaryYear, Integer salaryMonth);

    List<ManualPayslip> findByEmployeeIdSnapshotOrderBySalaryYearDescSalaryMonthDescVersionDesc(
            String employeeIdSnapshot);

    Optional<ManualPayslip> findByPayslipNumber(String payslipNumber);

    Optional<ManualPayslip> findTopByEmployeeIdSnapshotAndSalaryYearAndSalaryMonthOrderByVersionDesc(
            String employeeIdSnapshot, Integer salaryYear, Integer salaryMonth);

    boolean existsByEmployeeIdSnapshotAndSalaryYearAndSalaryMonthAndStatusNot(
            String employeeIdSnapshot, Integer salaryYear, Integer salaryMonth, String status);

    boolean existsByEmployeeIdSnapshotAndSalaryYearAndSalaryMonthAndStatusNotAndIdNot(
            String employeeIdSnapshot, Integer salaryYear, Integer salaryMonth,
            String status, Long id);

    boolean existsByEmployeeIdSnapshotAndSalaryYearAndSalaryMonthAndVersionAndStatusNot(
            String employeeIdSnapshot, Integer salaryYear, Integer salaryMonth,
            Integer version, String status);

    List<ManualPayslip> findByCorrectsPayslipIdSnapshotOrderByVersionDesc(Long payslipId);
}
