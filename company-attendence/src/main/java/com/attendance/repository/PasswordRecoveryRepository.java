package com.attendance.repository;

import com.attendance.entity.PasswordRecovery;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface PasswordRecoveryRepository extends JpaRepository<PasswordRecovery, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<PasswordRecovery> findTopByEmployee_IdOrderByCreatedAtDesc(Long employeeId);

    long countByEmployee_IdAndCreatedAtAfter(Long employeeId, LocalDateTime since);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from PasswordRecovery r where r.id = :id")
    Optional<PasswordRecovery> findByIdForUpdate(@Param("id") Long id);

    List<PasswordRecovery> findByEmployee_IdAndConsumedAtIsNull(Long employeeId);

    Optional<PasswordRecovery> findFirstByResetTokenHash(String tokenHash);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from PasswordRecovery r where r.resetTokenHash = :tokenHash")
    Optional<PasswordRecovery> findByResetTokenHashForUpdate(@Param("tokenHash") String tokenHash);
}
