package com.attendance.service;

import com.attendance.dto.AttendanceDayEvaluationResponse;
import com.attendance.entity.AttendanceSalaryPolicy;
import com.attendance.entity.AttendanceSession;
import com.attendance.entity.Employee;
import com.attendance.repository.AttendanceSalaryPolicyRepository;
import com.attendance.repository.AttendanceSessionRepository;
import com.attendance.repository.EmployeeRepository;
import com.attendance.repository.PayrollCalendarSettingsRepository;
import com.attendance.repository.PayrollHolidayRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
public class AttendanceSalaryEvaluationService {

    private static final int DEFAULT_FULL_DAY_MINUTES = 480;
    private static final int DEFAULT_HALF_DAY_MINUTES = 240;

    private final AttendanceSessionRepository attendanceRepository;
    private final AttendanceSalaryPolicyRepository policyRepository;
    private final EmployeeRepository employeeRepository;
    private final PayrollCalendarSettingsRepository calendarRepository;
    private final PayrollHolidayRepository holidayRepository;

    public AttendanceSalaryEvaluationService(
            AttendanceSessionRepository attendanceRepository,
            AttendanceSalaryPolicyRepository policyRepository,
            EmployeeRepository employeeRepository,
            PayrollCalendarSettingsRepository calendarRepository,
            PayrollHolidayRepository holidayRepository) {
        this.attendanceRepository = attendanceRepository;
        this.policyRepository = policyRepository;
        this.employeeRepository = employeeRepository;
        this.calendarRepository = calendarRepository;
        this.holidayRepository = holidayRepository;
    }

    @Transactional(readOnly = true)
    public List<AttendanceDayEvaluationResponse> evaluate(
            LocalDate fromDate, LocalDate toDate) {

        if (fromDate == null || toDate == null || toDate.isBefore(fromDate)) {
            throw new IllegalArgumentException(
                    "A valid attendance date range is required.");
        }

        AttendanceSalaryPolicy policy = policyRepository.findById(1L)
                .orElse(null);

        int fullDayMinutes = policy == null
                ? DEFAULT_FULL_DAY_MINUTES
                : policy.getFullDayMinimumMinutes();

        int halfDayMinutes = policy == null
                ? DEFAULT_HALF_DAY_MINUTES
                : policy.getHalfDayMinimumMinutes();

        boolean automaticCheckoutRequiresReview = policy == null
                || policy.isAutomaticCheckoutRequiresReview();

        if (halfDayMinutes < 1 || fullDayMinutes <= halfDayMinutes) {
            throw new IllegalStateException(
                    "Stored attendance salary thresholds are invalid.");
        }

        Set<DayOfWeek> weeklyOffDays = loadWeeklyOffDays();
        Set<LocalDate> holidays = new HashSet<>();

        holidayRepository
                .findByHolidayDateBetweenAndActiveTrueOrderByHolidayDateAsc(
                        fromDate, toDate)
                .forEach(holiday -> holidays.add(holiday.getHolidayDate()));

        List<AttendanceSession> sessions =
                attendanceRepository
                        .findByCheckInGreaterThanEqualAndCheckInLessThanOrderByCheckInAsc(
                                fromDate.atStartOfDay(),
                                toDate.plusDays(1).atStartOfDay());

        Map<String, DayAccumulator> days = new LinkedHashMap<>();

        for (AttendanceSession session : sessions) {
            if (session == null || session.getCheckIn() == null
                    || isAdminSession(session)) {
                continue;
            }

            LocalDate date = session.getCheckIn().toLocalDate();
            if (date.isBefore(fromDate) || date.isAfter(toDate)) {
                continue;
            }

            String employeeId = resolveEmployeeId(session);
            String key = employeeId + "|" + date;

            DayAccumulator day = days.computeIfAbsent(
                    key,
                    ignored -> new DayAccumulator(
                            employeeId,
                            resolveEmployeeName(session),
                            date));

            day.sessionCount++;

            if (session.getCheckOut() == null) {
                day.openSessionCount++;
                continue;
            }

            if ("AUTOMATIC".equalsIgnoreCase(session.getCheckOutType())) {
                day.automaticCheckoutPresent = true;
            }

            LocalDateTime start = session.getCheckIn();
            LocalDateTime end = session.getCheckOut();

            if (!end.isAfter(start)) {
                day.invalidSessionCount++;
                continue;
            }

            LocalDateTime dayEnd = date.plusDays(1).atStartOfDay();
            if (end.isAfter(dayEnd)) {
                end = dayEnd;
            }

            if (end.isAfter(start)) {
                day.intervals.add(new TimeInterval(start, end));
            } else {
                day.invalidSessionCount++;
            }
        }

        // Add absent-day evaluations for active employees on scheduled
        // working days, from their joining date onward.
        List<Employee> activeEmployees = employeeRepository.findByActiveTrue();

        for (Employee employee : activeEmployees) {
            if (employee == null
                    || !"EMPLOYEE".equalsIgnoreCase(
                            employee.getRole() == null ? "" : employee.getRole().trim())
                    || !hasText(employee.getEmployeeId())) {
                continue;
            }

            for (LocalDate date = fromDate;
                    !date.isAfter(toDate);
                    date = date.plusDays(1)) {

                if (employee.getJoiningDate() != null
                        && employee.getJoiningDate().toLocalDate().isAfter(date)) {
                    continue;
                }

                if (weeklyOffDays.contains(date.getDayOfWeek())
                        || holidays.contains(date)) {
                    continue;
                }

                String employeeId = employee.getEmployeeId().trim();
                LocalDate evaluationDate = date;
                String key = employeeId + "|" + evaluationDate;

                days.computeIfAbsent(
                        key,
                        ignored -> new DayAccumulator(
                                employeeId,
                                employee.getName(),
                                evaluationDate));
            }
        }

        List<AttendanceDayEvaluationResponse> result = new ArrayList<>();

        for (DayAccumulator day : days.values()) {
            day.totalMinutes = calculateUnionMinutes(day.intervals);

            String status;
            if (day.totalMinutes >= fullDayMinutes) {
                status = "FULL_DAY";
            } else if (day.totalMinutes >= halfDayMinutes) {
                status = "HALF_DAY";
            } else {
                status = "ABSENT";
            }

            boolean reviewRequired =
                    automaticCheckoutRequiresReview
                    && day.automaticCheckoutPresent;

            if (reviewRequired) {
                status = "REVIEW_REQUIRED";
            }

            result.add(new AttendanceDayEvaluationResponse(
                    day.employeeId,
                    day.employeeName,
                    day.date,
                    day.totalMinutes,
                    day.sessionCount,
                    day.openSessionCount,
                    day.invalidSessionCount,
                    status,
                    day.automaticCheckoutPresent,
                    reviewRequired));
        }

        result.sort(
                Comparator.comparing(
                        AttendanceDayEvaluationResponse::attendanceDate)
                .thenComparing(
                        AttendanceDayEvaluationResponse::employeeId,
                        Comparator.nullsLast(String::compareTo)));

        return result;
    }

    private Set<DayOfWeek> loadWeeklyOffDays() {
        Set<DayOfWeek> result = new HashSet<>();

        calendarRepository.findById(1L).ifPresent(settings -> {
            String configuredDays = settings.getWeeklyOffDays();

            if (configuredDays == null || configuredDays.isBlank()) {
                return;
            }

            for (String value : configuredDays.split(",")) {
                if (!value.isBlank()) {
                    try {
                        result.add(DayOfWeek.valueOf(value.trim()));
                    } catch (IllegalArgumentException ex) {
                        throw new IllegalStateException(
                                "Stored weekly-off configuration is invalid.", ex);
                    }
                }
            }
        });

        return result;
    }

    private long calculateUnionMinutes(List<TimeInterval> intervals) {
        if (intervals.isEmpty()) {
            return 0;
        }

        intervals.sort(Comparator.comparing(TimeInterval::start));

        LocalDateTime currentStart = intervals.get(0).start();
        LocalDateTime currentEnd = intervals.get(0).end();
        long total = 0;

        for (int i = 1; i < intervals.size(); i++) {
            TimeInterval next = intervals.get(i);

            if (!next.start().isAfter(currentEnd)) {
                if (next.end().isAfter(currentEnd)) {
                    currentEnd = next.end();
                }
            } else {
                total += Duration.between(currentStart, currentEnd).toMinutes();
                currentStart = next.start();
                currentEnd = next.end();
            }
        }

        total += Duration.between(currentStart, currentEnd).toMinutes();
        return total;
    }

    private boolean isAdminSession(AttendanceSession session) {
        Employee employee = session.getEmployee();

        if (employee == null) {
            String employeeId = resolveEmployeeId(session);
            if (!employeeId.startsWith("UNKNOWN-")) {
                employee = employeeRepository.findByEmployeeId(employeeId)
                        .orElse(null);
            }
        }

        return employee != null
                && "ADMIN".equalsIgnoreCase(
                        employee.getRole() == null ? "" : employee.getRole().trim());
    }

    private String resolveEmployeeId(AttendanceSession session) {
        if (hasText(session.getEmployeeIdSnapshot())) {
            return session.getEmployeeIdSnapshot().trim();
        }

        Employee employee = session.getEmployee();
        if (employee != null && hasText(employee.getEmployeeId())) {
            return employee.getEmployeeId().trim();
        }

        return "UNKNOWN-" + session.getId();
    }

    private String resolveEmployeeName(AttendanceSession session) {
        if (hasText(session.getEmployeeNameSnapshot())) {
            return session.getEmployeeNameSnapshot().trim();
        }

        Employee employee = session.getEmployee();
        if (employee != null && hasText(employee.getName())) {
            return employee.getName().trim();
        }

        return "Unknown employee";
    }

    private boolean hasText(String value) {
        return value != null && !value.isBlank();
    }

    private record TimeInterval(LocalDateTime start, LocalDateTime end) {
    }

    private static class DayAccumulator {
        private final String employeeId;
        private final String employeeName;
        private final LocalDate date;
        private final List<TimeInterval> intervals = new ArrayList<>();
        private long totalMinutes;
        private int sessionCount;
        private int openSessionCount;
        private int invalidSessionCount;
        private boolean automaticCheckoutPresent;

        private DayAccumulator(
                String employeeId,
                String employeeName,
                LocalDate date) {
            this.employeeId = employeeId;
            this.employeeName = employeeName;
            this.date = date;
        }
    }
}
