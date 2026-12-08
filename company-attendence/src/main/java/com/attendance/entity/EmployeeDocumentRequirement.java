package com.attendance.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "employee_document_requirements")
public class EmployeeDocumentRequirement {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "category_key", nullable = false, unique = true, length = 40)
    private String categoryKey;

    @Column(nullable = false, length = 100)
    private String label;

    @Column(name = "required_by_default", nullable = false)
    private boolean required;

    @Column(nullable = false)
    private boolean active = true;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    @PrePersist
    @PreUpdate
    public void updateTimestamp() {
        updatedAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public String getCategoryKey() { return categoryKey; }
    public void setCategoryKey(String value) { categoryKey = value; }
    public String getLabel() { return label; }
    public void setLabel(String value) { label = value; }
    public boolean isRequired() { return required; }
    public void setRequired(boolean value) { required = value; }
    public boolean isActive() { return active; }
    public void setActive(boolean value) { active = value; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
}
