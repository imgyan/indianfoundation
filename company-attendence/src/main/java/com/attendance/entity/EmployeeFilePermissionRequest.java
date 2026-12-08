package com.attendance.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "employee_file_permission_requests", indexes = {
        @Index(name = "idx_file_permission_employee", columnList = "employee_id"),
        @Index(name = "idx_file_permission_status", columnList = "status")
})
public class EmployeeFilePermissionRequest {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "employee_id", nullable = false)
    private Employee employee;

    @Column(name = "employee_id_snapshot", nullable = false, length = 100)
    private String employeeIdSnapshot;

    @Column(name = "employee_name_snapshot", nullable = false, length = 150)
    private String employeeNameSnapshot;

    @Column(name = "file_type", nullable = false, length = 20)
    private String fileType;

    @Column(name = "document_category", length = 40)
    private String documentCategory;

    @Column(nullable = false, length = 20)
    private String status = "PENDING";

    @Column(name = "admin_remarks", length = 1000)
    private String adminRemarks;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "reviewed_by")
    private Employee reviewedBy;

    @Column(name = "reviewed_by_name", length = 150)
    private String reviewedByName;

    @Column(name = "requested_at", nullable = false)
    private LocalDateTime requestedAt;

    @Column(name = "reviewed_at")
    private LocalDateTime reviewedAt;

    @PrePersist
    public void beforeSave() {
        if (requestedAt == null) requestedAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public Employee getEmployee() { return employee; }
    public void setEmployee(Employee value) { employee = value; }
    public String getEmployeeIdSnapshot() { return employeeIdSnapshot; }
    public void setEmployeeIdSnapshot(String value) { employeeIdSnapshot = value; }
    public String getEmployeeNameSnapshot() { return employeeNameSnapshot; }
    public void setEmployeeNameSnapshot(String value) { employeeNameSnapshot = value; }
    public String getFileType() { return fileType; }
    public void setFileType(String value) { fileType = value; }
    public String getDocumentCategory() { return documentCategory; }
    public void setDocumentCategory(String value) { documentCategory = value; }
    public String getStatus() { return status; }
    public void setStatus(String value) { status = value; }
    public String getAdminRemarks() { return adminRemarks; }
    public void setAdminRemarks(String value) { adminRemarks = value; }
    public Employee getReviewedBy() { return reviewedBy; }
    public void setReviewedBy(Employee value) { reviewedBy = value; }
    public String getReviewedByName() { return reviewedByName; }
    public void setReviewedByName(String value) { reviewedByName = value; }
    public LocalDateTime getRequestedAt() { return requestedAt; }
    public LocalDateTime getReviewedAt() { return reviewedAt; }
    public void setReviewedAt(LocalDateTime value) { reviewedAt = value; }
}
