package com.attendance.repository;

import com.attendance.entity.Employee;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;

import java.util.List;
import java.util.Optional;

public interface EmployeeRepository extends JpaRepository<Employee, Long> {

        @Lock(LockModeType.PESSIMISTIC_WRITE)
        @Query("select e from Employee e where e.id = :id")
        Optional<Employee> findByIdForUpdate(@Param("id") Long id);

	Optional<Employee> findByEmployeeId(String employeeId);

	Optional<Employee> findByUsername(String username);

	Optional<Employee> findByEmployeeIdOrUsername(String employeeId, String username);

	boolean existsByEmployeeId(String employeeId);

	boolean existsByUsername(String username);

	List<Employee> findByRole(String role);

	List<Employee> findByActiveTrue();

	
}
