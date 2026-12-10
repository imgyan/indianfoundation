package com.attendance.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;

@Entity
@Table(
    name = "payroll_records",
    uniqueConstraints = @UniqueConstraint(
        name = "uk_payroll_record_employee",
        columnNames = {"payroll_run_id", "employee_id_snapshot"}
    ),
    indexes = @Index(
        name = "idx_payroll_record_employee",
        columnList = "employee_id_snapshot"
    )
)
public class PayrollRecord {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "payroll_run_id", nullable = false)
    private PayrollRun payrollRun;

    // Optional relationship: identity snapshots survive employee deletion.
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "employee_id")
    private Employee employee;

    @Column(name = "employee_id_snapshot", nullable = false, length = 100)
    private String employeeIdSnapshot;

    @Column(name = "employee_name_snapshot", nullable = false, length = 150)
    private String employeeNameSnapshot;

    @Column(name = "employee_department_snapshot", length = 150)
    private String employeeDepartmentSnapshot;

    @Column(name = "joining_date_snapshot")
    private LocalDate joiningDateSnapshot;

    @Column(name = "last_working_date_snapshot")
    private LocalDate lastWorkingDateSnapshot;

    @Column(name = "calculation_status", nullable = false, length = 30)
    private String calculationStatus = "CALCULATED";

    @Column(name = "basic_amount", precision = 14, scale = 2)
    private BigDecimal basicAmount;

    @Column(name = "earning_amount", precision = 14, scale = 2)
    private BigDecimal earningAmount;

    @Column(name = "deduction_amount", precision = 14, scale = 2)
    private BigDecimal deductionAmount;

    @Column(name = "gross_amount", precision = 14, scale = 2)
    private BigDecimal grossAmount;

    @Column(name = "unpaid_leave_deduction", precision = 14, scale = 2)
    private BigDecimal unpaidLeaveDeduction;

    // Null until all attendance review issues have been resolved.
    @Column(name = "net_amount", precision = 14, scale = 2)
    private BigDecimal netAmount;

    @Column(name = "scheduled_working_days", precision = 8, scale = 2)
    private BigDecimal scheduledWorkingDays;

    @Column(name = "payable_days", precision = 8, scale = 2)
    private BigDecimal payableDays;

    @Column(name = "review_required", nullable = false)
    private boolean reviewRequired = false;

    @Column(name = "review_reason", length = 2000)
    private String reviewReason;

    @Column(name = "exclusion_reason", length = 500)
    private String exclusionReason;

    // Historical calculation inputs, serialized as JSON by the service.
    @Lob
    @Column(name = "salary_snapshot", columnDefinition = "LONGTEXT")
    private String salarySnapshot;

    @Lob
    @Column(name = "attendance_snapshot", columnDefinition = "LONGTEXT")
    private String attendanceSnapshot;

    @Lob
    @Column(name = "leave_snapshot", columnDefinition = "LONGTEXT")
    private String leaveSnapshot;

    @Column(name = "calculated_at", nullable = false)
    private LocalDateTime calculatedAt;

    @PrePersist
    protected void onCreate() {
        if (calculatedAt == null) {
            calculatedAt = LocalDateTime.now(
                ZoneId.of("Asia/Kolkata")
            );
        }
    }

    public Long getId() { return id; }

    public PayrollRun getPayrollRun() { return payrollRun; }
    public void setPayrollRun(PayrollRun value) { payrollRun = value; }

    public Employee getEmployee() { return employee; }
    public void setEmployee(Employee value) { employee = value; }

    public String getEmployeeIdSnapshot() { return employeeIdSnapshot; }
    public void setEmployeeIdSnapshot(String value) {
        employeeIdSnapshot = value;
    }

    public String getEmployeeNameSnapshot() { return employeeNameSnapshot; }
    public void setEmployeeNameSnapshot(String value) {
        employeeNameSnapshot = value;
    }

    public String getEmployeeDepartmentSnapshot() {
        return employeeDepartmentSnapshot;
    }
    public void setEmployeeDepartmentSnapshot(String value) {
        employeeDepartmentSnapshot = value;
    }

    public LocalDate getJoiningDateSnapshot() { return joiningDateSnapshot; }
    public void setJoiningDateSnapshot(LocalDate value) {
        joiningDateSnapshot = value;
    }

    public LocalDate getLastWorkingDateSnapshot() {
        return lastWorkingDateSnapshot;
    }
    public void setLastWorkingDateSnapshot(LocalDate value) {
        lastWorkingDateSnapshot = value;
    }

    public String getCalculationStatus() { return calculationStatus; }
    public void setCalculationStatus(String value) {
        calculationStatus = value;
    }

    public BigDecimal getBasicAmount() { return basicAmount; }
    public void setBasicAmount(BigDecimal value) { basicAmount = value; }

    public BigDecimal getEarningAmount() { return earningAmount; }
    public void setEarningAmount(BigDecimal value) { earningAmount = value; }

    public BigDecimal getDeductionAmount() { return deductionAmount; }
    public void setDeductionAmount(BigDecimal value) {
        deductionAmount = value;
    }

    public BigDecimal getGrossAmount() { return grossAmount; }
    public void setGrossAmount(BigDecimal value) { grossAmount = value; }

    public BigDecimal getUnpaidLeaveDeduction() {
        return unpaidLeaveDeduction;
    }
    public void setUnpaidLeaveDeduction(BigDecimal value) {
        unpaidLeaveDeduction = value;
    }

    public BigDecimal getNetAmount() { return netAmount; }
    public void setNetAmount(BigDecimal value) { netAmount = value; }

    public BigDecimal getScheduledWorkingDays() {
        return scheduledWorkingDays;
    }
    public void setScheduledWorkingDays(BigDecimal value) {
        scheduledWorkingDays = value;
    }

    public BigDecimal getPayableDays() { return payableDays; }
    public void setPayableDays(BigDecimal value) { payableDays = value; }

    public boolean isReviewRequired() { return reviewRequired; }
    public void setReviewRequired(boolean value) {
        reviewRequired = value;
    }

    public String getReviewReason() { return reviewReason; }
    public void setReviewReason(String value) { reviewReason = value; }

    public String getExclusionReason() { return exclusionReason; }
    public void setExclusionReason(String value) {
        exclusionReason = value;
    }

    public String getSalarySnapshot() { return salarySnapshot; }
    public void setSalarySnapshot(String value) { salarySnapshot = value; }

    public String getAttendanceSnapshot() { return attendanceSnapshot; }
    public void setAttendanceSnapshot(String value) {
        attendanceSnapshot = value;
    }

    public String getLeaveSnapshot() { return leaveSnapshot; }
    public void setLeaveSnapshot(String value) { leaveSnapshot = value; }

    public LocalDateTime getCalculatedAt() { return calculatedAt; }
    public void setCalculatedAt(LocalDateTime value) {
        calculatedAt = value;
    }
}
