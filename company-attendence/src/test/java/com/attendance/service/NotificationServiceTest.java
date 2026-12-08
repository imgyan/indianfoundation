package com.attendance.service;

import static org.junit.jupiter.api.Assertions.*;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import com.attendance.entity.AttendanceSession;
import com.attendance.entity.Employee;
import com.attendance.repository.AttendanceSessionRepository;
import com.attendance.repository.EmployeeRepository;
import com.attendance.repository.NotificationRepository;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class NotificationServiceTest {

    private static final ZoneId INDIA = ZoneId.of("Asia/Kolkata");

    @Autowired
    private NotificationService notificationService;

    @Autowired
    private EmployeeRepository employeeRepository;

    @Autowired
    private AttendanceSessionRepository attendanceSessionRepository;

    @Autowired
    private NotificationRepository notificationRepository;

    private Employee createEmployee() {
        String suffix = UUID.randomUUID().toString().replace("-", "");

        Employee employee = new Employee();
        employee.setEmployeeId("NOTIF-" + suffix);
        employee.setUsername("notif-" + suffix);
        employee.setPassword("test-password");
        employee.setName("Notification Test Employee");
        employee.setRole("EMPLOYEE");
        employee.setActive(true);

        return employeeRepository.saveAndFlush(employee);
    }

    private AttendanceSession createOpenSession(Employee employee, LocalDateTime checkIn) {
        AttendanceSession session = new AttendanceSession();
        session.setEmployee(employee);
        session.setCheckIn(checkIn);
        session.setCheckOut(null);

        return attendanceSessionRepository.saveAndFlush(session);
    }

    @Test
    void missingRequiredDocumentReminderIsDeduplicatedForTheWeek() {
        Employee employee = createEmployee();
        String weekKey = "2026-12-07";

        assertTrue(notificationService.notifyMissingRequiredDocument(
                employee, "AADHAAR", "Aadhaar", weekKey));
        assertFalse(notificationService.notifyMissingRequiredDocument(
                employee, "AADHAAR", "Aadhaar", weekKey));

        List<?> notifications = notificationRepository
                .findByEmployee_IdOrderByCreatedAtDesc(employee.getId());

        assertEquals(1, notifications.size());
        assertTrue(notificationRepository.existsByDedupeKey(
                "MISSING_DOCUMENT:" + employee.getId() + ":AADHAAR:" + weekKey));
    }

    @Test
    void overdueOpenSessionCreatesOneReminderOnly() {
        Employee employee = createEmployee();
        AttendanceSession session = createOpenSession(
                employee, LocalDateTime.now(INDIA).minusHours(9));

        assertTrue(notificationService.notifyMissingCheckout(session));
        assertFalse(notificationService.notifyMissingCheckout(session));

        List<?> notifications = notificationRepository
                .findByEmployee_IdOrderByCreatedAtDesc(employee.getId());

        assertEquals(1, notifications.size());
        assertEquals(1, notificationRepository.countByEmployee_IdAndReadAtIsNull(
                employee.getId()));
        assertTrue(notificationRepository.existsByDedupeKey(
                "MISSING_CHECKOUT:" + session.getId()));
    }

    @Test
    void sessionYoungerThanEightHoursDoesNotCreateReminder() {
        Employee employee = createEmployee();
        AttendanceSession session = createOpenSession(
                employee, LocalDateTime.now(INDIA).minusHours(7));

        assertFalse(notificationService.notifyMissingCheckout(session));

        assertFalse(notificationRepository.existsByDedupeKey(
                "MISSING_CHECKOUT:" + session.getId()));
    }

    @Test
    void closedSessionDoesNotCreateReminder() {
        Employee employee = createEmployee();
        AttendanceSession session = createOpenSession(
                employee, LocalDateTime.now(INDIA).minusHours(9));
        session.setCheckOut(LocalDateTime.now(INDIA));
        attendanceSessionRepository.saveAndFlush(session);

        assertFalse(notificationService.notifyMissingCheckout(session));

        assertFalse(notificationRepository.existsByDedupeKey(
                "MISSING_CHECKOUT:" + session.getId()));
    }
}
