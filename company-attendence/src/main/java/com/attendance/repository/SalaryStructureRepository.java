package com.attendance.repository;

import com.attendance.entity.SalaryStructure;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface SalaryStructureRepository extends JpaRepository<SalaryStructure, Long> {

    List<SalaryStructure> findByEmployeeIdSnapshotOrderByEffectiveFromDesc(String employeeIdSnapshot);

    Optional<SalaryStructure> findFirstByEmployeeIdSnapshotAndActiveTrueOrderByEffectiveFromDesc(
            String employeeIdSnapshot);

    List<SalaryStructure> findByActiveTrueOrderByEmployeeNameSnapshotAsc();

    List<SalaryStructure> findByScheduledTrueAndEffectiveFromLessThanEqualOrderByEffectiveFromAsc(
            java.time.LocalDate effectiveFrom);

    boolean existsByEmployeeIdSnapshotAndEffectiveFrom(
            String employeeIdSnapshot, java.time.LocalDate effectiveFrom);

    boolean existsByEmployeeIdSnapshotAndScheduledTrue(String employeeIdSnapshot);
}
