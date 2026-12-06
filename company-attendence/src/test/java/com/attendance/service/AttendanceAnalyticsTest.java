package com.attendance.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

import com.attendance.entity.AttendanceSession;
import com.attendance.entity.Employee;
import com.attendance.repository.AttendanceSessionRepository;

class AttendanceAnalyticsTest {

    private AttendanceSessionRepository attendanceRepository;
    private AttendanceService service;

    @BeforeEach
    void setUp() {
        attendanceRepository = mock(AttendanceSessionRepository.class);
        service = new AttendanceService(null, attendanceRepository);
    }

    @Test
    void analyticsShouldIncludeDeletedEmployeeSnapshotsAndCorrectTotals() {
        LocalDate from = LocalDate.of(2026, 12, 1);
        LocalDate to = LocalDate.of(2026, 12, 2);

        Employee activeEmployee = new Employee();
        activeEmployee.setId(10L);
        activeEmployee.setEmployeeId("EMP100");
        activeEmployee.setName("Amit Kumar");
        activeEmployee.setDepartment("Engineering");

        AttendanceSession first = session(
                1L,
                activeEmployee,
                null,
                LocalDateTime.of(2026, 12, 1, 9, 0),
                LocalDateTime.of(2026, 12, 1, 17, 0),
                "MANUAL");

        AttendanceSession second = session(
                2L,
                activeEmployee,
                null,
                LocalDateTime.of(2026, 12, 1, 18, 0),
                LocalDateTime.of(2026, 12, 1, 18, 30),
                "AUTOMATIC");

        AttendanceSession deletedEmployee = session(
                3L,
                null,
                "EMP200",
                LocalDateTime.of(2026, 12, 2, 10, 0),
                null,
                "MANUAL");

        deletedEmployee.setEmployeeNameSnapshot("Neha Singh");
        deletedEmployee.setEmployeeDepartmentSnapshot("Operations");

        when(attendanceRepository
                .findByCheckInGreaterThanEqualAndCheckInLessThanOrderByCheckInAsc(
                        from.atStartOfDay(), to.plusDays(1).atStartOfDay()))
                .thenReturn(List.of(first, second, deletedEmployee));

        Map<String, Object> result =
                service.getAttendanceAnalytics(from, to);

        @SuppressWarnings("unchecked")
        Map<String, Object> overview =
                (Map<String, Object>) result.get("overview");

        assertEquals(3L, overview.get("totalSessions"));
        assertEquals(2, overview.get("uniqueEmployees"));
        assertEquals(2L, overview.get("completedSessions"));
        assertEquals(1L, overview.get("openSessions"));
        assertEquals(510L, overview.get("totalMinutes"));
        assertEquals(8.5, overview.get("totalHours"));
        assertEquals(1L, overview.get("automaticCheckouts"));

        @SuppressWarnings("unchecked")
        List<Map<String, Object>> employees =
                (List<Map<String, Object>>) result.get("employees");

        assertEquals(2, employees.size());

        Map<String, Object> activeSummary = employees.stream()
                .filter(row -> "EMP100".equals(row.get("employeeId")))
                .findFirst()
                .orElseThrow();

        assertEquals("Amit Kumar", activeSummary.get("employeeName"));
        assertEquals("Engineering", activeSummary.get("department"));
        assertEquals(1L, activeSummary.get("daysPresent"));
        assertEquals(2L, activeSummary.get("sessions"));
        assertEquals(510L, activeSummary.get("totalMinutes"));
        assertEquals(1L, activeSummary.get("automaticCheckouts"));

        Map<String, Object> deletedSummary = employees.stream()
                .filter(row -> "EMP200".equals(row.get("employeeId")))
                .findFirst()
                .orElseThrow();

        assertEquals("Neha Singh", deletedSummary.get("employeeName"));
        assertEquals("Operations", deletedSummary.get("department"));
        assertEquals(1L, deletedSummary.get("daysPresent"));
        assertEquals(1L, deletedSummary.get("openSessions"));
        assertEquals(0L, deletedSummary.get("totalMinutes"));

        @SuppressWarnings("unchecked")
        List<Map<String, Object>> departments =
                (List<Map<String, Object>>) result.get("departments");

        assertEquals(2, departments.size());

        @SuppressWarnings("unchecked")
        List<Map<String, Object>> dailyTrend =
                (List<Map<String, Object>>) result.get("dailyTrend");

        assertEquals(2, dailyTrend.size());
        assertEquals(2L, dailyTrend.get(0).get("sessions"));
        assertEquals(1L, dailyTrend.get(0).get("employeeCount"));
        assertEquals(1L, dailyTrend.get(1).get("sessions"));
        assertEquals(1L, dailyTrend.get(1).get("openSessions"));

        @SuppressWarnings("unchecked")
        List<Map<String, Object>> reportSessions =
                (List<Map<String, Object>>) result.get("sessions");

        Map<String, Object> deletedSession = reportSessions.stream()
                .filter(row -> "EMP200".equals(row.get("employeeId")))
                .findFirst()
                .orElseThrow();

        assertEquals("Neha Singh", deletedSession.get("employeeName"));
    }

    @Test
    void multipleSessionsOnSameDayShouldCountAsOnePresentDay() {
        LocalDate from = LocalDate.of(2026, 12, 1);
        LocalDate to = from;

        Employee employee = new Employee();
        employee.setEmployeeId("EMP300");
        employee.setName("Ravi");
        employee.setDepartment("Support");

        AttendanceSession morning = session(
                10L, employee, null,
                from.atTime(9, 0), from.atTime(12, 0), "MANUAL");

        AttendanceSession afternoon = session(
                11L, employee, null,
                from.atTime(13, 0), from.atTime(17, 0), "MANUAL");

        when(attendanceRepository
                .findByCheckInGreaterThanEqualAndCheckInLessThanOrderByCheckInAsc(
                        from.atStartOfDay(), to.plusDays(1).atStartOfDay()))
                .thenReturn(List.of(morning, afternoon));

        Map<String, Object> result =
                service.getAttendanceAnalytics(from, to);

        @SuppressWarnings("unchecked")
        List<Map<String, Object>> employees =
                (List<Map<String, Object>>) result.get("employees");

        assertEquals(1, employees.size());
        assertEquals(1L, employees.get(0).get("daysPresent"));
        assertEquals(2L, employees.get(0).get("sessions"));
        assertEquals(420L, employees.get(0).get("totalMinutes"));
    }

    @Test
    void analyticsShouldPreferHistoricalSnapshotsOverChangedEmployeeProfile() {
        LocalDate date = LocalDate.of(2026, 12, 3);

        Employee employee = new Employee();
        employee.setId(30L);
        employee.setEmployeeId("EMP400");
        employee.setName("Amit Updated");
        employee.setDepartment("Sales");

        AttendanceSession attendance = session(
                30L, employee, null,
                date.atTime(9, 0), date.atTime(17, 0), "MANUAL");

        // These values were captured when the employee checked in.
        attendance.setEmployeeIdSnapshot("EMP400");
        attendance.setEmployeeNameSnapshot("Amit Kumar");
        attendance.setEmployeeDepartmentSnapshot("Engineering");

        when(attendanceRepository
                .findByCheckInGreaterThanEqualAndCheckInLessThanOrderByCheckInAsc(
                        date.atStartOfDay(), date.plusDays(1).atStartOfDay()))
                .thenReturn(List.of(attendance));

        Map<String, Object> result =
                service.getAttendanceAnalytics(date, date);

        @SuppressWarnings("unchecked")
        List<Map<String, Object>> employees =
                (List<Map<String, Object>>) result.get("employees");

        assertEquals(1, employees.size());
        assertEquals("Amit Kumar", employees.get(0).get("employeeName"));
        assertEquals("Engineering", employees.get(0).get("department"));

        @SuppressWarnings("unchecked")
        List<Map<String, Object>> reportSessions =
                (List<Map<String, Object>>) result.get("sessions");

        assertEquals("Amit Kumar", reportSessions.get(0).get("employeeName"));
        assertEquals("Engineering", reportSessions.get(0).get("department"));
    }

    @Test
    void employeeWorkingAcrossDepartmentsShouldRetainPerSessionDepartments() {
        LocalDate firstDate = LocalDate.of(2026, 12, 3);
        LocalDate secondDate = LocalDate.of(2026, 12, 4);

        Employee employee = new Employee();
        employee.setId(40L);
        employee.setEmployeeId("EMP500");
        employee.setName("Ravi Kumar");
        employee.setDepartment("Operations");

        AttendanceSession engineeringSession = session(
                40L, employee, null,
                firstDate.atTime(9, 0), firstDate.atTime(17, 0), "MANUAL");
        engineeringSession.setEmployeeDepartmentSnapshot("Engineering");

        AttendanceSession operationsSession = session(
                41L, employee, null,
                secondDate.atTime(9, 0), secondDate.atTime(17, 0), "MANUAL");
        operationsSession.setEmployeeDepartmentSnapshot("Operations");

        when(attendanceRepository
                .findByCheckInGreaterThanEqualAndCheckInLessThanOrderByCheckInAsc(
                        firstDate.atStartOfDay(), secondDate.plusDays(1).atStartOfDay()))
                .thenReturn(List.of(engineeringSession, operationsSession));

        Map<String, Object> result =
                service.getAttendanceAnalytics(firstDate, secondDate);

        @SuppressWarnings("unchecked")
        Map<String, Object> overview =
                (Map<String, Object>) result.get("overview");

        assertEquals(1, overview.get("uniqueEmployees"));

        @SuppressWarnings("unchecked")
        List<Map<String, Object>> employees =
                (List<Map<String, Object>>) result.get("employees");

        assertEquals(1, employees.size());
        assertEquals("Multiple departments", employees.get(0).get("department"));
        assertEquals(2L, employees.get(0).get("sessions"));

        @SuppressWarnings("unchecked")
        List<Map<String, Object>> departments =
                (List<Map<String, Object>>) result.get("departments");

        assertEquals(2, departments.size());
        assertTrue(departments.stream()
                .anyMatch(row -> "Engineering".equals(row.get("department"))));
        assertTrue(departments.stream()
                .anyMatch(row -> "Operations".equals(row.get("department"))));

        @SuppressWarnings("unchecked")
        List<Map<String, Object>> reportSessions =
                (List<Map<String, Object>>) result.get("sessions");

        assertEquals("Engineering", reportSessions.get(0).get("department"));
        assertEquals("Operations", reportSessions.get(1).get("department"));
    }

    @Test
    void invalidDateRangeShouldBeRejectedBeforeRepositoryCall() {
        LocalDate from = LocalDate.of(2026, 12, 10);
        LocalDate to = LocalDate.of(2026, 12, 1);

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> service.getAttendanceAnalytics(from, to));

        assertEquals(400, exception.getStatusCode().value());
        verifyNoInteractions(attendanceRepository);
    }

    @Test
    void reportRangeAbove366DaysShouldBeRejected() {
        LocalDate from = LocalDate.of(2025, 1, 1);
        LocalDate to = from.plusDays(366);

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> service.getAttendanceAnalytics(from, to));

        assertEquals(400, exception.getStatusCode().value());
        verifyNoInteractions(attendanceRepository);
    }

    private AttendanceSession session(
            Long id,
            Employee employee,
            String employeeIdSnapshot,
            LocalDateTime checkIn,
            LocalDateTime checkOut,
            String checkOutType) {

        AttendanceSession session = new AttendanceSession();
        session.setId(id);
        session.setEmployee(employee);
        session.setCheckIn(checkIn);
        session.setCheckOut(checkOut);
        session.setCheckOutType(checkOutType);

        if (employeeIdSnapshot != null) {
            session.setEmployeeIdSnapshot(employeeIdSnapshot);
        }

        if (employee != null) {
            session.setEmployeeIdSnapshot(employee.getEmployeeId());
            session.setEmployeeNameSnapshot(employee.getName());
            session.setEmployeeDepartmentSnapshot(employee.getDepartment());
        }

        return session;
    }
}
