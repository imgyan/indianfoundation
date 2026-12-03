package com.attendance.service;

import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.attendance.dto.PasswordChangeRequest;
import com.attendance.dto.ProfileUpdateRequest;
import com.attendance.entity.Employee;
import com.attendance.repository.EmployeeRepository;

@Service
public class ProfileService {

    private final EmployeeRepository employeeRepository;
    private final PasswordEncoder passwordEncoder;

    public ProfileService(
            EmployeeRepository employeeRepository,
            PasswordEncoder passwordEncoder) {
        this.employeeRepository = employeeRepository;
        this.passwordEncoder = passwordEncoder;
    }

    private Employee getCurrentEmployee(Authentication authentication) {
        String loginId = authentication.getName();

        return employeeRepository
            .findByEmployeeIdOrUsername(loginId, loginId)
            .filter(Employee::isActive)
            .orElseThrow(() ->
                new RuntimeException("Your employee account was not found or is inactive.")
            );
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getMyProfile(Authentication authentication) {
        Employee employee = getCurrentEmployee(authentication);
        return toProfileResponse(employee);
    }

    @Transactional
    public Map<String, Object> updateMyProfile(
            Authentication authentication,
            ProfileUpdateRequest request) {

        Employee employee = getCurrentEmployee(authentication);

        if (request.getUsername() == null || request.getUsername().isBlank()) {
            throw new RuntimeException("Username is required.");
        }

        String username = request.getUsername().trim();

        if (username.length() < 3 || username.length() > 50) {
            throw new RuntimeException("Username must be between 3 and 50 characters.");
        }

        if (!username.matches("[A-Za-z0-9._-]+")) {
            throw new RuntimeException(
                "Username can contain letters, numbers, dots, underscores and hyphens only."
            );
        }

        if (!username.equals(employee.getUsername())
                && employeeRepository.existsByUsername(username)) {
            throw new RuntimeException("This username is already in use.");
        }

        if (request.getName() == null || request.getName().isBlank()
                || request.getName().trim().length() > 100) {
            throw new RuntimeException("Enter a valid name (maximum 100 characters).");
        }

        if (request.getEmail() != null && request.getEmail().length() > 150) {
            throw new RuntimeException("Email address is too long.");
        }

        if (request.getPhone() != null && request.getPhone().length() > 20) {
            throw new RuntimeException("Phone number is too long.");
        }

        employee.setUsername(username);
        employee.setName(request.getName().trim());
        employee.setEmail(clean(request.getEmail()));
        employee.setPhone(clean(request.getPhone()));

        // These fields are editable by the user only if you want employees
        // to maintain their own department/designation information.
        // For company-controlled fields, remove these two assignments.
//        employee.setDepartment(clean(request.getDepartment()));
//        employee.setDesignation(clean(request.getDesignation()));

        return toProfileResponse(employeeRepository.save(employee));
    }

    @Transactional
    public void changeMyPassword(
            Authentication authentication,
            PasswordChangeRequest request) {

        Employee employee = getCurrentEmployee(authentication);

        if (request.getCurrentPassword() == null
                || request.getCurrentPassword().isBlank()) {
            throw new RuntimeException("Enter your current password.");
        }

        if (!passwordEncoder.matches(
                request.getCurrentPassword(), employee.getPassword())) {
            throw new BadCredentialsException("Current password is incorrect.");
        }

        String newPassword = request.getNewPassword();
        String confirmPassword = request.getConfirmPassword();

        if (newPassword == null || newPassword.length() < 8
                || newPassword.length() > 72) {
            throw new RuntimeException(
                "New password must contain between 8 and 72 characters."
            );
        }

        if (!newPassword.equals(confirmPassword)) {
            throw new RuntimeException("New password and confirmation do not match.");
        }

        if (passwordEncoder.matches(newPassword, employee.getPassword())) {
            throw new RuntimeException(
                "Your new password must be different from your current password."
            );
        }

        employee.setPassword(passwordEncoder.encode(newPassword));
        employeeRepository.save(employee);
    }

    private String clean(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private Map<String, Object> toProfileResponse(Employee employee) {
        Map<String, Object> result = new LinkedHashMap<>();

        result.put("id", employee.getId());
        result.put("employeeId", employee.getEmployeeId());
        result.put("username", employee.getUsername());
        result.put("name", employee.getName());
        result.put("email", employee.getEmail());
        result.put("phone", employee.getPhone());
        result.put("department", employee.getDepartment());
        result.put("designation", employee.getDesignation());
        result.put("role", employee.getRole());
        result.put("joiningDate", employee.getJoiningDate());
        result.put("active", employee.isActive());

        // Never return the stored password or password hash.
        return result;
    }
}

