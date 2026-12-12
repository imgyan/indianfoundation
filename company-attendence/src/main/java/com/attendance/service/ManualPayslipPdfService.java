package com.attendance.service;

import com.attendance.entity.ManualPayslip;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Service
public class ManualPayslipPdfService {

    private final Path payslipDirectory;

    public ManualPayslipPdfService(
            @Value("${app.payslip.dir:/app/uploads/payslips}") String directory) {
        this.payslipDirectory = Paths.get(directory).toAbsolutePath().normalize();
    }

    public String generate(ManualPayslip payslip) throws IOException {
        Files.createDirectories(payslipDirectory);

        String filename = "payslip-" + UUID.randomUUID() + ".pdf";
        Path destination = payslipDirectory.resolve(filename).normalize();

        if (!destination.startsWith(payslipDirectory)) {
            throw new IOException("Invalid payslip file path.");
        }

        List<String> lines = new ArrayList<>();
        lines.add("INDIAN FOUNDATION");
        lines.add("MONTHLY SALARY PAYSLIP");
        lines.add("");
        lines.add("Payslip Number: " + payslip.getPayslipNumber());
        lines.add("Employee ID: " + safe(payslip.getEmployeeIdSnapshot()));
        lines.add("Employee Name: " + safe(payslip.getEmployeeNameSnapshot()));
        lines.add("Department: " + safe(payslip.getEmployeeDepartmentSnapshot()));
        lines.add("Designation: " + safe(payslip.getEmployeeDesignationSnapshot()));
        lines.add("Salary Period: " + payslip.getSalaryMonth() + "/" + payslip.getSalaryYear());
        lines.add("Version: " + payslip.getVersion());
        lines.add("");
        lines.add("EARNINGS");
        lines.add("Basic Salary: " + money(payslip.getBasicSalary()));
        lines.add("HRA: " + money(payslip.getHra()));
        lines.add("Conveyance: " + money(payslip.getConveyance()));
        lines.add("Medical Allowance: " + money(payslip.getMedicalAllowance()));
        lines.add("Special Allowance: " + money(payslip.getSpecialAllowance()));
        lines.add("Other Earnings: " + money(payslip.getOtherEarnings()));
        lines.add("Gross Salary: " + money(payslip.getGrossSalary()));
        lines.add("");
        lines.add("DEDUCTIONS");
        lines.add("Provident Fund: " + money(payslip.getProvidentFund()));
        lines.add("ESI: " + money(payslip.getEsi()));
        lines.add("Professional Tax: " + money(payslip.getProfessionalTax()));
        lines.add("TDS: " + money(payslip.getTds()));
        lines.add("Other Deductions: " + money(payslip.getOtherDeductions()));
        lines.add("Total Deductions: " + money(payslip.getTotalDeductions()));
        lines.add("");
        lines.add("NET SALARY: " + money(payslip.getNetSalary()));
        lines.add("");
        lines.add("Issue Date: " + (payslip.getIssueDate() == null
                ? "Pending" : payslip.getIssueDate()));
        lines.add("Status: " + safe(payslip.getStatus()));
        lines.add("");
        lines.add("This is a computer-generated payslip.");

        try (PDDocument document = new PDDocument()) {
            PDPage page = new PDPage(PDRectangle.A4);
            document.addPage(page);

            try (PDPageContentStream content =
                         new PDPageContentStream(document, page)) {
                content.beginText();
                content.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 10);
                content.setLeading(16);
                content.newLineAtOffset(55, 790);

                for (String line : lines) {
                    content.showText(safe(line));
                    content.newLine();
                }

                content.endText();
            }

            document.save(destination.toFile());
        } catch (Exception ex) {
            Files.deleteIfExists(destination);
            if (ex instanceof IOException io) {
                throw io;
            }
            throw new IOException("Unable to generate payslip PDF.", ex);
        }

        return filename;
    }

    public void deleteIfTransactionRollsBack(String filename) {
        if (filename == null || !filename.matches("payslip-[a-fA-F0-9-]+\\.pdf")) {
            throw new IllegalArgumentException("Invalid payslip filename.");
        }

        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            throw new IllegalStateException(
                    "Transaction synchronization is not active.");
        }

        TransactionSynchronizationManager.registerSynchronization(
                new TransactionSynchronization() {
                    @Override
                    public void afterCompletion(int status) {
                        if (status == STATUS_COMMITTED) {
                            return;
                        }

                        try {
                            Path file = payslipDirectory.resolve(filename).normalize();
                            if (file.startsWith(payslipDirectory)) {
                                Files.deleteIfExists(file);
                            }
                        } catch (IOException ex) {
                            System.err.println(
                                    "Could not clean up rolled-back payslip PDF: "
                                            + filename);
                        }
                    }
                });
    }

    public Resource load(String filename) throws IOException {
        if (filename == null || !filename.matches("payslip-[a-fA-F0-9-]+\\.pdf")) {
            throw new IOException("Invalid payslip filename.");
        }

        Path file = payslipDirectory.resolve(filename).normalize();

        if (!file.startsWith(payslipDirectory) || !Files.isRegularFile(file)) {
            throw new IOException("Payslip PDF not found.");
        }

        return new UrlResource(file.toUri());
    }

    private String money(BigDecimal amount) {
        return amount == null ? "0.00" : amount.setScale(2).toPlainString();
    }

    private String safe(String value) {
        if (value == null) {
            return "";
        }
        return value.replaceAll("[^\\x20-\\x7E]", "?");
    }
}
