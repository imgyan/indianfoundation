package com.attendance.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.DayOfWeek;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.attendance.dto.AttendanceDayEvaluationResponse;
import com.attendance.entity.AttendanceSalaryPolicy;
import com.attendance.entity.AttendanceSession;
import com.attendance.entity.Employee;
import com.attendance.entity.PayrollCalendarSettings;
import com.attendance.entity.PayrollHoliday;
import com.attendance.repository.AttendanceSalaryPolicyRepository;
import com.attendance.repository.AttendanceSessionRepository;
import com.attendance.repository.EmployeeRepository;
import com.attendance.repository.PayrollCalendarSettingsRepository;
import com.attendance.repository.PayrollHolidayRepository;

class AttendanceSalaryEvaluationServiceTest {

    private AttendanceSessionRepository attendanceRepository;
    private AttendanceSalaryPolicyRepository policyRepository;
    private EmployeeRepository employeeRepository;
    private PayrollCalendarSettingsRepository calendarRepository;
    private PayrollHolidayRepository holidayRepository;
    private AttendanceSalaryEvaluationService service;

    private final LocalDate date = LocalDate.of(2026, 12, 9);

    @BeforeEach
    void setUp() {
        attendanceRepository = mock(AttendanceSessionRepository.class);
        policyRepository = mock(AttendanceSalaryPolicyRepository.class);
        employeeRepository = mock(EmployeeRepository.class);
        calendarRepository = mock(PayrollCalendarSettingsRepository.class);
        holidayRepository = mock(PayrollHolidayRepository.class);
        service = new AttendanceSalaryEvaluationService(
                attendanceRepository, policyRepository, employeeRepository,
                calendarRepository, holidayRepository);
        when(employeeRepository.findByActiveTrue()).thenReturn(List.of());
        when(holidayRepository.findByHolidayDateBetweenAndActiveTrueOrderByHolidayDateAsc(
                date, date)).thenReturn(List.of());

        when(policyRepository.findById(1L))
                .thenReturn(Optional.of(defaultPolicy()));
    }

    @Test
    void exactlyFourHoursShouldBeHalfDay() {
        when(attendanceRepository.findSessionsOverlappingRange(
                date.atStartOfDay(), date.plusDays(1).atStartOfDay()))
                .thenReturn(List.of(session(9, 0, 13, 0, "MANUAL")));

        AttendanceDayEvaluationResponse result =
                service.evaluate(date, date).get(0);

        assertEquals(240, result.totalMinutes());
        assertEquals("HALF_DAY", result.attendanceStatus());
        assertFalse(result.requiresAdminReview());
    }

    @Test
    void exactlyEightHoursShouldBeFullDay() {
        when(attendanceRepository.findSessionsOverlappingRange(
                date.atStartOfDay(), date.plusDays(1).atStartOfDay()))
                .thenReturn(List.of(session(9, 0, 17, 0, "MANUAL")));

        AttendanceDayEvaluationResponse result =
                service.evaluate(date, date).get(0);

        assertEquals(480, result.totalMinutes());
        assertEquals("FULL_DAY", result.attendanceStatus());
    }

    @Test
    void multipleSessionsOnSameDateShouldBeAggregated() {
        when(attendanceRepository.findSessionsOverlappingRange(
                date.atStartOfDay(), date.plusDays(1).atStartOfDay()))
                .thenReturn(List.of(
                        session(9, 0, 12, 0, "MANUAL"),
                        session(13, 0, 18, 0, "MANUAL")));

        AttendanceDayEvaluationResponse result =
                service.evaluate(date, date).get(0);

        assertEquals(480, result.totalMinutes());
        assertEquals(2, result.sessionCount());
        assertEquals("FULL_DAY", result.attendanceStatus());
    }

    @Test
    void automaticCheckoutShouldRequireReviewWhenPolicyEnablesIt() {
        when(attendanceRepository.findSessionsOverlappingRange(
                date.atStartOfDay(), date.plusDays(1).atStartOfDay()))
                .thenReturn(List.of(session(9, 0, 17, 0, "AUTOMATIC")));

        AttendanceDayEvaluationResponse result =
                service.evaluate(date, date).get(0);

        assertTrue(result.automaticCheckoutPresent());
        assertTrue(result.requiresAdminReview());
        assertEquals(480, result.totalMinutes());
        assertEquals("REVIEW_REQUIRED", result.attendanceStatus());
    }

    @Test
    void openAndZeroDurationSessionsShouldNotAddWorkedMinutes() {
        AttendanceSession open = session(9, 0, null, null, "MANUAL");
        AttendanceSession zeroDuration = session(10, 0, 10, 0, "MANUAL");

        when(attendanceRepository.findSessionsOverlappingRange(
                date.atStartOfDay(), date.plusDays(1).atStartOfDay()))
                .thenReturn(List.of(open, zeroDuration));

        AttendanceDayEvaluationResponse result =
                service.evaluate(date, date).get(0);

        assertEquals(0, result.totalMinutes());
        assertEquals(1, result.openSessionCount());
        assertEquals(1, result.invalidSessionCount());
        assertTrue(result.requiresAdminReview());
        assertEquals("REVIEW_REQUIRED", result.attendanceStatus());
    }

    @Test
    void automaticCheckoutReviewCanBeDisabledByPolicy() {
        AttendanceSalaryPolicy policy = defaultPolicy();
        policy.setAutomaticCheckoutRequiresReview(false);

        when(policyRepository.findById(1L)).thenReturn(Optional.of(policy));
        when(attendanceRepository.findSessionsOverlappingRange(
                date.atStartOfDay(), date.plusDays(1).atStartOfDay()))
                .thenReturn(List.of(session(9, 0, 17, 0, "AUTOMATIC")));

        AttendanceDayEvaluationResponse result =
                service.evaluate(date, date).get(0);

        assertTrue(result.automaticCheckoutPresent());
        assertFalse(result.requiresAdminReview());
    }


    @Test
    void activeEmployeeWithoutAttendanceShouldBeAbsentOnWorkingDay() {
        Employee employee = employee();
        when(employeeRepository.findByActiveTrue()).thenReturn(List.of(employee));

        when(attendanceRepository.findSessionsOverlappingRange(
                date.atStartOfDay(), date.plusDays(1).atStartOfDay()))
                .thenReturn(List.of());

        AttendanceDayEvaluationResponse result =
                service.evaluate(date, date).get(0);

        assertEquals("EMP100", result.employeeId());
        assertEquals("ABSENT", result.attendanceStatus());
        assertEquals(0, result.totalMinutes());
        assertEquals(0, result.sessionCount());
    }

    @Test
    void adminAccountShouldNotReceiveAbsentEvaluationOrAttendanceEvaluation() {
        Employee admin = employee();
        admin.setEmployeeId("ADMIN100");
        admin.setRole("ADMIN");
        when(employeeRepository.findByActiveTrue()).thenReturn(List.of(admin));

        AttendanceSession adminSession = session(9, 0, 17, 0, "MANUAL");
        adminSession.setEmployee(admin);
        adminSession.setEmployeeIdSnapshot("ADMIN100");

        when(attendanceRepository.findSessionsOverlappingRange(
                date.atStartOfDay(), date.plusDays(1).atStartOfDay()))
                .thenReturn(List.of(adminSession));

        assertTrue(service.evaluate(date, date).isEmpty());
    }

    @Test
    void weeklyOffShouldNotGenerateAbsentEvaluation() {
        Employee employee = employee();
        when(employeeRepository.findByActiveTrue()).thenReturn(List.of(employee));

        PayrollCalendarSettings settings = new PayrollCalendarSettings();
        settings.setWeeklyOffDays(date.getDayOfWeek().name());
        when(calendarRepository.findById(1L)).thenReturn(Optional.of(settings));

        when(attendanceRepository.findSessionsOverlappingRange(
                date.atStartOfDay(), date.plusDays(1).atStartOfDay()))
                .thenReturn(List.of());

        assertTrue(service.evaluate(date, date).isEmpty());
    }

    @Test
    void activeHolidayShouldNotGenerateAbsentEvaluation() {
        Employee employee = employee();
        when(employeeRepository.findByActiveTrue()).thenReturn(List.of(employee));

        PayrollHoliday holiday = new PayrollHoliday();
        holiday.setHolidayDate(date);
        holiday.setName("Company Holiday");

        when(holidayRepository.findByHolidayDateBetweenAndActiveTrueOrderByHolidayDateAsc(
                date, date)).thenReturn(List.of(holiday));

        when(attendanceRepository.findSessionsOverlappingRange(
                date.atStartOfDay(), date.plusDays(1).atStartOfDay()))
                .thenReturn(List.of());

        assertTrue(service.evaluate(date, date).isEmpty());
    }

    @Test
    void overlappingSessionsShouldNotDoubleCountMinutes() {
        when(attendanceRepository.findSessionsOverlappingRange(
                date.atStartOfDay(), date.plusDays(1).atStartOfDay()))
                .thenReturn(List.of(
                        session(9, 0, 13, 0, "MANUAL"),
                        session(12, 0, 17, 0, "MANUAL")));

        AttendanceDayEvaluationResponse result =
                service.evaluate(date, date).get(0);

        assertEquals(480, result.totalMinutes());
        assertEquals(2, result.sessionCount());
        assertEquals("FULL_DAY", result.attendanceStatus());
    }

    @Test
    void overnightSessionShouldSplitMinutesAcrossCalendarDates() {
        AttendanceSession overnight = session(22, 0, 2, 0, "MANUAL");
        overnight.setCheckOut(date.plusDays(1).atTime(2, 0));

        when(holidayRepository.findByHolidayDateBetweenAndActiveTrueOrderByHolidayDateAsc(
                date, date.plusDays(1))).thenReturn(List.of());
        when(attendanceRepository.findSessionsOverlappingRange(
                date.atStartOfDay(), date.plusDays(2).atStartOfDay()))
                .thenReturn(List.of(overnight));

        List<AttendanceDayEvaluationResponse> results =
                service.evaluate(date, date.plusDays(1));

        assertEquals(2, results.size());
        assertEquals(date, results.get(0).attendanceDate());
        assertEquals(120, results.get(0).totalMinutes());
        assertEquals(date.plusDays(1), results.get(1).attendanceDate());
        assertEquals(120, results.get(1).totalMinutes());
    }

    @Test
    void sessionStartingBeforeRequestedRangeShouldCountOnlyOverlappingMinutes() {
        AttendanceSession previousDay = session(22, 0, 2, 0, "MANUAL");
        previousDay.setCheckIn(date.minusDays(1).atTime(22, 0));
        previousDay.setCheckOut(date.atTime(2, 0));

        when(attendanceRepository.findSessionsOverlappingRange(
                date.atStartOfDay(), date.plusDays(1).atStartOfDay()))
                .thenReturn(List.of(previousDay));

        List<AttendanceDayEvaluationResponse> results =
                service.evaluate(date, date);

        assertEquals(1, results.size());
        assertEquals(date, results.get(0).attendanceDate());
        assertEquals(120, results.get(0).totalMinutes());
        assertEquals(1, results.get(0).sessionCount());
    }

    @Test
    void openSessionStartingBeforeRequestedRangeShouldRequireReview() {
        AttendanceSession open = session(22, 0, null, null, "MANUAL");
        open.setCheckIn(date.minusDays(1).atTime(22, 0));

        when(attendanceRepository.findSessionsOverlappingRange(
                date.atStartOfDay(), date.plusDays(1).atStartOfDay()))
                .thenReturn(List.of(open));

        List<AttendanceDayEvaluationResponse> results =
                service.evaluate(date, date);

        assertEquals(1, results.size());
        assertEquals(date, results.get(0).attendanceDate());
        assertEquals(0, results.get(0).totalMinutes());
        assertEquals(1, results.get(0).openSessionCount());
        assertTrue(results.get(0).requiresAdminReview());
        assertEquals("REVIEW_REQUIRED", results.get(0).attendanceStatus());
    }

    @Test
    void attendanceOnLastWorkingDateShouldBeIncluded() {
        Employee employee = employee();
        employee.setLastWorkingDate(date);
        when(employeeRepository.findAll()).thenReturn(List.of(employee));

        when(attendanceRepository.findSessionsOverlappingRange(
                date.atStartOfDay(), date.plusDays(1).atStartOfDay()))
                .thenReturn(List.of(session(9, 0, 17, 0, "MANUAL")));

        List<AttendanceDayEvaluationResponse> results =
                service.evaluate(date, date);

        assertEquals(1, results.size());
        assertEquals(date, results.get(0).attendanceDate());
        assertEquals("FULL_DAY", results.get(0).attendanceStatus());
    }

    @Test
    void attendanceAfterLastWorkingDateShouldBeExcluded() {
        Employee employee = employee();
        employee.setLastWorkingDate(date);
        when(employeeRepository.findAll()).thenReturn(List.of(employee));

        AttendanceSession nextDay = session(9, 0, 17, 0, "MANUAL");
        nextDay.setCheckIn(date.plusDays(1).atTime(9, 0));
        nextDay.setCheckOut(date.plusDays(1).atTime(17, 0));

        when(attendanceRepository.findSessionsOverlappingRange(
                date.plusDays(1).atStartOfDay(),
                date.plusDays(2).atStartOfDay()))
                .thenReturn(List.of(nextDay));

        assertTrue(service.evaluate(date.plusDays(1), date.plusDays(1)).isEmpty());
    }

    @Test
    void overnightSessionShouldNotCountMinutesAfterLastWorkingDate() {
        Employee employee = employee();
        employee.setLastWorkingDate(date);
        when(employeeRepository.findAll()).thenReturn(List.of(employee));

        AttendanceSession overnight = session(22, 0, 2, 0, "MANUAL");
        overnight.setCheckOut(date.plusDays(1).atTime(2, 0));

        when(holidayRepository.findByHolidayDateBetweenAndActiveTrueOrderByHolidayDateAsc(
                date, date.plusDays(1))).thenReturn(List.of());
        when(attendanceRepository.findSessionsOverlappingRange(
                date.atStartOfDay(), date.plusDays(2).atStartOfDay()))
                .thenReturn(List.of(overnight));

        List<AttendanceDayEvaluationResponse> results =
                service.evaluate(date, date.plusDays(1));

        assertEquals(1, results.size());
        assertEquals(date, results.get(0).attendanceDate());
        assertEquals(120, results.get(0).totalMinutes());
    }

    @Test
    void openSessionShouldNotGenerateDaysAfterLastWorkingDate() {
        Employee employee = employee();
        employee.setLastWorkingDate(date);
        when(employeeRepository.findAll()).thenReturn(List.of(employee));

        AttendanceSession open = session(22, 0, null, null, "MANUAL");

        when(holidayRepository.findByHolidayDateBetweenAndActiveTrueOrderByHolidayDateAsc(
                date, date.plusDays(1))).thenReturn(List.of());
        when(attendanceRepository.findSessionsOverlappingRange(
                date.atStartOfDay(), date.plusDays(2).atStartOfDay()))
                .thenReturn(List.of(open));

        List<AttendanceDayEvaluationResponse> results =
                service.evaluate(date, date.plusDays(1));

        assertEquals(1, results.size());
        assertEquals(date, results.get(0).attendanceDate());
        assertEquals(1, results.get(0).openSessionCount());
    }

    @Test
    void absentEvaluationShouldStopAfterLastWorkingDate() {
        Employee employee = employee();
        employee.setLastWorkingDate(date);
        when(employeeRepository.findAll()).thenReturn(List.of(employee));
        when(employeeRepository.findByActiveTrue()).thenReturn(List.of(employee));

        when(holidayRepository.findByHolidayDateBetweenAndActiveTrueOrderByHolidayDateAsc(
                date, date.plusDays(1))).thenReturn(List.of());
        when(attendanceRepository.findSessionsOverlappingRange(
                date.atStartOfDay(), date.plusDays(2).atStartOfDay()))
                .thenReturn(List.of());

        List<AttendanceDayEvaluationResponse> results =
                service.evaluate(date, date.plusDays(1));

        assertEquals(1, results.size());
        assertEquals(date, results.get(0).attendanceDate());
        assertEquals("ABSENT", results.get(0).attendanceStatus());
    }

    private Employee employee() {
        Employee employee = new Employee();
        employee.setId(100L);
        employee.setEmployeeId("EMP100");
        employee.setName("Test Employee");
        employee.setRole("EMPLOYEE");
        employee.setActive(true);
        employee.setJoiningDate(date.minusDays(30).atStartOfDay());
        return employee;
    }

    @Test
    void invalidDateRangeShouldBeRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> service.evaluate(date, date.minusDays(1)));
    }

    private AttendanceSalaryPolicy defaultPolicy() {
        AttendanceSalaryPolicy policy = new AttendanceSalaryPolicy();
        policy.setFullDayMinimumMinutes(480);
        policy.setHalfDayMinimumMinutes(240);
        policy.setAutomaticCheckoutRequiresReview(true);
        return policy;
    }

    private AttendanceSession session(
            int checkInHour,
            int checkInMinute,
            Integer checkOutHour,
            Integer checkOutMinute,
            String checkoutType) {

        AttendanceSession session = new AttendanceSession();
        session.setId((long) (checkInHour * 100 + checkInMinute));
        session.setEmployeeIdSnapshot("EMP100");
        session.setEmployeeNameSnapshot("Test Employee");
        session.setCheckIn(date.atTime(checkInHour, checkInMinute));

        if (checkOutHour != null && checkOutMinute != null) {
            session.setCheckOut(date.atTime(checkOutHour, checkOutMinute));
        }

        session.setCheckOutType(checkoutType);
        return session;
    }
}
