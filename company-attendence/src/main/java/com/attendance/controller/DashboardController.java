package com.attendance.controller;

import java.util.Map;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.attendance.entity.Employee;
import com.attendance.repository.EmployeeRepository;

@RestController
@RequestMapping("/api/dashboard")
public class DashboardController {

	private final EmployeeRepository employeeRepository;

	public DashboardController(EmployeeRepository employeeRepository) {
		this.employeeRepository = employeeRepository;
	}

	@GetMapping("/summary")
	public ResponseEntity<?> summary(Authentication authentication) {

		Employee current = employeeRepository.findByEmployeeId(authentication.getName()).orElseThrow();

		if ("ADMIN".equals(current.getRole())) {

			long totalEmployees = employeeRepository.findByRole("EMPLOYEE").size();

			long activeEmployees = employeeRepository.findByRole("EMPLOYEE").stream().filter(Employee::isActive)
					.count();

			return ResponseEntity.ok(Map.of("role", "ADMIN", "name", current.getName(), "totalEmployees",
					totalEmployees, "activeEmployees", activeEmployees));
		}

		return ResponseEntity.ok(Map.of("role", "EMPLOYEE", "name", current.getName(), "employeeId",
				current.getEmployeeId(), "department", current.getDepartment() == null ? "" : current.getDepartment(),
				"designation", current.getDesignation() == null ? "" : current.getDesignation()));
	}
}
