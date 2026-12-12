package com.attendance.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Entity
@Table(name = "salary_revisions", indexes = {
    @Index(name = "idx_salary_revision_employee", columnList = "employee_id_snapshot"),
    @Index(name = "idx_salary_revision_date", columnList = "effective_from")
})
public class SalaryRevision {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // Plain snapshots: deliberately no Employee or SalaryStructure foreign key.
    @Column(name = "salary_structure_id_snapshot")
    private Long salaryStructureIdSnapshot;

    @Column(name = "employee_database_id_snapshot")
    private Long employeeDatabaseIdSnapshot;

    @Column(name = "employee_id_snapshot", nullable = false, length = 100)
    private String employeeIdSnapshot;

    @Column(name = "employee_name_snapshot", nullable = false, length = 150)
    private String employeeNameSnapshot;

    @Column(name = "employee_department_snapshot", length = 150)
    private String employeeDepartmentSnapshot;

    // Previous earnings
    @Column(name = "previous_basic_salary", nullable = false, precision = 12, scale = 2)
    private BigDecimal previousBasicSalary = BigDecimal.ZERO;

    @Column(name = "previous_hra", nullable = false, precision = 12, scale = 2)
    private BigDecimal previousHra = BigDecimal.ZERO;

    @Column(name = "previous_conveyance", nullable = false, precision = 12, scale = 2)
    private BigDecimal previousConveyance = BigDecimal.ZERO;

    @Column(name = "previous_medical_allowance", nullable = false, precision = 12, scale = 2)
    private BigDecimal previousMedicalAllowance = BigDecimal.ZERO;

    @Column(name = "previous_special_allowance", nullable = false, precision = 12, scale = 2)
    private BigDecimal previousSpecialAllowance = BigDecimal.ZERO;

    @Column(name = "previous_other_earnings", nullable = false, precision = 12, scale = 2)
    private BigDecimal previousOtherEarnings = BigDecimal.ZERO;

    // Previous deductions
    @Column(name = "previous_provident_fund", nullable = false, precision = 12, scale = 2)
    private BigDecimal previousProvidentFund = BigDecimal.ZERO;

    @Column(name = "previous_esi", nullable = false, precision = 12, scale = 2)
    private BigDecimal previousEsi = BigDecimal.ZERO;

    @Column(name = "previous_professional_tax", nullable = false, precision = 12, scale = 2)
    private BigDecimal previousProfessionalTax = BigDecimal.ZERO;

    @Column(name = "previous_tds", nullable = false, precision = 12, scale = 2)
    private BigDecimal previousTds = BigDecimal.ZERO;

    @Column(name = "previous_other_deductions", nullable = false, precision = 12, scale = 2)
    private BigDecimal previousOtherDeductions = BigDecimal.ZERO;

    // Revised earnings
    @Column(name = "revised_basic_salary", nullable = false, precision = 12, scale = 2)
    private BigDecimal revisedBasicSalary = BigDecimal.ZERO;

    @Column(name = "revised_hra", nullable = false, precision = 12, scale = 2)
    private BigDecimal revisedHra = BigDecimal.ZERO;

    @Column(name = "revised_conveyance", nullable = false, precision = 12, scale = 2)
    private BigDecimal revisedConveyance = BigDecimal.ZERO;

    @Column(name = "revised_medical_allowance", nullable = false, precision = 12, scale = 2)
    private BigDecimal revisedMedicalAllowance = BigDecimal.ZERO;

    @Column(name = "revised_special_allowance", nullable = false, precision = 12, scale = 2)
    private BigDecimal revisedSpecialAllowance = BigDecimal.ZERO;

    @Column(name = "revised_other_earnings", nullable = false, precision = 12, scale = 2)
    private BigDecimal revisedOtherEarnings = BigDecimal.ZERO;

    // Revised deductions
    @Column(name = "revised_provident_fund", nullable = false, precision = 12, scale = 2)
    private BigDecimal revisedProvidentFund = BigDecimal.ZERO;

    @Column(name = "revised_esi", nullable = false, precision = 12, scale = 2)
    private BigDecimal revisedEsi = BigDecimal.ZERO;

    @Column(name = "revised_professional_tax", nullable = false, precision = 12, scale = 2)
    private BigDecimal revisedProfessionalTax = BigDecimal.ZERO;

    @Column(name = "revised_tds", nullable = false, precision = 12, scale = 2)
    private BigDecimal revisedTds = BigDecimal.ZERO;

    @Column(name = "revised_other_deductions", nullable = false, precision = 12, scale = 2)
    private BigDecimal revisedOtherDeductions = BigDecimal.ZERO;

    @Column(name = "effective_from", nullable = false)
    private LocalDate effectiveFrom;

    @Column(nullable = false, length = 1000)
    private String reason;

    @Column(name = "changed_by", nullable = false, length = 100)
    private String changedBy;

    @Column(nullable = false)
    private LocalDateTime createdAt;

    @PrePersist
    public void beforeSave() {
        if (createdAt == null) {
            createdAt = LocalDateTime.now(
                java.time.ZoneId.of("Asia/Kolkata")
            );
        }
        if (effectiveFrom == null) {
            effectiveFrom = LocalDate.now(
                java.time.ZoneId.of("Asia/Kolkata")
            );
        }
    }

    public Long getId() { return id; }
    public void setId(Long value) { this.id = value; }

    public Long getSalaryStructureIdSnapshot() { return salaryStructureIdSnapshot; }
    public void setSalaryStructureIdSnapshot(Long value) { this.salaryStructureIdSnapshot = value; }

    public Long getEmployeeDatabaseIdSnapshot() { return employeeDatabaseIdSnapshot; }
    public void setEmployeeDatabaseIdSnapshot(Long value) { this.employeeDatabaseIdSnapshot = value; }

    public String getEmployeeIdSnapshot() { return employeeIdSnapshot; }
    public void setEmployeeIdSnapshot(String value) { this.employeeIdSnapshot = value; }

    public String getEmployeeNameSnapshot() { return employeeNameSnapshot; }
    public void setEmployeeNameSnapshot(String value) { this.employeeNameSnapshot = value; }

    public String getEmployeeDepartmentSnapshot() { return employeeDepartmentSnapshot; }
    public void setEmployeeDepartmentSnapshot(String value) { this.employeeDepartmentSnapshot = value; }

    public BigDecimal getPreviousBasicSalary() { return previousBasicSalary; }
    public void setPreviousBasicSalary(BigDecimal value) { this.previousBasicSalary = value; }

    public BigDecimal getPreviousHra() { return previousHra; }
    public void setPreviousHra(BigDecimal value) { this.previousHra = value; }

    public BigDecimal getPreviousConveyance() { return previousConveyance; }
    public void setPreviousConveyance(BigDecimal value) { this.previousConveyance = value; }

    public BigDecimal getPreviousMedicalAllowance() { return previousMedicalAllowance; }
    public void setPreviousMedicalAllowance(BigDecimal value) { this.previousMedicalAllowance = value; }

    public BigDecimal getPreviousSpecialAllowance() { return previousSpecialAllowance; }
    public void setPreviousSpecialAllowance(BigDecimal value) { this.previousSpecialAllowance = value; }

    public BigDecimal getPreviousOtherEarnings() { return previousOtherEarnings; }
    public void setPreviousOtherEarnings(BigDecimal value) { this.previousOtherEarnings = value; }

    public BigDecimal getPreviousProvidentFund() { return previousProvidentFund; }
    public void setPreviousProvidentFund(BigDecimal value) { this.previousProvidentFund = value; }

    public BigDecimal getPreviousEsi() { return previousEsi; }
    public void setPreviousEsi(BigDecimal value) { this.previousEsi = value; }

    public BigDecimal getPreviousProfessionalTax() { return previousProfessionalTax; }
    public void setPreviousProfessionalTax(BigDecimal value) { this.previousProfessionalTax = value; }

    public BigDecimal getPreviousTds() { return previousTds; }
    public void setPreviousTds(BigDecimal value) { this.previousTds = value; }

    public BigDecimal getPreviousOtherDeductions() { return previousOtherDeductions; }
    public void setPreviousOtherDeductions(BigDecimal value) { this.previousOtherDeductions = value; }

    public BigDecimal getRevisedBasicSalary() { return revisedBasicSalary; }
    public void setRevisedBasicSalary(BigDecimal value) { this.revisedBasicSalary = value; }

    public BigDecimal getRevisedHra() { return revisedHra; }
    public void setRevisedHra(BigDecimal value) { this.revisedHra = value; }

    public BigDecimal getRevisedConveyance() { return revisedConveyance; }
    public void setRevisedConveyance(BigDecimal value) { this.revisedConveyance = value; }

    public BigDecimal getRevisedMedicalAllowance() { return revisedMedicalAllowance; }
    public void setRevisedMedicalAllowance(BigDecimal value) { this.revisedMedicalAllowance = value; }

    public BigDecimal getRevisedSpecialAllowance() { return revisedSpecialAllowance; }
    public void setRevisedSpecialAllowance(BigDecimal value) { this.revisedSpecialAllowance = value; }

    public BigDecimal getRevisedOtherEarnings() { return revisedOtherEarnings; }
    public void setRevisedOtherEarnings(BigDecimal value) { this.revisedOtherEarnings = value; }

    public BigDecimal getRevisedProvidentFund() { return revisedProvidentFund; }
    public void setRevisedProvidentFund(BigDecimal value) { this.revisedProvidentFund = value; }

    public BigDecimal getRevisedEsi() { return revisedEsi; }
    public void setRevisedEsi(BigDecimal value) { this.revisedEsi = value; }

    public BigDecimal getRevisedProfessionalTax() { return revisedProfessionalTax; }
    public void setRevisedProfessionalTax(BigDecimal value) { this.revisedProfessionalTax = value; }

    public BigDecimal getRevisedTds() { return revisedTds; }
    public void setRevisedTds(BigDecimal value) { this.revisedTds = value; }

    public BigDecimal getRevisedOtherDeductions() { return revisedOtherDeductions; }
    public void setRevisedOtherDeductions(BigDecimal value) { this.revisedOtherDeductions = value; }

    public LocalDate getEffectiveFrom() { return effectiveFrom; }
    public void setEffectiveFrom(LocalDate value) { this.effectiveFrom = value; }

    public String getReason() { return reason; }
    public void setReason(String value) { this.reason = value; }

    public String getChangedBy() { return changedBy; }
    public void setChangedBy(String value) { this.changedBy = value; }

    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime value) { this.createdAt = value; }
}
