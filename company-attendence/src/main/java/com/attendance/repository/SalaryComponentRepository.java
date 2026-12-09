package com.attendance.repository;

import com.attendance.entity.SalaryComponent;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface SalaryComponentRepository
        extends JpaRepository<SalaryComponent, Long> {

    List<SalaryComponent> findBySalaryRevision_IdOrderByIdAsc(
            Long salaryRevisionId
    );
}
