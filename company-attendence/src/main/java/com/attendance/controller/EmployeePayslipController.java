package com.attendance.controller;

import com.attendance.entity.Employee;
import com.attendance.entity.PayrollRecord;
import com.attendance.entity.PayrollRun;
import com.attendance.repository.EmployeeRepository;
import com.attendance.repository.PayrollRecordRepository;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;

import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.Month;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

@RestController
@RequestMapping("/api/employee/payslips")
public class EmployeePayslipController {

    private final EmployeeRepository employeeRepository;
    private final PayrollRecordRepository payrollRecordRepository;

    public EmployeePayslipController(
            EmployeeRepository employeeRepository,
            PayrollRecordRepository payrollRecordRepository) {
        this.employeeRepository = employeeRepository;
        this.payrollRecordRepository = payrollRecordRepository;
    }

    public record PayslipSummary(
            Long id,
            int year,
            int month,
            String period,
            String employeeName,
            String employeeId,
            BigDecimal grossAmount,
            BigDecimal netAmount) {}

    @GetMapping
    @Transactional(readOnly = true)
    public ResponseEntity<?> listMyPayslips(Authentication authentication) {
        Employee employee = currentEmployee(authentication);
        if (employee == null) {
            return ResponseEntity.status(403).build();
        }

        List<PayslipSummary> payslips = payrollRecordRepository
                .findByEmployee_Id(employee.getId())
                .stream()
                .filter(this::isApprovedAndFinal)
                .sorted(Comparator
                        .comparing((PayrollRecord r) ->
                                r.getPayrollRun().getPayrollYear())
                        .thenComparing(r ->
                                r.getPayrollRun().getPayrollMonth())
                        .reversed())
                .map(record -> {
                    PayrollRun run = record.getPayrollRun();
                    int year = run.getPayrollYear();
                    int month = run.getPayrollMonth();
                    return new PayslipSummary(
                            record.getId(),
                            year,
                            month,
                            Month.of(month).getDisplayName(
                                    java.time.format.TextStyle.FULL,
                                    Locale.ENGLISH) + " " + year,
                            record.getEmployeeNameSnapshot(),
                            record.getEmployeeIdSnapshot(),
                            record.getGrossAmount(),
                            record.getNetAmount());
                })
                .toList();

        return ResponseEntity.ok(payslips);
    }

    @GetMapping("/{recordId}/pdf")
    @Transactional(readOnly = true)
    public ResponseEntity<byte[]> downloadMyPayslip(
            @PathVariable Long recordId,
            Authentication authentication) {

        Employee employee = currentEmployee(authentication);
        if (employee == null) {
            return ResponseEntity.status(403).build();
        }

        PayrollRecord record = payrollRecordRepository
                .findByEmployee_Id(employee.getId())
                .stream()
                .filter(item -> item.getId().equals(recordId))
                .filter(this::isApprovedAndFinal)
                .findFirst()
                .orElse(null);

        // Return 404 for records that do not belong to this employee
        // or are not yet approved, avoiding information disclosure.
        if (record == null) {
            return ResponseEntity.notFound().build();
        }

        try {
            byte[] pdf = createPdf(record);
            PayrollRun run = record.getPayrollRun();
            String filename = String.format(
                    Locale.ROOT,
                    "Payslip-%04d-%02d.pdf",
                    run.getPayrollYear(),
                    run.getPayrollMonth());

            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_PDF);
            headers.setContentLength(pdf.length);
            headers.setContentDisposition(
                    ContentDisposition.attachment()
                            .filename(filename)
                            .build());

            return ResponseEntity.ok().headers(headers).body(pdf);
        } catch (IOException exception) {
            return ResponseEntity.internalServerError().build();
        }
    }

    private Employee currentEmployee(Authentication authentication) {
        if (authentication == null || !authentication.isAuthenticated()) {
            return null;
        }

        boolean employeeRole = authentication.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .anyMatch("ROLE_EMPLOYEE"::equals);

        if (!employeeRole) {
            return null;
        }

        String login = authentication.getName();
        if (login == null || login.isBlank()) {
            return null;
        }

        return employeeRepository
                .findByEmployeeIdOrUsername(login, login)
                .filter(Employee::isActive)
                .filter(employee ->
                        "EMPLOYEE".equalsIgnoreCase(employee.getRole()))
                .orElse(null);
    }

    private boolean isApprovedAndFinal(PayrollRecord record) {
        PayrollRun run = record.getPayrollRun();
        return run != null
                && "APPROVED".equalsIgnoreCase(run.getStatus())
                && !record.isReviewRequired()
                && record.getNetAmount() != null
                && !"EXCLUDED".equalsIgnoreCase(record.getCalculationStatus());
    }

    private byte[] createPdf(PayrollRecord record) throws IOException {
        PayrollRun run = record.getPayrollRun();

        try (PDDocument document = new PDDocument();
             ByteArrayOutputStream output = new ByteArrayOutputStream()) {

            PDPage page = new PDPage();
            document.addPage(page);

            PDType1Font regular =
                    new PDType1Font(Standard14Fonts.FontName.HELVETICA);
            PDType1Font bold =
                    new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD);

            try (PDPageContentStream stream =
                         new PDPageContentStream(document, page)) {
                float y = 750;

                y = writeLine(stream, bold, 19, 55, y,
                        "EMPLOYEE SALARY PAYSLIP");
                y -= 12;
                y = writeLine(stream, regular, 11, 55, y,
                        "Payroll period: " + Month.of(run.getPayrollMonth())
                                .getDisplayName(
                                        java.time.format.TextStyle.FULL,
                                        Locale.ENGLISH)
                                + " " + run.getPayrollYear());
                y -= 20;

                y = writeLine(stream, bold, 12, 55, y,
                        "EMPLOYEE DETAILS");
                y = writeLine(stream, regular, 11, 55, y,
                        "Name: " + safe(record.getEmployeeNameSnapshot()));
                y = writeLine(stream, regular, 11, 55, y,
                        "Employee ID: " + safe(record.getEmployeeIdSnapshot()));
                y = writeLine(stream, regular, 11, 55, y,
                        "Department: " + safe(record.getEmployeeDepartmentSnapshot()));
                y -= 18;

                y = writeLine(stream, bold, 12, 55, y,
                        "SALARY BREAKDOWN");
                y = writeLine(stream, regular, 11, 55, y,
                        "Basic salary: " + money(record.getBasicAmount()));
                y = writeLine(stream, regular, 11, 55, y,
                        "Other earnings: " + money(record.getEarningAmount()));
                y = writeLine(stream, regular, 11, 55, y,
                        "Gross salary: " + money(record.getGrossAmount()));
                y -= 8;
                y = writeLine(stream, regular, 11, 55, y,
                        "Salary component deductions: "
                                + money(record.getDeductionAmount()));
                y = writeLine(stream, regular, 11, 55, y,
                        "Unpaid leave deduction: "
                                + money(record.getUnpaidLeaveDeduction()));
                y -= 8;
                y = writeLine(stream, bold, 14, 55, y,
                        "NET SALARY: " + money(record.getNetAmount()));
                y -= 30;

                writeLine(stream, regular, 9, 55, y,
                        "This payslip is generated from the approved payroll record.");
                writeLine(stream, regular, 9, 55, y - 14,
                        "Payment status is not represented by payroll approval.");
            }

            document.save(output);
            return output.toByteArray();
        }
    }

    private float writeLine(
            PDPageContentStream stream,
            PDType1Font font,
            int size,
            float x,
            float y,
            String value) throws IOException {

        stream.beginText();
        stream.setFont(font, size);
        stream.newLineAtOffset(x, y);
        stream.showText(toPdfText(value));
        stream.endText();
        return y - size - 9;
    }

    private String money(BigDecimal value) {
        return "INR " + (value == null ? "0.00" :
                value.setScale(2, java.math.RoundingMode.HALF_UP).toPlainString());
    }

    private String safe(String value) {
        return value == null || value.isBlank() ? "-" : value;
    }

    // Standard PDF fonts do not contain every Unicode glyph.
    private String toPdfText(String value) {
        return value.replaceAll("[^\\x20-\\x7E]", "?");
    }
}
