package com.attendance.repository;

import com.attendance.entity.Employee;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface EmployeeRepository extends JpaRepository<Employee, Long> {

	Optional<Employee> findByEmployeeId(String employeeId);

	Optional<Employee> findByUsername(String username);

	Optional<Employee> findByEmployeeIdOrUsername(String employeeId, String username);

	boolean existsByEmployeeId(String employeeId);

	boolean existsByUsername(String username);

	List<Employee> findByRole(String role);

	List<Employee> findByActiveTrue();

	
}
