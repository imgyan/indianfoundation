package com.attendance.scheduler;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;

import org.springframework.beans.factory.annotation.Value;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.attendance.entity.AttendanceSession;
import com.attendance.repository.AttendanceSessionRepository;
import com.attendance.service.NotificationService;
import com.attendance.service.EmployeeFileService;

@Component
public class AttendanceScheduler {

    private static final ZoneId INDIA =
            ZoneId.of("Asia/Kolkata");

    private static final Logger LOGGER =
            Logger.getLogger(AttendanceScheduler.class.getName());

    private static final int SELFIE_RETENTION_DAYS = 7;

    @Value("${app.attendance.selfie.dir:/app/uploads/attendance-selfies}")
    private String selfieDirectory;

    private final AttendanceSessionRepository attendanceRepository;
    private final NotificationService notificationService;
    private final EmployeeFileService employeeFileService;

    public AttendanceScheduler(
            AttendanceSessionRepository attendanceRepository,
            NotificationService notificationService,
            EmployeeFileService employeeFileService) {
        this.attendanceRepository = attendanceRepository;
        this.notificationService = notificationService;
        this.employeeFileService = employeeFileService;
    }

    // Deletes only attendance selfies older than seven days.
    // Attendance database records and audit history are preserved.
    @Scheduled(cron = "0 0 2 * * *", zone = "Asia/Kolkata")
    public void cleanupExpiredAttendanceSelfies() {

        LocalDateTime cutoff =
                LocalDateTime.now(INDIA).minusDays(SELFIE_RETENTION_DAYS);

        List<AttendanceSession> oldCheckIns =
                attendanceRepository
                        .findByCheckInBeforeAndCheckInSelfiePathIsNotNull(cutoff);

        List<AttendanceSession> oldCheckOuts =
                attendanceRepository
                        .findByCheckOutBeforeAndCheckOutSelfiePathIsNotNull(cutoff);

        int deleted = 0;

        for (AttendanceSession session : oldCheckIns) {
            if (deleteAttendanceSelfie(session.getCheckInSelfiePath())) {
                deleted++;
            }
        }

        for (AttendanceSession session : oldCheckOuts) {
            if (deleteAttendanceSelfie(session.getCheckOutSelfiePath())) {
                deleted++;
            }
        }

        LOGGER.info("Attendance selfie retention completed. Cutoff: "
                + cutoff + ", files deleted: " + deleted);
    }

    private boolean deleteAttendanceSelfie(String filename) {

        if (filename == null
                || !filename.matches(
                        "(?i)^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}\\.jpg$")) {
            LOGGER.warning("Skipping invalid attendance selfie filename.");
            return false;
        }

        try {
            Path directory =
                    Path.of(selfieDirectory).toAbsolutePath().normalize();
            Path file = directory.resolve(filename).normalize();

            if (!directory.equals(file.getParent())
                    || !Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) {
                return false;
            }

            return Files.deleteIfExists(file);

        } catch (IOException | RuntimeException exception) {
            LOGGER.log(Level.WARNING,
                    "Could not delete an expired attendance selfie: "
                            + filename,
                    exception);
            return false;
        }
    }

    // Runs every five minutes for overdue open sessions.
    @Scheduled(fixedDelay = 300000)
    @Transactional
    public void notifyMissingCheckouts() {
        LocalDateTime cutoff = LocalDateTime.now(INDIA).minusHours(8);

        List<AttendanceSession> overdueOpenSessions =
                attendanceRepository.findByCheckOutIsNullAndCheckInBefore(cutoff);

        for (AttendanceSession session : overdueOpenSessions) {
            notificationService.notifyMissingCheckout(session);
        }
    }

    // Remind employees about missing required documents every Monday.
    @Scheduled(cron = "0 0 9 * * MON", zone = "Asia/Kolkata")
    @Transactional
    public void notifyMissingRequiredDocuments() {
        employeeFileService.notifyMissingRequiredDocuments();
    }

    // Runs every midnight in India.
    @Scheduled(cron = "0 0 0 * * *", zone = "Asia/Kolkata")
    @Transactional
    public void closeSessionsAtMidnight() {

        LocalDateTime now = LocalDateTime.now(INDIA);
        closeOverdueSessions(now);

    }

    // Runs once when the application starts.
    @jakarta.annotation.PostConstruct
    public void recoverMissedClosures() {

        closeOverdueSessions(LocalDateTime.now(INDIA));

    }

    @Transactional
    public void closeOverdueSessions(LocalDateTime now) {

        List<AttendanceSession> openSessions =
                attendanceRepository.findByCheckOutIsNullAndCheckInBefore(now);

        for (AttendanceSession session : openSessions) {

            LocalDateTime midnight = session.getCheckIn()
                    .toLocalDate()
                    .plusDays(1)
                    .atStartOfDay();

            if (!now.isBefore(midnight)) {

                session.setCheckOut(midnight);
                session.setCheckOutType("AUTOMATIC");

                attendanceRepository.save(session);
            }
        }
    }
}
