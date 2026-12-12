package com.attendance.dto;

import com.attendance.entity.SalaryStructure;

import java.math.BigDecimal;
import java.time.LocalDate;

public record ManualSalaryStructureResponse(
        Long id,
        String employeeId,
        String employeeName,
        String department,
        String designation,
        LocalDate effectiveFrom,
        boolean active,
        boolean scheduled,
        BigDecimal basicSalary,
        BigDecimal hra,
        BigDecimal conveyance,
        BigDecimal medicalAllowance,
        BigDecimal specialAllowance,
        BigDecimal otherEarnings,
        BigDecimal providentFund,
        BigDecimal esi,
        BigDecimal professionalTax,
        BigDecimal tds,
        BigDecimal otherDeductions,
        String adminRemarks
) {
    public static ManualSalaryStructureResponse from(SalaryStructure s) {
        return new ManualSalaryStructureResponse(
                s.getId(),
                s.getEmployeeIdSnapshot(),
                s.getEmployeeNameSnapshot(),
                s.getEmployeeDepartmentSnapshot(),
                s.getEmployeeDesignationSnapshot(),
                s.getEffectiveFrom(),
                s.isActive(),
                s.isScheduled(),
                s.getBasicSalary(),
                s.getHra(),
                s.getConveyance(),
                s.getMedicalAllowance(),
                s.getSpecialAllowance(),
                s.getOtherEarnings(),
                s.getProvidentFund(),
                s.getEsi(),
                s.getProfessionalTax(),
                s.getTds(),
                s.getOtherDeductions(),
                s.getAdminRemarks()
        );
    }
}
