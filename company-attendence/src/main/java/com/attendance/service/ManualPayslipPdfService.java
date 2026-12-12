package com.attendance.service;

import com.attendance.entity.ManualPayslip;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.apache.pdfbox.pdmodel.graphics.image.LosslessFactory;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.UUID;

@Service
public class ManualPayslipPdfService {

    private static final Color NAVY = new Color(25, 48, 82);
    private static final Color BLUE = new Color(39, 91, 145);
    private static final Color LIGHT = new Color(241, 245, 250);
    private static final Color BORDER = new Color(215, 223, 233);
    private static final Color MUTED = new Color(100, 112, 128);
    private static final Color GREEN = new Color(25, 115, 78);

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

        try (PDDocument document = new PDDocument()) {
            PDPage page = new PDPage(PDRectangle.A4);
            document.addPage(page);

            PDType1Font regular = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
            PDType1Font bold = new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD);

            try (PDPageContentStream cs = new PDPageContentStream(document, page)) {
                float pageWidth = page.getMediaBox().getWidth();
                float left = 42;
                float right = pageWidth - 42;
                float width = right - left;

                // Header
                fillRect(cs, 0, 755, pageWidth, 87, NAVY);
                drawLogo(document, cs, 46, 770, 66, 66);

                text(cs, bold, 19, 126, 809, Color.WHITE, "INDIAN FOUNDATION");
                text(cs, regular, 8, 127, 791, new Color(220, 230, 242),
                        "MONTHLY SALARY STATEMENT");
                text(cs, bold, 10, 126, 773, Color.WHITE,
                        "OFFICIAL EMPLOYEE PAYSLIP");

                text(cs, bold, 16, left, 724, NAVY, "SALARY PAYSLIP");
                text(cs, regular, 9, left, 707, MUTED,
                        "Monthly compensation statement");

                String status = safe(payslip.getStatus()).toUpperCase();
                Color statusColor = "ISSUED".equals(status) ? GREEN : BLUE;
                fillRect(cs, right - 82, 714, 82, 23, statusColor);
                centeredText(cs, bold, 9, right - 82, 721, 82, Color.WHITE,
                        status.isBlank() ? "DRAFT" : status);

                // Payslip metadata
                fillRect(cs, left, 665, width, 29, LIGHT);
                text(cs, bold, 8, left + 11, 683, NAVY, "PAYSLIP NUMBER");
                text(cs, regular, 9, left + 11, 671, Color.DARK_GRAY,
                        safe(payslip.getPayslipNumber()));
                text(cs, bold, 8, left + 290, 683, NAVY, "SALARY PERIOD");
                text(cs, regular, 9, left + 290, 671, Color.DARK_GRAY,
                        monthYear(payslip));

                // Employee details
                sectionTitle(cs, bold, left, 642, "EMPLOYEE INFORMATION");
                float infoY = 565;
                fillRect(cs, left, infoY, width, 64, LIGHT);
                strokeRect(cs, left, infoY, width, 64, BORDER);

                infoField(cs, bold, regular, left + 12, 611, "EMPLOYEE NAME",
                        payslip.getEmployeeNameSnapshot());
                infoField(cs, bold, regular, left + 205, 611, "EMPLOYEE ID",
                        payslip.getEmployeeIdSnapshot());
                infoField(cs, bold, regular, left + 390, 611, "VERSION",
                        String.valueOf(payslip.getVersion() == null ? 1 : payslip.getVersion()));

                infoField(cs, bold, regular, left + 12, 581, "DEPARTMENT",
                        payslip.getEmployeeDepartmentSnapshot());
                infoField(cs, bold, regular, left + 205, 581, "DESIGNATION",
                        payslip.getEmployeeDesignationSnapshot());
                infoField(cs, bold, regular, left + 390, 581, "JOINING DATE",
                        payslip.getJoiningDateSnapshot() == null
                                ? "Not available" : payslip.getJoiningDateSnapshot().toString());

                // Earnings and deductions columns
                float gap = 14;
                float colWidth = (width - gap) / 2;
                float col1 = left;
                float col2 = left + colWidth + gap;
                float tableTop = 535;

                sectionTitle(cs, bold, col1, tableTop, "EARNINGS");
                sectionTitle(cs, bold, col2, tableTop, "DEDUCTIONS");

                tableHeader(cs, col1, 509, colWidth, "DESCRIPTION", "AMOUNT (INR)", bold);
                tableHeader(cs, col2, 509, colWidth, "DESCRIPTION", "AMOUNT (INR)", bold);

                String[] earningNames = {
                        "Basic Salary", "House Rent Allowance", "Conveyance",
                        "Medical Allowance", "Special Allowance", "Other Earnings"
                };
                BigDecimal[] earningValues = {
                        payslip.getBasicSalary(), payslip.getHra(), payslip.getConveyance(),
                        payslip.getMedicalAllowance(), payslip.getSpecialAllowance(),
                        payslip.getOtherEarnings()
                };

                String[] deductionNames = {
                        "Provident Fund", "ESI", "Professional Tax", "TDS",
                        "Other Deductions", "-"
                };
                BigDecimal[] deductionValues = {
                        payslip.getProvidentFund(), payslip.getEsi(),
                        payslip.getProfessionalTax(), payslip.getTds(),
                        payslip.getOtherDeductions(), null
                };

                float rowY = 487;
                for (int i = 0; i < 6; i++) {
                    tableRow(cs, regular, col1, rowY, colWidth,
                            earningNames[i], money(earningValues[i]), i % 2 == 0);
                    tableRow(cs, regular, col2, rowY, colWidth,
                            deductionNames[i],
                            deductionValues[i] == null ? "-" : money(deductionValues[i]),
                            i % 2 == 0);
                    rowY -= 25;
                }

                tableTotal(cs, bold, col1, 337, colWidth,
                        "GROSS EARNINGS", money(payslip.getGrossSalary()));
                tableTotal(cs, bold, col2, 337, colWidth,
                        "TOTAL DEDUCTIONS", money(payslip.getTotalDeductions()));

                // Net salary highlight
                fillRect(cs, left, 276, width, 46, NAVY);
                text(cs, bold, 10, left + 15, 303, Color.WHITE, "NET SALARY PAYABLE");
                text(cs, regular, 8, left + 15, 289, new Color(220, 230, 242),
                        "Final net amount for this salary period");
                rightText(cs, bold, 19, right - 15, 292, Color.WHITE,
                        "INR " + money(payslip.getNetSalary()));

                // Issue information
                sectionTitle(cs, bold, left, 251, "ISSUE DETAILS");
                text(cs, bold, 8, left, 228, MUTED, "ISSUE DATE");
                text(cs, regular, 9, left, 213, Color.DARK_GRAY,
                        payslip.getIssueDate() == null ? "Pending" : payslip.getIssueDate().toString());

                text(cs, bold, 8, left + 205, 228, MUTED, "DOCUMENT STATUS");
                text(cs, regular, 9, left + 205, 213, Color.DARK_GRAY,
                        status.isBlank() ? "DRAFT" : status);

                text(cs, bold, 8, left + 390, 228, MUTED, "VERSION");
                text(cs, regular, 9, left + 390, 213, Color.DARK_GRAY,
                        String.valueOf(payslip.getVersion() == null ? 1 : payslip.getVersion()));

                // Footer
                line(cs, left, 190, right, 190, BORDER);
                centeredText(cs, bold, 9, left, 170, width, NAVY,
                        "INDIAN FOUNDATION");
                centeredText(cs, regular, 8, left, 155, width, MUTED,
                        "This is a computer-generated payslip.");
                centeredText(cs, regular, 7, left, 140, width, MUTED,
                        "Please contact the administration team for any clarification.");

                // Bottom accent
                fillRect(cs, 0, 0, pageWidth, 7, NAVY);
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

    private void drawLogo(PDDocument document, PDPageContentStream cs,
                          float x, float y, float maxWidth, float maxHeight)
            throws IOException {
        ClassPathResource resource =
                new ClassPathResource("static/icons/indian-foundation-logo.png");
        if (!resource.exists()) {
            return;
        }

        BufferedImage image;
        try (var input = resource.getInputStream()) {
            image = ImageIO.read(input);
        }
        if (image == null) {
            return;
        }

        PDImageXObject logo = LosslessFactory.createFromImage(document, image);
        float scale = Math.min(maxWidth / logo.getWidth(), maxHeight / logo.getHeight());
        float drawWidth = logo.getWidth() * scale;
        float drawHeight = logo.getHeight() * scale;
        cs.drawImage(logo, x + (maxWidth - drawWidth) / 2,
                y + (maxHeight - drawHeight) / 2, drawWidth, drawHeight);
    }

    private void infoField(PDPageContentStream cs, PDType1Font bold,
                           PDType1Font regular, float x, float y,
                           String label, String value) throws IOException {
        text(cs, bold, 7, x, y, MUTED, label);
        text(cs, regular, 9, x, y - 13, Color.DARK_GRAY, safe(value));
    }

    private void sectionTitle(PDPageContentStream cs, PDType1Font bold,
                              float x, float y, String title) throws IOException {
        text(cs, bold, 10, x, y, NAVY, title);
        fillRect(cs, x, y - 7, 34, 2, BLUE);
    }

    private void tableHeader(PDPageContentStream cs, float x, float y,
                             float width, String first, String second,
                             PDType1Font bold) throws IOException {
        fillRect(cs, x, y - 5, width, 22, NAVY);
        text(cs, bold, 7, x + 7, y + 3, Color.WHITE, first);
        rightText(cs, bold, 7, x + width - 7, y + 3, Color.WHITE, second);
    }

    private void tableRow(PDPageContentStream cs, PDType1Font regular,
                          float x, float y, float width,
                          String label, String amount, boolean shaded)
            throws IOException {
        if (shaded) {
            fillRect(cs, x, y - 8, width, 24, new Color(248, 250, 253));
        }
        text(cs, regular, 8, x + 7, y, Color.DARK_GRAY, label);
        rightText(cs, regular, 8, x + width - 7, y, Color.DARK_GRAY, amount);
        line(cs, x, y - 9, x + width, y - 9, BORDER);
    }

    private void tableTotal(PDPageContentStream cs, PDType1Font bold,
                            float x, float y, float width,
                            String label, String amount) throws IOException {
        fillRect(cs, x, y - 8, width, 25, LIGHT);
        text(cs, bold, 8, x + 7, y, NAVY, label);
        rightText(cs, bold, 8, x + width - 7, y, NAVY, amount);
    }

    private void text(PDPageContentStream cs, PDType1Font font, float size,
                      float x, float y, Color color, String value) throws IOException {
        cs.beginText();
        cs.setFont(font, size);
        cs.setNonStrokingColor(color);
        cs.newLineAtOffset(x, y);
        cs.showText(safe(value));
        cs.endText();
    }

    private void rightText(PDPageContentStream cs, PDType1Font font, float size,
                           float rightX, float y, Color color, String value)
            throws IOException {
        String safeValue = safe(value);
        float textWidth = font.getStringWidth(safeValue) / 1000 * size;
        text(cs, font, size, rightX - textWidth, y, color, safeValue);
    }

    private void centeredText(PDPageContentStream cs, PDType1Font font, float size,
                              float x, float y, float width, Color color, String value)
            throws IOException {
        String safeValue = safe(value);
        float textWidth = font.getStringWidth(safeValue) / 1000 * size;
        text(cs, font, size, x + (width - textWidth) / 2, y, color, safeValue);
    }

    private void fillRect(PDPageContentStream cs, float x, float y,
                          float width, float height, Color color) throws IOException {
        cs.setNonStrokingColor(color);
        cs.addRect(x, y, width, height);
        cs.fill();
    }

    private void strokeRect(PDPageContentStream cs, float x, float y,
                            float width, float height, Color color) throws IOException {
        cs.setStrokingColor(color);
        cs.addRect(x, y, width, height);
        cs.stroke();
    }

    private void line(PDPageContentStream cs, float x1, float y1,
                      float x2, float y2, Color color) throws IOException {
        cs.setStrokingColor(color);
        cs.moveTo(x1, y1);
        cs.lineTo(x2, y2);
        cs.stroke();
    }

    private String monthYear(ManualPayslip payslip) {
        if (payslip.getSalaryMonth() == null || payslip.getSalaryYear() == null) {
            return "Not available";
        }
        return String.format("%02d/%d", payslip.getSalaryMonth(), payslip.getSalaryYear());
    }

    private String money(BigDecimal amount) {
        return amount == null ? "0.00" : amount.setScale(2, java.math.RoundingMode.HALF_UP)
                .toPlainString();
    }

    private String safe(String value) {
        if (value == null) {
            return "";
        }
        return value.replaceAll("[^\\x20-\\x7E]", "?");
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
}
