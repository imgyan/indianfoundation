package com.attendance.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;
import java.time.ZoneId;

@Entity
@Table(name = "payroll_calendar_settings")
public class PayrollCalendarSettings {

    @Id
    private Long id = 1L;

    @Column(name = "weekly_off_days", nullable = false, length = 100)
    private String weeklyOffDays = "";

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    public PayrollCalendarSettings() {
    }

    @PrePersist
    @PreUpdate
    public void updateTimestamp() {
        updatedAt = LocalDateTime.now(ZoneId.of("Asia/Kolkata"));
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public String getWeeklyOffDays() { return weeklyOffDays; }
    public void setWeeklyOffDays(String weeklyOffDays) {
        this.weeklyOffDays = weeklyOffDays;
    }

    public LocalDateTime getUpdatedAt() { return updatedAt; }
}
