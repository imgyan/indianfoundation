package com.attendance.dto;

import com.attendance.entity.SalaryRevision;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

public record ManualSalaryRevisionResponse(
        Long id,
        String employeeId,
        String employeeName,
        String department,
        LocalDate effectiveFrom,
        String reason,
        String changedBy,
        LocalDateTime createdAt,
        BigDecimal previousBasicSalary,
        BigDecimal previousHra,
        BigDecimal previousConveyance,
        BigDecimal previousMedicalAllowance,
        BigDecimal previousSpecialAllowance,
        BigDecimal previousOtherEarnings,
        BigDecimal previousProvidentFund,
        BigDecimal previousEsi,
        BigDecimal previousProfessionalTax,
        BigDecimal previousTds,
        BigDecimal previousOtherDeductions,
        BigDecimal revisedBasicSalary,
        BigDecimal revisedHra,
        BigDecimal revisedConveyance,
        BigDecimal revisedMedicalAllowance,
        BigDecimal revisedSpecialAllowance,
        BigDecimal revisedOtherEarnings,
        BigDecimal revisedProvidentFund,
        BigDecimal revisedEsi,
        BigDecimal revisedProfessionalTax,
        BigDecimal revisedTds,
        BigDecimal revisedOtherDeductions
) {
    public static ManualSalaryRevisionResponse from(SalaryRevision r) {
        return new ManualSalaryRevisionResponse(
                r.getId(),
                r.getEmployeeIdSnapshot(),
                r.getEmployeeNameSnapshot(),
                r.getEmployeeDepartmentSnapshot(),
                r.getEffectiveFrom(),
                r.getReason(),
                r.getChangedBy(),
                r.getCreatedAt(),
                r.getPreviousBasicSalary(),
                r.getPreviousHra(),
                r.getPreviousConveyance(),
                r.getPreviousMedicalAllowance(),
                r.getPreviousSpecialAllowance(),
                r.getPreviousOtherEarnings(),
                r.getPreviousProvidentFund(),
                r.getPreviousEsi(),
                r.getPreviousProfessionalTax(),
                r.getPreviousTds(),
                r.getPreviousOtherDeductions(),
                r.getRevisedBasicSalary(),
                r.getRevisedHra(),
                r.getRevisedConveyance(),
                r.getRevisedMedicalAllowance(),
                r.getRevisedSpecialAllowance(),
                r.getRevisedOtherEarnings(),
                r.getRevisedProvidentFund(),
                r.getRevisedEsi(),
                r.getRevisedProfessionalTax(),
                r.getRevisedTds(),
                r.getRevisedOtherDeductions()
        );
    }
}
