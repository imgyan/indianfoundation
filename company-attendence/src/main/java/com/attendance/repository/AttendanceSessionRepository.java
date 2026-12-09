package com.attendance.repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.attendance.entity.AttendanceSession;

public interface AttendanceSessionRepository
        extends JpaRepository<AttendanceSession, Long> {

    @Query("select s from AttendanceSession s where s.employee.id = :employeeId and s.checkOut is null order by s.checkIn desc")
    Optional<AttendanceSession> findFirstOpenByEmployeeId(@Param("employeeId") Long employeeId);

    @Query("select s from AttendanceSession s where s.employee.id = :employeeId and s.checkIn >= :start and s.checkIn < :end order by s.checkIn asc")
    List<AttendanceSession> findEmployeeSessionsBetween(@Param("employeeId") Long employeeId, @Param("start") LocalDateTime start, @Param("end") LocalDateTime end);

    List<AttendanceSession>
    findByCheckInGreaterThanEqualAndCheckInLessThanOrderByCheckInAsc(
            LocalDateTime start,
            LocalDateTime end);

    @Query("select s from AttendanceSession s where s.checkIn < :end and (s.checkOut is null or s.checkOut > :start) order by s.checkIn asc")
    List<AttendanceSession> findSessionsOverlappingRange(
            @Param("start") LocalDateTime start,
            @Param("end") LocalDateTime end);

    @Query("select s from AttendanceSession s where s.employee.id = :employeeId order by s.checkIn desc")
    List<AttendanceSession> findByEmployeeIdOrderByCheckInDesc(@Param("employeeId") Long employeeId);

    List<AttendanceSession> findByCheckOutIsNull();

    // Seven-day attendance selfie retention queries.
    List<AttendanceSession>
    findByCheckInBeforeAndCheckInSelfiePathIsNotNull(LocalDateTime cutoff);

    List<AttendanceSession>
    findByCheckOutBeforeAndCheckOutSelfiePathIsNotNull(LocalDateTime cutoff);

    List<AttendanceSession>
    findByCheckOutIsNullAndCheckInBefore(LocalDateTime cutoff);

    @Query("select case when count(s) > 0 then true else false end from AttendanceSession s where s.employee.id = :employeeId and s.checkOut is null")
    boolean existsOpenSessionForEmployee(@Param("employeeId") Long employeeId);
}

