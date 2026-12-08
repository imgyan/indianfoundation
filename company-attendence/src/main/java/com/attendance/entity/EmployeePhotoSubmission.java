package com.attendance.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "employee_photo_submissions", indexes = {
        @Index(name = "idx_photo_submission_employee", columnList = "employee_id"),
        @Index(name = "idx_photo_submission_status", columnList = "status")
})
public class EmployeePhotoSubmission {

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

    @Column(name = "original_file_name", nullable = false, length = 255)
    private String originalFileName;

    @Column(name = "stored_file_name", nullable = false, unique = true, length = 100)
    private String storedFileName;

    @Column(name = "content_type", nullable = false, length = 100)
    private String contentType;

    @Column(name = "file_size", nullable = false)
    private long fileSize;

    @Column(nullable = false, length = 20)
    private String status = "PENDING";

    @Column(name = "admin_remarks", length = 1000)
    private String adminRemarks;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "reviewed_by")
    private Employee reviewedBy;

    @Column(name = "reviewed_by_name", length = 150)
    private String reviewedByName;

    @Column(name = "uploaded_at", nullable = false)
    private LocalDateTime uploadedAt;

    @Column(name = "reviewed_at")
    private LocalDateTime reviewedAt;

    @PrePersist
    public void beforeSave() {
        if (uploadedAt == null) uploadedAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public Employee getEmployee() { return employee; }
    public void setEmployee(Employee value) { employee = value; }
    public String getEmployeeIdSnapshot() { return employeeIdSnapshot; }
    public void setEmployeeIdSnapshot(String value) { employeeIdSnapshot = value; }
    public String getEmployeeNameSnapshot() { return employeeNameSnapshot; }
    public void setEmployeeNameSnapshot(String value) { employeeNameSnapshot = value; }
    public String getOriginalFileName() { return originalFileName; }
    public void setOriginalFileName(String value) { originalFileName = value; }
    public String getStoredFileName() { return storedFileName; }
    public void setStoredFileName(String value) { storedFileName = value; }
    public String getContentType() { return contentType; }
    public void setContentType(String value) { contentType = value; }
    public long getFileSize() { return fileSize; }
    public void setFileSize(long value) { fileSize = value; }
    public String getStatus() { return status; }
    public void setStatus(String value) { status = value; }
    public String getAdminRemarks() { return adminRemarks; }
    public void setAdminRemarks(String value) { adminRemarks = value; }
    public Employee getReviewedBy() { return reviewedBy; }
    public void setReviewedBy(Employee value) { reviewedBy = value; }
    public String getReviewedByName() { return reviewedByName; }
    public void setReviewedByName(String value) { reviewedByName = value; }
    public LocalDateTime getUploadedAt() { return uploadedAt; }
    public LocalDateTime getReviewedAt() { return reviewedAt; }
    public void setReviewedAt(LocalDateTime value) { reviewedAt = value; }
}
