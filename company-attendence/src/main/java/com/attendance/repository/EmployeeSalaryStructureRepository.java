package com.attendance.repository;

import com.attendance.entity.EmployeeSalaryStructure;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Query;

import java.util.Optional;

public interface EmployeeSalaryStructureRepository
        extends JpaRepository<EmployeeSalaryStructure, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from EmployeeSalaryStructure s where s.id = :id")
    Optional<EmployeeSalaryStructure> findByIdForUpdate(@Param("id") Long id);

    Optional<EmployeeSalaryStructure> findByEmployee_Id(Long employeeId);

    boolean existsByEmployee_Id(Long employeeId);
}
