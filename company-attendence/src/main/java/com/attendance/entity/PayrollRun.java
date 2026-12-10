package com.attendance.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;
import java.time.ZoneId;

@Entity
@Table(
    name = "payroll_runs",
    uniqueConstraints = @UniqueConstraint(
        name = "uk_payroll_run_period",
        columnNames = {"payroll_year", "payroll_month"}
    )
)
public class PayrollRun {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "payroll_year", nullable = false)
    private Integer payrollYear;

    @Column(name = "payroll_month", nullable = false)
    private Integer payrollMonth;

    @Column(nullable = false, length = 30)
    private String status = "DRAFT";

    @Column(name = "employee_count", nullable = false)
    private Integer employeeCount = 0;

    @Column(name = "review_required_count", nullable = false)
    private Integer reviewRequiredCount = 0;

    @Column(name = "generated_at", nullable = false)
    private LocalDateTime generatedAt;

    @PrePersist
    protected void onCreate() {
        if (generatedAt == null) {
            generatedAt = LocalDateTime.now(
                ZoneId.of("Asia/Kolkata")
            );
        }
    }

    public Long getId() { return id; }

    public Integer getPayrollYear() { return payrollYear; }
    public void setPayrollYear(Integer value) { payrollYear = value; }

    public Integer getPayrollMonth() { return payrollMonth; }
    public void setPayrollMonth(Integer value) { payrollMonth = value; }

    public String getStatus() { return status; }
    public void setStatus(String value) { status = value; }

    public Integer getEmployeeCount() { return employeeCount; }
    public void setEmployeeCount(Integer value) { employeeCount = value; }

    public Integer getReviewRequiredCount() {
        return reviewRequiredCount;
    }
    public void setReviewRequiredCount(Integer value) {
        reviewRequiredCount = value;
    }

    public LocalDateTime getGeneratedAt() { return generatedAt; }
}
