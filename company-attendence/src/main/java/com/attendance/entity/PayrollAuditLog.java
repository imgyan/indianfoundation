package com.attendance.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;
import java.time.ZoneId;

@Entity
@Table(
    name = "payroll_audit_logs",
    indexes = {
        @Index(
            name = "idx_payroll_audit_run",
            columnList = "payroll_run_id, created_at"
        )
    }
)
public class PayrollAuditLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "payroll_run_id", nullable = false)
    private PayrollRun payrollRun;

    @Column(name = "actor_employee_id", nullable = false, length = 100)
    private String actorEmployeeId;

    @Column(name = "actor_name", nullable = false, length = 150)
    private String actorName;

    @Column(nullable = false, length = 40)
    private String action;

    @Column(nullable = false, length = 2000)
    private String reason;

    @Column(name = "previous_status", length = 30)
    private String previousStatus;

    @Column(name = "new_status", length = 30)
    private String newStatus;

    @Lob
    @Column(name = "details")
    private String details;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @PrePersist
    protected void onCreate() {
        if (createdAt == null) {
            createdAt = LocalDateTime.now(
                ZoneId.of("Asia/Kolkata")
            );
        }
    }

    public Long getId() { return id; }

    public PayrollRun getPayrollRun() { return payrollRun; }
    public void setPayrollRun(PayrollRun value) {
        payrollRun = value;
    }

    public String getActorEmployeeId() { return actorEmployeeId; }
    public void setActorEmployeeId(String value) {
        actorEmployeeId = value;
    }

    public String getActorName() { return actorName; }
    public void setActorName(String value) {
        actorName = value;
    }

    public String getAction() { return action; }
    public void setAction(String value) { action = value; }

    public String getReason() { return reason; }
    public void setReason(String value) { reason = value; }

    public String getPreviousStatus() { return previousStatus; }
    public void setPreviousStatus(String value) {
        previousStatus = value;
    }

    public String getNewStatus() { return newStatus; }
    public void setNewStatus(String value) {
        newStatus = value;
    }

    public String getDetails() { return details; }
    public void setDetails(String value) { details = value; }

    public LocalDateTime getCreatedAt() { return createdAt; }
}
