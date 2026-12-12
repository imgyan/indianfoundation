package com.attendance.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Entity
@Table(name = "salary_structures", indexes = {
    @Index(name = "idx_salary_structure_employee", columnList = "employee_id_snapshot"),
    @Index(name = "idx_salary_structure_active", columnList = "active")
})
public class SalaryStructure {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // Identity snapshots only. No Employee foreign key.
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

    @Column(name = "effective_from", nullable = false)
    private LocalDate effectiveFrom;

    @Column(nullable = false)
    private boolean active = true;

    @Column(nullable = false)
    private boolean scheduled = false;

    @Column(name = "admin_remarks", length = 1000)
    private String adminRemarks;

    @Column(name = "created_by", length = 100)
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
        if (createdAt == null) {
            createdAt = now;
        }
        if (effectiveFrom == null) {
            effectiveFrom = LocalDate.now(
                java.time.ZoneId.of("Asia/Kolkata")
            );
        }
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
    }

    @PreUpdate
    public void beforeUpdate() {
        updatedAt = LocalDateTime.now(
            java.time.ZoneId.of("Asia/Kolkata")
        );
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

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

    public LocalDate getEffectiveFrom() { return effectiveFrom; }
    public void setEffectiveFrom(LocalDate value) { this.effectiveFrom = value; }

    public boolean isActive() { return active; }
    public void setActive(boolean value) { this.active = value; }

    public boolean isScheduled() { return scheduled; }
    public void setScheduled(boolean value) { this.scheduled = value; }

    public String getAdminRemarks() { return adminRemarks; }
    public void setAdminRemarks(String value) { this.adminRemarks = value; }

    public String getCreatedBy() { return createdBy; }
    public void setCreatedBy(String value) { this.createdBy = value; }

    public String getUpdatedBy() { return updatedBy; }
    public void setUpdatedBy(String value) { this.updatedBy = value; }

    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime value) { this.createdAt = value; }

    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime value) { this.updatedAt = value; }
}
