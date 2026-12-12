package com.attendance.dto;

import com.attendance.entity.ManualPayslip;

import java.math.BigDecimal;
import java.time.LocalDate;

public record ManualPayslipResponse(
        Long id,
        String payslipNumber,
        String employeeId,
        String employeeName,
        String department,
        String designation,
        Integer salaryMonth,
        Integer salaryYear,
        Integer version,
        String status,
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
        BigDecimal grossSalary,
        BigDecimal totalDeductions,
        BigDecimal netSalary,
        LocalDate issueDate,
        String adminRemarks,
        Long correctsPayslipId
) {
    public static ManualPayslipResponse from(ManualPayslip p) {
        return new ManualPayslipResponse(
                p.getId(),
                p.getPayslipNumber(),
                p.getEmployeeIdSnapshot(),
                p.getEmployeeNameSnapshot(),
                p.getEmployeeDepartmentSnapshot(),
                p.getEmployeeDesignationSnapshot(),
                p.getSalaryMonth(),
                p.getSalaryYear(),
                p.getVersion(),
                p.getStatus(),
                p.getBasicSalary(),
                p.getHra(),
                p.getConveyance(),
                p.getMedicalAllowance(),
                p.getSpecialAllowance(),
                p.getOtherEarnings(),
                p.getProvidentFund(),
                p.getEsi(),
                p.getProfessionalTax(),
                p.getTds(),
                p.getOtherDeductions(),
                p.getGrossSalary(),
                p.getTotalDeductions(),
                p.getNetSalary(),
                p.getIssueDate(),
                p.getAdminRemarks(),
                p.getCorrectsPayslipIdSnapshot()
        );
    }
}
