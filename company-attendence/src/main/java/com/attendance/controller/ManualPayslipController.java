package com.attendance.controller;

import com.attendance.dto.ManualPayslipRequest;
import com.attendance.dto.ManualPayslipResponse;
import com.attendance.entity.Employee;
import com.attendance.entity.ManualPayslip;
import com.attendance.repository.EmployeeRepository;
import com.attendance.service.ManualPayslipPdfService;
import com.attendance.service.ManualPayslipService;
import jakarta.validation.Valid;
import org.springframework.core.io.Resource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.io.IOException;
import java.time.Month;
import java.util.List;
import java.util.Map;

@RestController
public class ManualPayslipController {

    private final ManualPayslipService payslipService;
    private final ManualPayslipPdfService pdfService;
    private final EmployeeRepository employeeRepository;

    public ManualPayslipController(
            ManualPayslipService payslipService,
            ManualPayslipPdfService pdfService,
            EmployeeRepository employeeRepository) {
        this.payslipService = payslipService;
        this.pdfService = pdfService;
        this.employeeRepository = employeeRepository;
    }

    private boolean isAdmin(Authentication authentication) {
        return authentication != null
                && authentication.isAuthenticated()
                && authentication.getAuthorities().stream()
                .anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()));
    }

    private void requireAdmin(Authentication authentication) {
        if (!isAdmin(authentication)) {
            throw new AccessDeniedException("Administrator access required.");
        }
    }

    private Employee getLoggedInEmployee(Authentication authentication) {
        if (authentication == null || !authentication.isAuthenticated()) {
            throw new AccessDeniedException("Authentication required.");
        }

        String loginId = authentication.getName();

        return employeeRepository.findByEmployeeIdOrUsername(loginId, loginId)
                .filter(Employee::isActive)
                .orElseThrow(() ->
                        new AccessDeniedException("Active employee account not found."));
    }

    private ManualPayslipResponse response(ManualPayslip payslip) {
        return ManualPayslipResponse.from(payslip);
    }

    @PostMapping("/api/admin/payslips/{employeeId}")
    public ResponseEntity<?> createDraft(
            Authentication authentication,
            @PathVariable String employeeId,
            @Valid @RequestBody ManualPayslipRequest request) {
        requireAdmin(authentication);

        try {
            return ResponseEntity.ok(response(
                    payslipService.createDraft(authentication, employeeId, request)));
        } catch (IllegalArgumentException ex) {
            return badRequest(ex);
        }
    }

    @PutMapping("/api/admin/payslips/{id}")
    public ResponseEntity<?> updateDraft(
            Authentication authentication,
            @PathVariable Long id,
            @Valid @RequestBody ManualPayslipRequest request) {
        requireAdmin(authentication);

        try {
            return ResponseEntity.ok(response(
                    payslipService.updateDraft(authentication, id, request)));
        } catch (IllegalArgumentException ex) {
            return badRequest(ex);
        }
    }

    @PostMapping("/api/admin/payslips/{id}/issue")
    public ResponseEntity<?> issue(
            Authentication authentication,
            @PathVariable Long id) {
        requireAdmin(authentication);

        try {
            return ResponseEntity.ok(response(
                    payslipService.issue(authentication, id)));
        } catch (IllegalArgumentException ex) {
            return badRequest(ex);
        }
    }

    @PostMapping("/api/admin/payslips/{id}/void")
    public ResponseEntity<?> voidPayslip(
            Authentication authentication,
            @PathVariable Long id,
            @RequestBody Map<String, String> body) {
        requireAdmin(authentication);

        try {
            String reason = body == null ? null : body.get("reason");
            return ResponseEntity.ok(response(
                    payslipService.voidPayslip(authentication, id, reason)));
        } catch (IllegalArgumentException ex) {
            return badRequest(ex);
        }
    }

    @PostMapping("/api/admin/payslips/{id}/correction")
    public ResponseEntity<?> createCorrection(
            Authentication authentication,
            @PathVariable Long id,
            @Valid @RequestBody ManualPayslipRequest request) {
        requireAdmin(authentication);

        try {
            return ResponseEntity.ok(response(
                    payslipService.createCorrectionDraft(authentication, id, request)));
        } catch (IllegalArgumentException ex) {
            return badRequest(ex);
        }
    }

    @GetMapping("/api/admin/payslips")
    public ResponseEntity<?> getMonthlyPayslips(
            Authentication authentication,
            @RequestParam Integer year,
            @RequestParam Integer month) {
        requireAdmin(authentication);

        if (year < 2000 || year > 2100 || month < 1 || month > 12) {
            return ResponseEntity.badRequest()
                    .body(Map.of("message", "Invalid salary month or year."));
        }

        return ResponseEntity.ok(
                payslipService.getMonthlyPayslips(year, month).stream()
                        .map(this::response)
                        .toList());
    }

    @GetMapping("/api/admin/payslips/{id}")
    public ResponseEntity<?> getAdminPayslip(
            Authentication authentication,
            @PathVariable Long id) {
        requireAdmin(authentication);
        return ResponseEntity.ok(response(payslipService.getPayslip(id)));
    }

    @GetMapping("/api/admin/payslips/{id}/pdf")
    public ResponseEntity<Resource> downloadAdminPdf(
            Authentication authentication,
            @PathVariable Long id) throws IOException {
        requireAdmin(authentication);

        ManualPayslip payslip = payslipService.getPayslip(id);
        return pdfResponse(payslip);
    }

    @GetMapping("/api/employee/payslips")
    public ResponseEntity<?> getMyPayslips(Authentication authentication) {
        Employee employee = getLoggedInEmployee(authentication);

        return ResponseEntity.ok(
                payslipService.getEmployeePayslips(employee.getEmployeeId()).stream()
                        .map(this::response)
                        .toList());
    }

    @GetMapping("/api/employee/payslips/history")
    public ResponseEntity<?> getMyPayslipHistory(Authentication authentication) {
        Employee employee = getLoggedInEmployee(authentication);

        List<ManualPayslipResponse> history =
                payslipService.getEmployeePayslipHistory(employee.getEmployeeId())
                        .stream()
                        .filter(p -> !"DRAFT".equals(p.getStatus()))
                        .map(this::response)
                        .toList();

        return ResponseEntity.ok(history);
    }

    @GetMapping("/api/employee/payslips/{id}")
    public ResponseEntity<?> getMyPayslip(
            Authentication authentication,
            @PathVariable Long id) {
        Employee employee = getLoggedInEmployee(authentication);
        ManualPayslip payslip = payslipService.getPayslip(id);

        if (!employee.getEmployeeId().equals(payslip.getEmployeeIdSnapshot())
                || !"ISSUED".equals(payslip.getStatus())) {
            throw new AccessDeniedException("This payslip is not available to your account.");
        }

        return ResponseEntity.ok(response(payslip));
    }

    @GetMapping("/api/employee/payslips/{id}/pdf")
    public ResponseEntity<Resource> downloadMyPdf(
            Authentication authentication,
            @PathVariable Long id) throws IOException {
        Employee employee = getLoggedInEmployee(authentication);
        ManualPayslip payslip = payslipService.getPayslip(id);

        if (!employee.getEmployeeId().equals(payslip.getEmployeeIdSnapshot())
                || !"ISSUED".equals(payslip.getStatus())) {
            throw new AccessDeniedException("This payslip is not available to your account.");
        }

        return pdfResponse(payslip);
    }

    private ResponseEntity<Resource> pdfResponse(ManualPayslip payslip)
            throws IOException {
        if (payslip.getPdfFileName() == null
                || (!"ISSUED".equals(payslip.getStatus())
                && !"VOID".equals(payslip.getStatus()))) {
            throw new IllegalArgumentException("Payslip PDF is not available.");
        }

        Resource resource = pdfService.load(payslip.getPdfFileName());

        String employeeId = payslip.getEmployeeIdSnapshot()
                .replaceAll("[^A-Za-z0-9_-]", "_");

        String month = Month.of(payslip.getSalaryMonth())
                .getDisplayName(java.time.format.TextStyle.FULL,
                        java.util.Locale.ENGLISH);

        String filename = employeeId + "_" + month + "_"
                + payslip.getSalaryYear() + "_Salary_Payslip.pdf";

        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment()
                                .filename(filename)
                                .build().toString())
                .body(resource);
    }

    private ResponseEntity<Map<String, String>> badRequest(
            IllegalArgumentException exception) {
        String message = exception.getMessage() == null
                ? "Invalid payslip request." : exception.getMessage();

        return ResponseEntity.badRequest().body(Map.of("message", message));
    }
}
