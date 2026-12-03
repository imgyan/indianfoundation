package com.attendance.controller;

import com.attendance.entity.Employee;
import com.attendance.repository.EmployeeRepository;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

	private final AuthenticationManager authenticationManager;
	private final SecurityContextRepository securityContextRepository;
	private final EmployeeRepository employeeRepository;

	public AuthController(AuthenticationManager authenticationManager,
			SecurityContextRepository securityContextRepository, EmployeeRepository employeeRepository) {

		this.authenticationManager = authenticationManager;
		this.securityContextRepository = securityContextRepository;
		this.employeeRepository = employeeRepository;
	}

	@GetMapping("/csrf")
	public Map<String, String> csrf(CsrfToken csrfToken) {
		return Map.of("token", csrfToken.getToken());
	}

	@PostMapping("/login")
	public ResponseEntity<?> login(@RequestBody LoginRequest request, HttpServletRequest httpRequest,
			HttpServletResponse httpResponse) {

		try {
			if (request.loginId() == null || request.password() == null || request.loginId().isBlank()
					|| request.password().isBlank()) {

				return ResponseEntity.badRequest()
						.body(Map.of("message", "Employee ID/Username and password are required."));
			}

			Authentication authentication = authenticationManager.authenticate(
					new UsernamePasswordAuthenticationToken(request.loginId().trim(), request.password()));

			SecurityContext context = SecurityContextHolder.createEmptyContext();

			context.setAuthentication(authentication);
			SecurityContextHolder.setContext(context);

			securityContextRepository.saveContext(context, httpRequest, httpResponse);

			Employee employee = employeeRepository.findByEmployeeId(authentication.getName()).orElseThrow();

			return ResponseEntity.ok(Map.of("message", "Login successful", "employeeId", employee.getEmployeeId(),
					"username", employee.getUsername(), "name", employee.getName(), "role", employee.getRole()));

		} catch (Exception ex) {
			SecurityContextHolder.clearContext();

			return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
					.body(Map.of("message", "Invalid Employee ID/Username or password."));
		}
	}

	@GetMapping("/me")
	public ResponseEntity<?> currentUser(Authentication authentication) {

		if (authentication == null || !authentication.isAuthenticated()) {
			return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("message", "Not logged in"));
		}

		return employeeRepository.findByEmployeeId(authentication.getName())
				.map(employee -> ResponseEntity
						.ok(Map.of("employeeId", employee.getEmployeeId(), "username", employee.getUsername(), "name",
								employee.getName(), "email", employee.getEmail() == null ? "" : employee.getEmail(),
								"department", employee.getDepartment() == null ? "" : employee.getDepartment(),
								"designation", employee.getDesignation() == null ? "" : employee.getDesignation(),
								"role", employee.getRole())))
				.orElseGet(() -> ResponseEntity.status(HttpStatus.NOT_FOUND)
						.body(Map.of("message", "Employee not found")));
	}

	@PostMapping("/logout")
	public ResponseEntity<?> logout(HttpServletRequest request, HttpServletResponse response) {

		SecurityContextHolder.clearContext();

		HttpSession session = request.getSession(false);

		if (session != null) {
			session.invalidate();
		}

		return ResponseEntity.ok(Map.of("message", "Logout successful"));
	}

	public record LoginRequest(String loginId, String password) {
	}
}
