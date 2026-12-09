package com.attendance.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;
import java.time.ZoneId;

@Entity
@Table(name = "attendance_salary_policies")
public class AttendanceSalaryPolicy {

    @Id
    private Long id = 1L;

    @Column(name = "full_day_minimum_minutes", nullable = false)
    private int fullDayMinimumMinutes = 480;

    @Column(name = "half_day_minimum_minutes", nullable = false)
    private int halfDayMinimumMinutes = 240;

    @Column(name = "automatic_checkout_requires_review", nullable = false)
    private boolean automaticCheckoutRequiresReview = true;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    public AttendanceSalaryPolicy() {
    }

    @PrePersist
    @PreUpdate
    public void updateTimestamp() {
        updatedAt = LocalDateTime.now(ZoneId.of("Asia/Kolkata"));
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public int getFullDayMinimumMinutes() { return fullDayMinimumMinutes; }
    public void setFullDayMinimumMinutes(int value) {
        this.fullDayMinimumMinutes = value;
    }

    public int getHalfDayMinimumMinutes() { return halfDayMinimumMinutes; }
    public void setHalfDayMinimumMinutes(int value) {
        this.halfDayMinimumMinutes = value;
    }

    public boolean isAutomaticCheckoutRequiresReview() {
        return automaticCheckoutRequiresReview;
    }

    public void setAutomaticCheckoutRequiresReview(boolean value) {
        this.automaticCheckoutRequiresReview = value;
    }

    public LocalDateTime getUpdatedAt() { return updatedAt; }
}
