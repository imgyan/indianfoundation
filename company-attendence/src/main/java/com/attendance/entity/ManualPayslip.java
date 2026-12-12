package com.attendance.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Entity
@Table(name = "manual_payslips", indexes = {
    @Index(name = "idx_manual_payslip_employee", columnList = "employee_id_snapshot"),
    @Index(name = "idx_manual_payslip_period", columnList = "salary_year,salary_month"),
    @Index(name = "idx_manual_payslip_status", columnList = "status")
})
public class ManualPayslip {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // Employee identity snapshots only. No Employee foreign key.
    @Column(name = "employee_database_id_snapshot")
    private Long employeeDatabaseIdSnapshot;

    @Column(name = "employee_id_snapshot", nullable = false, length = 100)
    private String employeeIdSnapshot;

    @Column(name = "employee_name_snapshot", nullable = false, length = 150)
    private String employeeNameSnapshot;

    @Column(name = "employee_department_snapshot", length = 150)
    private String employeeDepartmentSnapshot;

    @Column(name = "employee_designation_snapshot", length = 150)
    private String employeeDesignationSnapshot;

    @Column(name = "joining_date_snapshot")
    private LocalDate joiningDateSnapshot;

    @Column(name = "salary_structure_id_snapshot")
    private Long salaryStructureIdSnapshot;

    // Payslip period
    @Column(name = "salary_month", nullable = false)
    private Integer salaryMonth;

    @Column(name = "salary_year", nullable = false)
    private Integer salaryYear;

    @Column(name = "payslip_number", nullable = false, unique = true, length = 100)
    private String payslipNumber;

    // Earnings
    @Column(name = "basic_salary", nullable = false, precision = 12, scale = 2)
    private BigDecimal basicSalary = BigDecimal.ZERO;

    @Column(name = "hra", nullable = false, precision = 12, scale = 2)
    private BigDecimal hra = BigDecimal.ZERO;

    @Column(name = "conveyance", nullable = false, precision = 12, scale = 2)
    private BigDecimal conveyance = BigDecimal.ZERO;

    @Column(name = "medical_allowance", nullable = false, precision = 12, scale = 2)
    private BigDecimal medicalAllowance = BigDecimal.ZERO;

    @Column(name = "special_allowance", nullable = false, precision = 12, scale = 2)
    private BigDecimal specialAllowance = BigDecimal.ZERO;

    @Column(name = "other_earnings", nullable = false, precision = 12, scale = 2)
    private BigDecimal otherEarnings = BigDecimal.ZERO;

    // Deductions
    @Column(name = "provident_fund", nullable = false, precision = 12, scale = 2)
    private BigDecimal providentFund = BigDecimal.ZERO;

    @Column(name = "esi", nullable = false, precision = 12, scale = 2)
    private BigDecimal esi = BigDecimal.ZERO;

    @Column(name = "professional_tax", nullable = false, precision = 12, scale = 2)
    private BigDecimal professionalTax = BigDecimal.ZERO;

    @Column(name = "tds", nullable = false, precision = 12, scale = 2)
    private BigDecimal tds = BigDecimal.ZERO;

    @Column(name = "other_deductions", nullable = false, precision = 12, scale = 2)
    private BigDecimal otherDeductions = BigDecimal.ZERO;

    @Column(name = "gross_salary", nullable = false, precision = 12, scale = 2)
    private BigDecimal grossSalary = BigDecimal.ZERO;

    @Column(name = "total_deductions", nullable = false, precision = 12, scale = 2)
    private BigDecimal totalDeductions = BigDecimal.ZERO;

    @Column(name = "net_salary", nullable = false, precision = 12, scale = 2)
    private BigDecimal netSalary = BigDecimal.ZERO;

    // DRAFT, ISSUED, VOID
    @Column(nullable = false, length = 20)
    private String status = "DRAFT";

    @Column(nullable = false)
    private Integer version = 1;

    // Plain ID references, not database foreign keys.
    @Column(name = "corrects_payslip_id_snapshot")
    private Long correctsPayslipIdSnapshot;

    @Column(name = "corrected_by_payslip_id_snapshot")
    private Long correctedByPayslipIdSnapshot;

    @Column(name = "issue_date")
    private LocalDate issueDate;

    @Column(name = "issued_at")
    private LocalDateTime issuedAt;

    @Column(name = "issued_by", length = 100)
    private String issuedBy;

    @Column(name = "voided_at")
    private LocalDateTime voidedAt;

    @Column(name = "voided_by", length = 100)
    private String voidedBy;

    @Column(name = "void_reason", length = 1000)
    private String voidReason;

    @Column(name = "admin_remarks", length = 2000)
    private String adminRemarks;

    // Private storage filename only; never a public URL.
    @Column(name = "pdf_file_name", unique = true, length = 255)
    private String pdfFileName;

    @Column(name = "pdf_generated_at")
    private LocalDateTime pdfGeneratedAt;

    @Column(name = "created_by", nullable = false, length = 100)
    private String createdBy;

    @Column(name = "updated_by", length = 100)
    private String updatedBy;

    @Column(nullable = false)
    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;

    @PrePersist
    public void beforeSave() {
        LocalDateTime now = LocalDateTime.now(
            java.time.ZoneId.of("Asia/Kolkata")
        );
        if (createdAt == null) createdAt = now;
        if (status == null) status = "DRAFT";
        if (version == null) version = 1;

        if (basicSalary == null) basicSalary = BigDecimal.ZERO;
        if (hra == null) hra = BigDecimal.ZERO;
        if (conveyance == null) conveyance = BigDecimal.ZERO;
        if (medicalAllowance == null) medicalAllowance = BigDecimal.ZERO;
        if (specialAllowance == null) specialAllowance = BigDecimal.ZERO;
        if (otherEarnings == null) otherEarnings = BigDecimal.ZERO;

        if (providentFund == null) providentFund = BigDecimal.ZERO;
        if (esi == null) esi = BigDecimal.ZERO;
        if (professionalTax == null) professionalTax = BigDecimal.ZERO;
        if (tds == null) tds = BigDecimal.ZERO;
        if (otherDeductions == null) otherDeductions = BigDecimal.ZERO;

        if (grossSalary == null) grossSalary = BigDecimal.ZERO;
        if (totalDeductions == null) totalDeductions = BigDecimal.ZERO;
        if (netSalary == null) netSalary = BigDecimal.ZERO;
    }

    @PreUpdate
    public void beforeUpdate() {
        updatedAt = LocalDateTime.now(
            java.time.ZoneId.of("Asia/Kolkata")
        );
    }

    public Long getId() { return id; }
    public void setId(Long value) { this.id = value; }

    public Long getEmployeeDatabaseIdSnapshot() { return employeeDatabaseIdSnapshot; }
    public void setEmployeeDatabaseIdSnapshot(Long value) { this.employeeDatabaseIdSnapshot = value; }

    public String getEmployeeIdSnapshot() { return employeeIdSnapshot; }
    public void setEmployeeIdSnapshot(String value) { this.employeeIdSnapshot = value; }

    public String getEmployeeNameSnapshot() { return employeeNameSnapshot; }
    public void setEmployeeNameSnapshot(String value) { this.employeeNameSnapshot = value; }

    public String getEmployeeDepartmentSnapshot() { return employeeDepartmentSnapshot; }
    public void setEmployeeDepartmentSnapshot(String value) { this.employeeDepartmentSnapshot = value; }

    public String getEmployeeDesignationSnapshot() { return employeeDesignationSnapshot; }
    public void setEmployeeDesignationSnapshot(String value) { this.employeeDesignationSnapshot = value; }

    public LocalDate getJoiningDateSnapshot() { return joiningDateSnapshot; }
    public void setJoiningDateSnapshot(LocalDate value) { this.joiningDateSnapshot = value; }

    public Long getSalaryStructureIdSnapshot() { return salaryStructureIdSnapshot; }
    public void setSalaryStructureIdSnapshot(Long value) { this.salaryStructureIdSnapshot = value; }

    public Integer getSalaryMonth() { return salaryMonth; }
    public void setSalaryMonth(Integer value) { this.salaryMonth = value; }

    public Integer getSalaryYear() { return salaryYear; }
    public void setSalaryYear(Integer value) { this.salaryYear = value; }

    public String getPayslipNumber() { return payslipNumber; }
    public void setPayslipNumber(String value) { this.payslipNumber = value; }

    public BigDecimal getBasicSalary() { return basicSalary; }
    public void setBasicSalary(BigDecimal value) { this.basicSalary = value; }

    public BigDecimal getHra() { return hra; }
    public void setHra(BigDecimal value) { this.hra = value; }

    public BigDecimal getConveyance() { return conveyance; }
    public void setConveyance(BigDecimal value) { this.conveyance = value; }

    public BigDecimal getMedicalAllowance() { return medicalAllowance; }
    public void setMedicalAllowance(BigDecimal value) { this.medicalAllowance = value; }

    public BigDecimal getSpecialAllowance() { return specialAllowance; }
    public void setSpecialAllowance(BigDecimal value) { this.specialAllowance = value; }

    public BigDecimal getOtherEarnings() { return otherEarnings; }
    public void setOtherEarnings(BigDecimal value) { this.otherEarnings = value; }

    public BigDecimal getProvidentFund() { return providentFund; }
    public void setProvidentFund(BigDecimal value) { this.providentFund = value; }

    public BigDecimal getEsi() { return esi; }
    public void setEsi(BigDecimal value) { this.esi = value; }

    public BigDecimal getProfessionalTax() { return professionalTax; }
    public void setProfessionalTax(BigDecimal value) { this.professionalTax = value; }

    public BigDecimal getTds() { return tds; }
    public void setTds(BigDecimal value) { this.tds = value; }

    public BigDecimal getOtherDeductions() { return otherDeductions; }
    public void setOtherDeductions(BigDecimal value) { this.otherDeductions = value; }

    public BigDecimal getGrossSalary() { return grossSalary; }
    public void setGrossSalary(BigDecimal value) { this.grossSalary = value; }

    public BigDecimal getTotalDeductions() { return totalDeductions; }
    public void setTotalDeductions(BigDecimal value) { this.totalDeductions = value; }

    public BigDecimal getNetSalary() { return netSalary; }
    public void setNetSalary(BigDecimal value) { this.netSalary = value; }

    public String getStatus() { return status; }
    public void setStatus(String value) { this.status = value; }

    public Integer getVersion() { return version; }
    public void setVersion(Integer value) { this.version = value; }

    public Long getCorrectsPayslipIdSnapshot() { return correctsPayslipIdSnapshot; }
    public void setCorrectsPayslipIdSnapshot(Long value) { this.correctsPayslipIdSnapshot = value; }

    public Long getCorrectedByPayslipIdSnapshot() { return correctedByPayslipIdSnapshot; }
    public void setCorrectedByPayslipIdSnapshot(Long value) { this.correctedByPayslipIdSnapshot = value; }

    public LocalDate getIssueDate() { return issueDate; }
    public void setIssueDate(LocalDate value) { this.issueDate = value; }

    public LocalDateTime getIssuedAt() { return issuedAt; }
    public void setIssuedAt(LocalDateTime value) { this.issuedAt = value; }

    public String getIssuedBy() { return issuedBy; }
    public void setIssuedBy(String value) { this.issuedBy = value; }

    public LocalDateTime getVoidedAt() { return voidedAt; }
    public void setVoidedAt(LocalDateTime value) { this.voidedAt = value; }

    public String getVoidedBy() { return voidedBy; }
    public void setVoidedBy(String value) { this.voidedBy = value; }

    public String getVoidReason() { return voidReason; }
    public void setVoidReason(String value) { this.voidReason = value; }

    public String getAdminRemarks() { return adminRemarks; }
    public void setAdminRemarks(String value) { this.adminRemarks = value; }

    public String getPdfFileName() { return pdfFileName; }
    public void setPdfFileName(String value) { this.pdfFileName = value; }

    public LocalDateTime getPdfGeneratedAt() { return pdfGeneratedAt; }
    public void setPdfGeneratedAt(LocalDateTime value) { this.pdfGeneratedAt = value; }

    public String getCreatedBy() { return createdBy; }
    public void setCreatedBy(String value) { this.createdBy = value; }

    public String getUpdatedBy() { return updatedBy; }
    public void setUpdatedBy(String value) { this.updatedBy = value; }

    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime value) { this.createdAt = value; }

    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime value) { this.updatedAt = value; }
}
