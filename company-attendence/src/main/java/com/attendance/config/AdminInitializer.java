package com.attendance.config;

import java.time.LocalDateTime;
import java.time.ZoneId;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import com.attendance.entity.Employee;
import com.attendance.repository.EmployeeRepository;

@Component
public class AdminInitializer implements CommandLineRunner {

    private final EmployeeRepository employeeRepository;
    private final PasswordEncoder passwordEncoder;

    @Value("${app.admin.employee-id:ADMIN001}")
    private String adminEmployeeId;

    @Value("${app.admin.username:admin}")
    private String adminUsername;

    @Value("${app.admin.password}")
    private String adminPassword;

    public AdminInitializer(
            EmployeeRepository employeeRepository,
            PasswordEncoder passwordEncoder) {

        this.employeeRepository = employeeRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    public void run(String... args) {

        if (employeeRepository.existsByEmployeeId(adminEmployeeId)
                || employeeRepository.existsByUsername(adminUsername)) {
            System.out.println("Admin account already exists.");
            return;
        }

        Employee admin = new Employee();

        admin.setEmployeeId(adminEmployeeId);
        admin.setUsername(adminUsername);
        admin.setPassword(passwordEncoder.encode(adminPassword));
        admin.setName("System Administrator");
        admin.setEmail("admin@company.com");
        admin.setRole("ADMIN");
        admin.setActive(true);
        admin.setCreatedAt(
            LocalDateTime.now(ZoneId.of("Asia/Kolkata"))
        );

        employeeRepository.save(admin);

        System.out.println("Default Admin account created successfully.");
    }
}
