package com.attendance.scheduler;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;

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
