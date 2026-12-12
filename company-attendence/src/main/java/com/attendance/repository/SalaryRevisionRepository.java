package com.attendance.repository;

import com.attendance.entity.SalaryRevision;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface SalaryRevisionRepository extends JpaRepository<SalaryRevision, Long> {

    List<SalaryRevision> findByEmployeeIdSnapshotOrderByEffectiveFromDesc(
            String employeeIdSnapshot);

    List<SalaryRevision> findBySalaryStructureIdSnapshotOrderByEffectiveFromDesc(
            Long salaryStructureIdSnapshot);
}
