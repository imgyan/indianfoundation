package com.attendance.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.attendance.entity.Notification;

public interface NotificationRepository
        extends JpaRepository<Notification, Long> {

    List<Notification> findByEmployee_IdOrderByCreatedAtDesc(Long employeeId);

    long countByEmployee_IdAndReadAtIsNull(Long employeeId);

    Optional<Notification> findByIdAndEmployee_Id(
            Long notificationId,
            Long employeeId);

    boolean existsByDedupeKey(String dedupeKey);
}
