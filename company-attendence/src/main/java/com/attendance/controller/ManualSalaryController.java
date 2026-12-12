package com.attendance.controller;

import com.attendance.dto.ManualSalaryRevisionRequest;
import com.attendance.dto.ManualSalaryRevisionResponse;
import com.attendance.dto.ManualSalaryStructureRequest;
import com.attendance.dto.ManualSalaryStructureResponse;
import com.attendance.entity.Employee;
import com.attendance.entity.SalaryStructure;
import com.attendance.service.SalaryManagementService;
import com.attendance.service.SalaryCsvExportService;
import com.attendance.repository.EmployeeRepository;

import jakarta.validation.Valid;

import java.util.List;
import java.util.Map;

import org.springframework.http.ResponseEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
public class ManualSalaryController {

    private final SalaryManagementService salaryService;
    private final EmployeeRepository employeeRepository;
    private final SalaryCsvExportService csvExportService;

    public ManualSalaryController(
            SalaryManagementService salaryService,
            EmployeeRepository employeeRepository,
            SalaryCsvExportService csvExportService) {
        this.salaryService = salaryService;
        this.employeeRepository = employeeRepository;
        this.csvExportService = csvExportService;
    }

    private boolean isAdmin(Authentication authentication) {
        return authentication != null
                && authentication.getAuthorities().stream()
                .anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()));
    }

    private Employee getLoggedInEmployee(Authentication authentication) {
        if (authentication == null || !authentication.isAuthenticated()) {
            throw new AccessDeniedException("Authentication required.");
        }

        String loginId = authentication.getName();

        return employeeRepository
                .findByEmployeeIdOrUsername(loginId, loginId)
                .filter(Employee::isActive)
                .orElseThrow(() ->
                        new AccessDeniedException("Active employee account not found."));
    }

    private SalaryStructure toEntity(ManualSalaryStructureRequest request) {
        SalaryStructure salary = new SalaryStructure();

        salary.setBasicSalary(request.basicSalary());
        salary.setHra(request.hra());
        salary.setConveyance(request.conveyance());
        salary.setMedicalAllowance(request.medicalAllowance());
        salary.setSpecialAllowance(request.specialAllowance());
        salary.setOtherEarnings(request.otherEarnings());

        salary.setProvidentFund(request.providentFund());
        salary.setEsi(request.esi());
        salary.setProfessionalTax(request.professionalTax());
        salary.setTds(request.tds());
        salary.setOtherDeductions(request.otherDeductions());

        return salary;
    }

    @GetMapping("/api/admin/salaries/exports/structures")
    public ResponseEntity<byte[]> exportSalaryStructures(
            Authentication authentication) {

        if (!isAdmin(authentication)) {
            throw new AccessDeniedException("Admin access required.");
        }

        return csvDownload(
                csvExportService.exportStructures(),
                "salary-structures.csv");
    }

    @GetMapping("/api/admin/salaries/exports/revisions")
    public ResponseEntity<byte[]> exportSalaryRevisions(
            Authentication authentication) {

        if (!isAdmin(authentication)) {
            throw new AccessDeniedException("Admin access required.");
        }

        return csvDownload(
                csvExportService.exportRevisions(),
                "salary-revisions.csv");
    }

    private ResponseEntity<byte[]> csvDownload(byte[] content, String filename) {
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"" + filename + "\"")
                .contentType(new MediaType("text", "csv"))
                .contentLength(content.length)
                .body(content);
    }

    @PostMapping("/api/admin/salaries/{employeeId}")
    public ResponseEntity<?> createSalary(
            Authentication authentication,
            @PathVariable String employeeId,
            @Valid @RequestBody ManualSalaryStructureRequest request) {

        if (!isAdmin(authentication)) {
            throw new AccessDeniedException("Admin access required.");
        }

        try {
            SalaryStructure saved = salaryService.createStructure(
                    authentication,
                    employeeId,
                    toEntity(request),
                    request.effectiveFrom(),
                    request.adminRemarks());

            return ResponseEntity.ok(
                    ManualSalaryStructureResponse.from(saved));

        } catch (IllegalArgumentException ex) {
            return ResponseEntity.badRequest()
                    .body(Map.of("message", ex.getMessage()));
        }
    }

    @PostMapping("/api/admin/salaries/{employeeId}/revisions")
    public ResponseEntity<?> reviseSalary(
            Authentication authentication,
            @PathVariable String employeeId,
            @Valid @RequestBody ManualSalaryRevisionRequest request) {

        if (!isAdmin(authentication)) {
            throw new AccessDeniedException("Admin access required.");
        }

        try {
            SalaryStructure saved = salaryService.reviseStructure(
                    authentication,
                    employeeId,
                    toEntity(request.salary()),
                    request.salary().effectiveFrom(),
                    request.reason());

            return ResponseEntity.ok(
                    ManualSalaryStructureResponse.from(saved));

        } catch (IllegalArgumentException ex) {
            return ResponseEntity.badRequest()
                    .body(Map.of("message", ex.getMessage()));
        }
    }

    @GetMapping("/api/admin/salaries/{employeeId}")
    public ResponseEntity<?> getEmployeeSalary(
            Authentication authentication,
            @PathVariable String employeeId) {

        if (!isAdmin(authentication)) {
            throw new AccessDeniedException("Admin access required.");
        }

        return ResponseEntity.ok(
                salaryService.getEmployeeStructures(employeeId).stream()
                        .map(ManualSalaryStructureResponse::from)
                        .toList());
    }

    @GetMapping("/api/admin/salaries/{employeeId}/revisions")
    public ResponseEntity<?> getEmployeeSalaryRevisions(
            Authentication authentication,
            @PathVariable String employeeId) {

        if (!isAdmin(authentication)) {
            throw new AccessDeniedException("Admin access required.");
        }

        return ResponseEntity.ok(
                salaryService.getEmployeeRevisions(employeeId).stream()
                        .map(ManualSalaryRevisionResponse::from)
                        .toList());
    }

    @GetMapping("/api/employee/salary")
    public ResponseEntity<?> getMySalary(Authentication authentication) {
        Employee employee = getLoggedInEmployee(authentication);

        return ResponseEntity.ok(
                salaryService.getEmployeeStructures(employee.getEmployeeId()).stream()
                        .map(ManualSalaryStructureResponse::from)
                        .toList());
    }

    @GetMapping("/api/employee/salary/revisions")
    public ResponseEntity<?> getMySalaryRevisions(
            Authentication authentication) {
        Employee employee = getLoggedInEmployee(authentication);

        return ResponseEntity.ok(
                salaryService.getEmployeeRevisions(employee.getEmployeeId()).stream()
                        .map(ManualSalaryRevisionResponse::from)
                        .toList());
    }
}
