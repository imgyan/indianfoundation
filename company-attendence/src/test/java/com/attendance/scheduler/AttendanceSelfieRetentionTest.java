package com.attendance.scheduler;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.List;

import com.attendance.entity.AttendanceSession;
import com.attendance.repository.AttendanceSessionRepository;
import com.attendance.service.EmployeeFileService;
import com.attendance.service.NotificationService;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.test.util.ReflectionTestUtils;

class AttendanceSelfieRetentionTest {

    @TempDir
    Path tempDir;

    private AttendanceSessionRepository repository;
    private AttendanceScheduler scheduler;

    @BeforeEach
    void setUp() {
        repository = mock(AttendanceSessionRepository.class);
        scheduler = new AttendanceScheduler(
                repository,
                mock(NotificationService.class),
                mock(EmployeeFileService.class));

        ReflectionTestUtils.setField(
                scheduler, "selfieDirectory", tempDir.toString());

        when(repository
                .findByCheckInBeforeAndCheckInSelfiePathIsNotNull(
                        any(LocalDateTime.class)))
                .thenReturn(List.of());

        when(repository
                .findByCheckOutBeforeAndCheckOutSelfiePathIsNotNull(
                        any(LocalDateTime.class)))
                .thenReturn(List.of());
    }

    @Test
    void deletesExpiredCheckInPhotoAndPreservesUnrelatedFile()
            throws Exception {
        String selfie = "123e4567-e89b-12d3-a456-426614174000.jpg";
        Path selfieFile = tempDir.resolve(selfie);
        Path unrelatedFile = tempDir.resolve("employee-document.pdf");

        Files.write(selfieFile, new byte[] {1, 2, 3});
        Files.write(unrelatedFile, new byte[] {4, 5, 6});

        AttendanceSession session = new AttendanceSession();
        session.setCheckInSelfiePath(selfie);

        when(repository
                .findByCheckInBeforeAndCheckInSelfiePathIsNotNull(
                        any(LocalDateTime.class)))
                .thenReturn(List.of(session));

        scheduler.cleanupExpiredAttendanceSelfies();

        assertFalse(Files.exists(selfieFile));
        assertTrue(Files.exists(unrelatedFile));
    }

    @Test
    void deletesExpiredCheckOutPhotoIndependently() throws Exception {
        String selfie = "123e4567-e89b-12d3-a456-426614174001.jpg";
        Path selfieFile = tempDir.resolve(selfie);
        Files.write(selfieFile, new byte[] {1, 2, 3});

        AttendanceSession session = new AttendanceSession();
        session.setCheckOutSelfiePath(selfie);

        when(repository
                .findByCheckOutBeforeAndCheckOutSelfiePathIsNotNull(
                        any(LocalDateTime.class)))
                .thenReturn(List.of(session));

        scheduler.cleanupExpiredAttendanceSelfies();

        assertFalse(Files.exists(selfieFile));
    }

    @Test
    void refusesInvalidFilenameAndPreservesItsFile() throws Exception {
        String invalid = "not-a-uuid.jpg";
        Path file = tempDir.resolve(invalid);
        Files.write(file, new byte[] {1, 2, 3});

        AttendanceSession session = new AttendanceSession();
        session.setCheckInSelfiePath(invalid);

        when(repository
                .findByCheckInBeforeAndCheckInSelfiePathIsNotNull(
                        any(LocalDateTime.class)))
                .thenReturn(List.of(session));

        scheduler.cleanupExpiredAttendanceSelfies();

        assertTrue(Files.exists(file));
    }
}
