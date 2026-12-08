package com.attendance.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "employee_documents", indexes = {
        @Index(name = "idx_employee_document_employee", columnList = "employee_id"),
        @Index(name = "idx_employee_document_snapshot", columnList = "employee_id_snapshot"),
        @Index(name = "idx_employee_document_status", columnList = "verification_status"),
        @Index(name = "idx_employee_document_category", columnList = "document_category")
})
public class EmployeeDocument {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "employee_id")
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

    @Column(name = "uploaded_at", nullable = false)
    private LocalDateTime uploadedAt;

    @Column(name = "document_category", length = 40)
    private String documentCategory;

    // NULL is treated as APPROVED for documents uploaded before this workflow.
    @Column(name = "verification_status", length = 20)
    private String verificationStatus;

    @Column(name = "review_remarks", length = 1000)
    private String reviewRemarks;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "reviewed_by")
    private Employee reviewedBy;

    @Column(name = "reviewed_by_name", length = 150)
    private String reviewedByName;

    @Column(name = "reviewed_at")
    private LocalDateTime reviewedAt;

    @PrePersist
    public void beforeSave() {
        if (uploadedAt == null) {
            uploadedAt = LocalDateTime.now();
        }
        if (verificationStatus == null) {
            verificationStatus = "PENDING";
        }
    }

    public String getEffectiveVerificationStatus() {
        return verificationStatus == null ? "APPROVED" : verificationStatus;
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public Employee getEmployee() { return employee; }
    public void setEmployee(Employee employee) { this.employee = employee; }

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

    public LocalDateTime getUploadedAt() { return uploadedAt; }
    public void setUploadedAt(LocalDateTime value) { uploadedAt = value; }

    public String getDocumentCategory() { return documentCategory; }
    public void setDocumentCategory(String value) { documentCategory = value; }

    public String getVerificationStatus() { return verificationStatus; }
    public void setVerificationStatus(String value) { verificationStatus = value; }

    public String getReviewRemarks() { return reviewRemarks; }
    public void setReviewRemarks(String value) { reviewRemarks = value; }

    public Employee getReviewedBy() { return reviewedBy; }
    public void setReviewedBy(Employee value) { reviewedBy = value; }

    public String getReviewedByName() { return reviewedByName; }
    public void setReviewedByName(String value) { reviewedByName = value; }

    public LocalDateTime getReviewedAt() { return reviewedAt; }
    public void setReviewedAt(LocalDateTime value) { reviewedAt = value; }
}
