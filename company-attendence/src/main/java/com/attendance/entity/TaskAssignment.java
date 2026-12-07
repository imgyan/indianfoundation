package com.attendance.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;
import java.time.ZoneId;

@Entity
@Table(name = "task_assignments", indexes = {
    @Index(name = "idx_task_assignment_employee", columnList = "employee_id"),
    @Index(name = "idx_task_assignment_task", columnList = "task_id")
})
public class TaskAssignment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "task_id", nullable = false)
    private WorkTask task;

    // Nullable so task history survives permanent employee-account deletion.
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "employee_id")
    private Employee employee;

    @Column(name = "employee_id_snapshot", nullable = false, length = 100)
    private String employeeIdSnapshot;

    @Column(name = "employee_name_snapshot", nullable = false, length = 150)
    private String employeeNameSnapshot;

    @Column(name = "employee_department_snapshot", length = 150)
    private String employeeDepartmentSnapshot;

    @Column(nullable = false, length = 20)
    private String status = "PENDING";

    @Column(name = "assigned_at", nullable = false)
    private LocalDateTime assignedAt;

    @Column(name = "completed_at")
    private LocalDateTime completedAt;

    public TaskAssignment() {
    }

    @PrePersist
    public void beforeSave() {
        if (assignedAt == null) {
            assignedAt = LocalDateTime.now(ZoneId.of("Asia/Kolkata"));
        }
    }

    public Long getId() { return id; }
    public WorkTask getTask() { return task; }
    public void setTask(WorkTask value) { task = value; }
    public Employee getEmployee() { return employee; }
    public void setEmployee(Employee value) { employee = value; }
    public String getEmployeeIdSnapshot() { return employeeIdSnapshot; }
    public void setEmployeeIdSnapshot(String value) { employeeIdSnapshot = value; }
    public String getEmployeeNameSnapshot() { return employeeNameSnapshot; }
    public void setEmployeeNameSnapshot(String value) { employeeNameSnapshot = value; }
    public String getEmployeeDepartmentSnapshot() { return employeeDepartmentSnapshot; }
    public void setEmployeeDepartmentSnapshot(String value) { employeeDepartmentSnapshot = value; }
    public String getStatus() { return status; }
    public void setStatus(String value) { status = value; }
    public LocalDateTime getAssignedAt() { return assignedAt; }
    public LocalDateTime getCompletedAt() { return completedAt; }
    public void setCompletedAt(LocalDateTime value) { completedAt = value; }
}
