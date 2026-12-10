package com.attendance.service;

import com.attendance.dto.AttendanceSalaryPolicyResponse;
import com.attendance.dto.LeaveSalaryPolicyResponse;
import com.attendance.entity.*;
import com.attendance.repository.*;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.Duration;
import java.util.*;

@Service
public class PayrollGenerationService {

    private static final BigDecimal ZERO = new BigDecimal("0.00");
    private static final BigDecimal ONE = BigDecimal.ONE;
    private static final BigDecimal HALF = new BigDecimal("0.5");

    private final EmployeeRepository employeeRepository;
    private final EmployeeSalaryStructureRepository structureRepository;
    private final SalaryRevisionRepository revisionRepository;
    private final SalaryComponentRepository componentRepository;
    private final AttendanceSessionRepository attendanceRepository;
    private final LeaveRequestRepository leaveRepository;
    private final PayrollCalendarSettingsRepository calendarRepository;
    private final PayrollHolidayRepository holidayRepository;
    private final PayrollRunRepository runRepository;
    private final PayrollRecordRepository recordRepository;
    private final SalaryPolicyService policyService;
    private final PayrollAmountCalculator calculator;

    public PayrollGenerationService(
            EmployeeRepository employeeRepository,
            EmployeeSalaryStructureRepository structureRepository,
            SalaryRevisionRepository revisionRepository,
            SalaryComponentRepository componentRepository,
            AttendanceSessionRepository attendanceRepository,
            LeaveRequestRepository leaveRepository,
            PayrollCalendarSettingsRepository calendarRepository,
            PayrollHolidayRepository holidayRepository,
            PayrollRunRepository runRepository,
            PayrollRecordRepository recordRepository,
            SalaryPolicyService policyService,
            PayrollAmountCalculator calculator) {
        this.employeeRepository = employeeRepository;
        this.structureRepository = structureRepository;
        this.revisionRepository = revisionRepository;
        this.componentRepository = componentRepository;
        this.attendanceRepository = attendanceRepository;
        this.leaveRepository = leaveRepository;
        this.calendarRepository = calendarRepository;
        this.holidayRepository = holidayRepository;
        this.runRepository = runRepository;
        this.recordRepository = recordRepository;
        this.policyService = policyService;
        this.calculator = calculator;
    }

    @Transactional
    public PayrollRun generate(int year, int month) {
        YearMonth period;

        try {
            period = YearMonth.of(year, month);
        } catch (RuntimeException ex) {
            throw new IllegalArgumentException(
                    "A valid payroll year and month are required.");
        }

        if (runRepository.existsByPayrollYearAndPayrollMonth(year, month)) {
            throw new IllegalArgumentException(
                    "A payroll run already exists for this month.");
        }

        LocalDate monthStart = period.atDay(1);
        LocalDate monthEnd = period.atEndOfMonth();

        Set<DayOfWeek> weeklyOffs = loadWeeklyOffs();
        Set<LocalDate> holidays = new HashSet<>();

        holidayRepository
                .findByHolidayDateBetweenAndActiveTrueOrderByHolidayDateAsc(
                        monthStart, monthEnd)
                .forEach(h -> holidays.add(h.getHolidayDate()));

        List<LocalDate> scheduledDates = datesBetween(monthStart, monthEnd)
                .stream()
                .filter(d -> !weeklyOffs.contains(d.getDayOfWeek()))
                .filter(d -> !holidays.contains(d))
                .toList();

        if (scheduledDates.isEmpty()) {
            throw new IllegalStateException(
                    "This month has no scheduled payable working days.");
        }

        BigDecimal monthlyScheduledDays =
                BigDecimal.valueOf(scheduledDates.size());

        AttendanceSalaryPolicyResponse attendancePolicy =
                policyService.getAttendancePolicy();

        Map<String, LeaveSalaryPolicyResponse> leavePolicies =
                new HashMap<>();

        for (LeaveSalaryPolicyResponse policy :
                policyService.getLeavePolicies()) {
            leavePolicies.put(
                    normalize(policy.leaveType()), policy);
        }

        Map<String, Employee> employeesByCode = new HashMap<>();
        List<Employee> employees = employeeRepository.findAll()
                .stream()
                .filter(e -> e != null
                        && "EMPLOYEE".equalsIgnoreCase(e.getRole())
                        && hasText(e.getEmployeeId()))
                .filter(e -> overlapsEmployment(e, monthStart, monthEnd))
                .sorted(Comparator.comparing(Employee::getEmployeeId))
                .toList();

        employees.forEach(e ->
                employeesByCode.put(e.getEmployeeId().trim(), e));

        Map<String, Map<LocalDate, DayData>> attendance =
                loadAttendance(
                        monthStart, monthEnd, employeesByCode,
                        attendancePolicy);

        PayrollRun run = new PayrollRun();
        run.setPayrollYear(year);
        run.setPayrollMonth(month);
        run.setStatus("DRAFT");
        run = runRepository.saveAndFlush(run);

        int reviewCount = 0;

        for (Employee employee : employees) {
            PayrollRecord record = calculateEmployee(
                    run,
                    null,
                    employee,
                    monthStart,
                    monthEnd,
                    monthlyScheduledDays,
                    scheduledDates,
                    attendance.getOrDefault(
                            employee.getEmployeeId().trim(), Map.of()),
                    leavePolicies,
                    attendancePolicy);

            recordRepository.save(record);

            if (record.isReviewRequired()) {
                reviewCount++;
            }
        }

        run.setEmployeeCount(employees.size());
        run.setReviewRequiredCount(reviewCount);
        run.setStatus(reviewCount > 0
                ? "REVIEW_REQUIRED"
                : "CALCULATED");

        return runRepository.save(run);
    }

    public PayrollRun recalculate(Long runId) {
        PayrollRun run = runRepository.findById(runId)
                .orElseThrow(() ->
                        new IllegalArgumentException("Payroll run not found."));

        if ("APPROVED".equalsIgnoreCase(run.getStatus())) {
            throw new IllegalStateException(
                    "Approved payroll cannot be recalculated.");
        }

        YearMonth period = YearMonth.of(
                run.getPayrollYear(), run.getPayrollMonth());

        LocalDate monthStart = period.atDay(1);
        LocalDate monthEnd = period.atEndOfMonth();

        Set<DayOfWeek> weeklyOffs = loadWeeklyOffs();
        Set<LocalDate> holidays = new HashSet<>();

        holidayRepository
                .findByHolidayDateBetweenAndActiveTrueOrderByHolidayDateAsc(
                        monthStart, monthEnd)
                .forEach(h -> holidays.add(h.getHolidayDate()));

        List<LocalDate> scheduledDates = datesBetween(monthStart, monthEnd)
                .stream()
                .filter(d -> !weeklyOffs.contains(d.getDayOfWeek()))
                .filter(d -> !holidays.contains(d))
                .toList();

        if (scheduledDates.isEmpty()) {
            throw new IllegalStateException(
                    "This month has no scheduled payable working days.");
        }

        BigDecimal monthlyScheduledDays =
                BigDecimal.valueOf(scheduledDates.size());

        AttendanceSalaryPolicyResponse attendancePolicy =
                policyService.getAttendancePolicy();

        Map<String, LeaveSalaryPolicyResponse> leavePolicies =
                new HashMap<>();

        for (LeaveSalaryPolicyResponse policy :
                policyService.getLeavePolicies()) {
            leavePolicies.put(normalize(policy.leaveType()), policy);
        }

        List<Employee> employees = employeeRepository.findAll()
                .stream()
                .filter(e -> e != null
                        && "EMPLOYEE".equalsIgnoreCase(e.getRole())
                        && hasText(e.getEmployeeId()))
                .filter(e -> overlapsEmployment(e, monthStart, monthEnd))
                .sorted(Comparator.comparing(Employee::getEmployeeId))
                .toList();

        Map<String, Employee> employeesByCode = new HashMap<>();
        employees.forEach(e ->
                employeesByCode.put(e.getEmployeeId().trim(), e));

        Map<String, Map<LocalDate, DayData>> attendance =
                loadAttendance(
                        monthStart, monthEnd, employeesByCode,
                        attendancePolicy);

        List<PayrollRecord> existingRecords =
                recordRepository
                        .findByPayrollRun_IdOrderByEmployeeNameSnapshotAsc(
                                runId);

        Map<String, PayrollRecord> recordsByEmployeeCode = new HashMap<>();
        for (PayrollRecord record : existingRecords) {
            if (hasText(record.getEmployeeIdSnapshot())) {
                recordsByEmployeeCode.put(
                        record.getEmployeeIdSnapshot().trim(), record);
            }
        }

        int reviewCount = 0;

        for (Employee employee : employees) {
            String employeeCode = employee.getEmployeeId().trim();

            PayrollRecord existing =
                    recordsByEmployeeCode.remove(employeeCode);

            PayrollRecord record = calculateEmployee(
                    run,
                    existing,
                    employee,
                    monthStart,
                    monthEnd,
                    monthlyScheduledDays,
                    scheduledDates,
                    attendance.getOrDefault(employeeCode, Map.of()),
                    leavePolicies,
                    attendancePolicy);

            recordRepository.save(record);

            if (record.isReviewRequired()) {
                reviewCount++;
            }
        }

        // Preserve records for employees who are no longer eligible.
        for (PayrollRecord excluded : recordsByEmployeeCode.values()) {
            excluded.setCalculationStatus("EXCLUDED");
            excluded.setReviewRequired(false);
            excluded.setReviewReason(null);
            excluded.setNetAmount(null);
            excluded.setExclusionReason(
                    "Employee is no longer eligible for this payroll period after source-data correction.");
            recordRepository.save(excluded);
        }

        run.setEmployeeCount(employees.size());
        run.setReviewRequiredCount(reviewCount);
        run.setStatus(reviewCount > 0
                ? "REVIEW_REQUIRED"
                : "CALCULATED");

        return runRepository.save(run);
    }

    private PayrollRecord calculateEmployee(
            PayrollRun run,
            PayrollRecord existingRecord,
            Employee employee,
            LocalDate monthStart,
            LocalDate monthEnd,
            BigDecimal monthlyScheduledDays,
            List<LocalDate> scheduledDates,
            Map<LocalDate, DayData> attendance,
            Map<String, LeaveSalaryPolicyResponse> leavePolicies,
            AttendanceSalaryPolicyResponse attendancePolicy) {

        PayrollRecord record = existingRecord == null
                ? new PayrollRecord()
                : existingRecord;

        record.setPayrollRun(run);
        record.setCalculatedAt(LocalDateTime.now(
                java.time.ZoneId.of("Asia/Kolkata")));
        record.setExclusionReason(null);
        record.setEmployee(employee);
        record.setEmployeeIdSnapshot(employee.getEmployeeId());
        record.setEmployeeNameSnapshot(employee.getName());
        record.setEmployeeDepartmentSnapshot(employee.getDepartment());

        LocalDate joiningDate = employee.getJoiningDate() == null
                ? null : employee.getJoiningDate().toLocalDate();

        LocalDate lastWorkingDate = employee.getLastWorkingDate();

        record.setJoiningDateSnapshot(joiningDate);
        record.setLastWorkingDateSnapshot(lastWorkingDate);

        List<String> reviewReasons = new ArrayList<>();

        if (joiningDate == null) {
            reviewReasons.add(
                    "Joining date is missing; employment period cannot be verified.");
        }

        boolean invalidEmploymentDates =
                joiningDate != null
                && lastWorkingDate != null
                && lastWorkingDate.isBefore(joiningDate);

        if (invalidEmploymentDates) {
            reviewReasons.add(
                    "Last working date is before joining date; employment dates need correction.");
        }

        LocalDate employmentStart = joiningDate == null
                ? monthStart
                : max(monthStart, joiningDate);

        LocalDate employmentEnd = lastWorkingDate == null
                ? monthEnd
                : min(monthEnd, lastWorkingDate);

        List<LocalDate> employmentDates = invalidEmploymentDates
                ? List.of()
                : scheduledDates.stream()
                    .filter(d -> !d.isBefore(employmentStart)
                            && !d.isAfter(employmentEnd))
                    .toList();

        List<LeaveRequest> approvedLeaves =
                leaveRepository.findApprovedOverlappingPeriod(
                        employee.getId(), monthStart, monthEnd);

        Map<LocalDate, LeaveDay> leaveDays =
                buildLeaveDays(approvedLeaves, leavePolicies, reviewReasons);

        List<Map<String, Object>> attendanceSnapshot = new ArrayList<>();
        List<Map<String, Object>> leaveSnapshot =
                buildLeaveSnapshot(approvedLeaves);

        Map<Long, SegmentData> segments = new LinkedHashMap<>();
        BigDecimal totalPayableDays = ZERO;
        BigDecimal totalEmploymentDays =
                BigDecimal.valueOf(employmentDates.size());

        // Load the employee's salary structure and revision history once.
        Optional<EmployeeSalaryStructure> structureOptional =
                structureRepository.findByEmployee_Id(employee.getId());

        List<SalaryRevision> employeeRevisions =
                structureOptional
                        .filter(EmployeeSalaryStructure::isActive)
                        .map(structure ->
                                revisionRepository
                                        .findBySalaryStructure_IdOrderByEffectiveFromDesc(
                                                structure.getId()))
                        .orElseGet(List::of);

        for (LocalDate date : employmentDates) {
            DayData day = attendance.getOrDefault(date, new DayData());

            BigDecimal attendanceWeight =
                    attendanceWeight(day, attendancePolicy);
            LeaveDay leave = leaveDays.getOrDefault(date, new LeaveDay());

            if (day.reviewRequired) {
                reviewReasons.add(
                        date + ": attendance requires admin review.");
            }

            if (leave.reviewRequired) {
                reviewReasons.add(
                        date + ": approved leave records need review.");
            }

            BigDecimal paidLeave = leave.reviewRequired
                    ? ZERO : leave.paidDays;

            BigDecimal unpaidLeave = leave.reviewRequired
                    ? ZERO : leave.unpaidDays;

            if (unpaidLeave.compareTo(ZERO) > 0
                    && day.sessionCount > 0) {
                reviewReasons.add(
                        date + ": attendance overlaps approved unpaid leave; admin review required.");
                unpaidLeave = ZERO;
            }

            BigDecimal payable = min(
                    ONE, attendanceWeight.add(paidLeave));

            totalPayableDays = totalPayableDays.add(payable);

            Map<String, Object> attendanceItem = new LinkedHashMap<>();
            attendanceItem.put("date", date.toString());
            attendanceItem.put("minutes", day.totalMinutes);
            attendanceItem.put("sessionCount", day.sessionCount);
            attendanceItem.put("openSessionCount", day.openSessionCount);
            attendanceItem.put("invalidSessionCount", day.invalidSessionCount);
            attendanceItem.put("automaticCheckout", day.automaticCheckout);
            attendanceItem.put("reviewRequired", day.reviewRequired);
            attendanceItem.put("attendanceWeight", attendanceWeight.toPlainString());
            attendanceItem.put("paidLeaveDays", paidLeave.toPlainString());
            attendanceItem.put("unpaidLeaveDays", unpaidLeave.toPlainString());
            attendanceItem.put("payableDays", payable.toPlainString());
            attendanceSnapshot.add(attendanceItem);

            SalaryRevision revision = findRevisionForDate(
                    employeeRevisions, date);

            if (revision == null) {
                reviewReasons.add(
                        date + ": no effective salary revision was found.");
                continue;
            }

            SegmentData segment = segments.computeIfAbsent(
                    revision.getId(),
                    ignored -> new SegmentData(revision));

            segment.employmentDays =
                    segment.employmentDays.add(ONE);
            segment.payableDays =
                    segment.payableDays.add(payable);
            segment.unpaidLeaveDays =
                    segment.unpaidLeaveDays.add(unpaidLeave);
        }

        BigDecimal basicTotal = ZERO;
        BigDecimal earningsTotal = ZERO;
        BigDecimal deductionsTotal = ZERO;
        BigDecimal grossTotal = ZERO;
        BigDecimal unpaidDeductionTotal = ZERO;
        BigDecimal netTotal = ZERO;

        List<Map<String, Object>> salarySnapshot = new ArrayList<>();

        for (SegmentData segment : segments.values()) {
            SalaryRevision revision = segment.revision;

            BigDecimal earnings = ZERO;
            BigDecimal deductions = ZERO;
            List<Map<String, Object>> componentsSnapshot =
                    new ArrayList<>();

            for (SalaryComponent component :
                    componentRepository
                            .findBySalaryRevision_IdOrderByIdAsc(
                                    revision.getId())) {

                componentsSnapshot.add(Map.of(
                        "name", component.getName(),
                        "type", component.getComponentType().name(),
                        "amount", component.getAmount().toPlainString()
                ));

                if (component.getComponentType()
                        == SalaryComponentType.EARNING) {
                    earnings = earnings.add(component.getAmount());
                } else if (component.getComponentType()
                        == SalaryComponentType.DEDUCTION) {
                    deductions = deductions.add(component.getAmount());
                }
            }

            PayrollAmountCalculator.SegmentInput input =
                    new PayrollAmountCalculator.SegmentInput(
                            revision.getCalculationMethod(),
                            revision.getBaseAmount(),
                            earnings,
                            deductions,
                            monthlyScheduledDays,
                            segment.employmentDays,
                            segment.payableDays,
                            segment.unpaidLeaveDays);

            PayrollAmountCalculator.SegmentResult result =
                    calculator.calculate(input);

            basicTotal = basicTotal.add(result.basic());
            earningsTotal = earningsTotal.add(result.earnings());
            deductionsTotal = deductionsTotal.add(result.deductions());
            grossTotal = grossTotal.add(result.gross());
            unpaidDeductionTotal =
                    unpaidDeductionTotal.add(
                            result.unpaidLeaveDeduction());
            netTotal = netTotal.add(result.net());

            Map<String, Object> revisionSnapshot = new LinkedHashMap<>();
            revisionSnapshot.put("revisionNumber",
                    revision.getRevisionNumber());
            revisionSnapshot.put("effectiveFrom",
                    revision.getEffectiveFrom().toString());
            revisionSnapshot.put("effectiveTo",
                    revision.getEffectiveTo() == null
                            ? null : revision.getEffectiveTo().toString());
            revisionSnapshot.put("method",
                    revision.getCalculationMethod().name());
            revisionSnapshot.put("basic", revision.getBaseAmount());
            revisionSnapshot.put("components", componentsSnapshot);
            revisionSnapshot.put("employmentDays",
                    segment.employmentDays.toPlainString());
            revisionSnapshot.put("payableDays",
                    segment.payableDays.toPlainString());
            revisionSnapshot.put("unpaidLeaveDays",
                    segment.unpaidLeaveDays.toPlainString());
            revisionSnapshot.put("calculatedBasic", result.basic());
            revisionSnapshot.put("calculatedEarnings", result.earnings());
            revisionSnapshot.put("calculatedDeductions",
                    result.deductions());
            revisionSnapshot.put("calculatedGross", result.gross());
            revisionSnapshot.put("unpaidLeaveDeduction",
                    result.unpaidLeaveDeduction());

            salarySnapshot.add(revisionSnapshot);
        }

        boolean reviewRequired = !reviewReasons.isEmpty();

        record.setScheduledWorkingDays(totalEmploymentDays);
        record.setPayableDays(totalPayableDays);
        record.setBasicAmount(money(basicTotal));
        record.setEarningAmount(money(earningsTotal));
        record.setDeductionAmount(money(deductionsTotal));
        record.setGrossAmount(money(grossTotal));
        record.setUnpaidLeaveDeduction(money(unpaidDeductionTotal));
        record.setReviewRequired(reviewRequired);
        record.setReviewReason(reviewRequired
                ? String.join(" ", new LinkedHashSet<>(reviewReasons))
                : null);
        record.setCalculationStatus(
                reviewRequired ? "REVIEW_REQUIRED" : "CALCULATED");

        record.setNetAmount(reviewRequired
                ? null : money(netTotal));

        record.setSalarySnapshot(toJson(salarySnapshot));
        record.setAttendanceSnapshot(toJson(attendanceSnapshot));
        record.setLeaveSnapshot(toJson(leaveSnapshot));

        return record;
    }

    private SalaryRevision findRevisionForDate(
            List<SalaryRevision> revisions, LocalDate date) {

        // Revisions are ordered newest effective date first.
        for (SalaryRevision revision : revisions) {
            if (!revision.getEffectiveFrom().isAfter(date)
                    && (revision.getEffectiveTo() == null
                    || !revision.getEffectiveTo().isBefore(date))) {
                return revision;
            }
        }

        return null;
    }

    private Map<LocalDate, LeaveDay> buildLeaveDays(
            List<LeaveRequest> leaves,
            Map<String, LeaveSalaryPolicyResponse> policies,
            List<String> reviewReasons) {

        Map<LocalDate, List<LeaveRequest>> byDate = new HashMap<>();

        for (LeaveRequest leave : leaves) {
            LocalDate start = leave.getStartDate();
            LocalDate end = leave.getEndDate();

            for (LocalDate date = start;
                    !date.isAfter(end);
                    date = date.plusDays(1)) {
                byDate.computeIfAbsent(date, ignored -> new ArrayList<>())
                        .add(leave);
            }
        }

        Map<LocalDate, LeaveDay> result = new HashMap<>();

        for (Map.Entry<LocalDate, List<LeaveRequest>> entry :
                byDate.entrySet()) {

            LeaveDay day = new LeaveDay();
            List<LeaveRequest> requests = entry.getValue();

            if (requests.size() > 1) {
                day.reviewRequired = true;
                result.put(entry.getKey(), day);
                reviewReasons.add(
                        entry.getKey() + ": overlapping approved leave records.");
                continue;
            }

            LeaveRequest leave = requests.get(0);
            LeaveSalaryPolicyResponse policy =
                    policies.get(normalize(leave.getLeaveType()));

            if (policy == null || !policy.active()) {
                day.reviewRequired = true;
            } else {
                BigDecimal weight = leave.isHalfDay() ? HALF : ONE;

                if (policy.paid()) {
                    day.paidDays = weight;
                } else {
                    day.unpaidDays = weight;
                }
            }

            result.put(entry.getKey(), day);
        }

        return result;
    }

    private List<Map<String, Object>> buildLeaveSnapshot(
            List<LeaveRequest> leaves) {

        List<Map<String, Object>> result = new ArrayList<>();

        for (LeaveRequest leave : leaves) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("leaveId", leave.getId());
            item.put("type", leave.getLeaveType());
            item.put("startDate", leave.getStartDate().toString());
            item.put("endDate", leave.getEndDate().toString());
            item.put("halfDay", leave.isHalfDay());
            item.put("status", leave.getStatus());
            item.put("reason", leave.getReason());
            result.add(item);
        }

        return result;
    }

    private Map<String, Map<LocalDate, DayData>> loadAttendance(
            LocalDate monthStart,
            LocalDate monthEnd,
            Map<String, Employee> employees,
            AttendanceSalaryPolicyResponse policy) {

        Map<String, Map<LocalDate, DayData>> result = new HashMap<>();

        LocalDateTime rangeStart = monthStart.atStartOfDay();
        LocalDateTime rangeEnd = monthEnd.plusDays(1).atStartOfDay();

        List<AttendanceSession> sessions =
                attendanceRepository.findSessionsOverlappingRange(
                        rangeStart, rangeEnd);

        for (AttendanceSession session : sessions) {
            if (session == null || session.getCheckIn() == null) {
                continue;
            }

            String employeeCode = session.getEmployee() != null
                    ? session.getEmployee().getEmployeeId()
                    : null;

            if (!hasText(employeeCode)) {
                employeeCode = session.getEmployeeIdSnapshot();
            }

            if (!hasText(employeeCode)) {
                continue;
            }

            employeeCode = employeeCode.trim();
            Employee employee = employees.get(employeeCode);

            if (employee == null) {
                continue;
            }

            Map<LocalDate, DayData> employeeDays =
                    result.computeIfAbsent(
                            employeeCode, ignored -> new HashMap<>());

            LocalDate lastWorkingDate = employee.getLastWorkingDate();
            LocalDate joiningDate = employee.getJoiningDate() == null
                    ? null : employee.getJoiningDate().toLocalDate();

            LocalDateTime start = session.getCheckIn();
            LocalDateTime end = session.getCheckOut();

            if (end == null) {
                LocalDate openStart = max(
                        monthStart, start.toLocalDate());
                LocalDate openEnd = monthEnd;

                if (lastWorkingDate != null) {
                    openEnd = min(openEnd, lastWorkingDate);
                }

                for (LocalDate date = openStart;
                        !date.isAfter(openEnd);
                        date = date.plusDays(1)) {
                    if (joiningDate != null && date.isBefore(joiningDate)) {
                        continue;
                    }
                    DayData day = employeeDays.computeIfAbsent(
                            date, ignored -> new DayData());
                    day.sessionCount++;
                    day.openSessionCount++;
                    day.reviewRequired = true;
                }
                continue;
            }

            boolean automatic =
                    "AUTOMATIC".equalsIgnoreCase(
                            session.getCheckOutType());

            if (!end.isAfter(start)) {
                LocalDate date = start.toLocalDate().isBefore(monthStart)
                        ? monthStart : start.toLocalDate();

                if (!date.isAfter(monthEnd)
                        && withinEmployment(date, joiningDate, lastWorkingDate)) {
                    DayData day = employeeDays.computeIfAbsent(
                            date, ignored -> new DayData());
                    day.sessionCount++;
                    day.invalidSessionCount++;
                    day.automaticCheckout |= automatic;
                    day.reviewRequired = true;
                }
                continue;
            }

            LocalDateTime clippedStart =
                    start.isBefore(rangeStart) ? rangeStart : start;
            LocalDateTime clippedEnd =
                    end.isAfter(rangeEnd) ? rangeEnd : end;

            while (clippedStart.isBefore(clippedEnd)) {
                LocalDate date = clippedStart.toLocalDate();
                LocalDateTime midnight =
                        date.plusDays(1).atStartOfDay();
                LocalDateTime segmentEnd =
                        clippedEnd.isBefore(midnight)
                                ? clippedEnd : midnight;

                if (withinEmployment(date, joiningDate, lastWorkingDate)) {
                    DayData day = employeeDays.computeIfAbsent(
                            date, ignored -> new DayData());
                    day.sessionCount++;
                    day.intervals.add(
                            new TimeInterval(clippedStart, segmentEnd));
                    day.automaticCheckout |= automatic;

                    if (automatic
                            && policy.automaticCheckoutRequiresReview()) {
                        day.reviewRequired = true;
                    }
                }

                clippedStart = segmentEnd;
            }
        }

        for (Map<LocalDate, DayData> days : result.values()) {
            for (DayData day : days.values()) {
                day.totalMinutes = calculateUnionMinutes(day.intervals);
            }
        }

        return result;
    }

    private BigDecimal attendanceWeight(
            DayData day,
            AttendanceSalaryPolicyResponse policy) {

        if (day.reviewRequired) {
            return ZERO;
        }

        if (day.totalMinutes >= policy.fullDayMinimumMinutes()) {
            return ONE;
        }

        if (day.totalMinutes >= policy.halfDayMinimumMinutes()) {
            return HALF;
        }

        return ZERO;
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
                total += Duration.between(
                        currentStart, currentEnd).toMinutes();
                currentStart = next.start();
                currentEnd = next.end();
            }
        }

        return total + Duration.between(
                currentStart, currentEnd).toMinutes();
    }

    private Set<DayOfWeek> loadWeeklyOffs() {
        Set<DayOfWeek> result = new HashSet<>();

        calendarRepository.findById(1L).ifPresent(settings -> {
            String configured = settings.getWeeklyOffDays();

            if (configured == null || configured.isBlank()) {
                return;
            }

            for (String value : configured.split(",")) {
                try {
                    result.add(DayOfWeek.valueOf(value.trim()));
                } catch (IllegalArgumentException ex) {
                    throw new IllegalStateException(
                            "Stored weekly-off configuration is invalid.", ex);
                }
            }
        });

        return result;
    }

    private boolean overlapsEmployment(
            Employee employee, LocalDate start, LocalDate end) {

        if (employee.getJoiningDate() != null
                && employee.getJoiningDate().toLocalDate().isAfter(end)) {
            return false;
        }

        return employee.getLastWorkingDate() == null
                || !employee.getLastWorkingDate().isBefore(start);
    }

    private boolean withinEmployment(
            LocalDate date,
            LocalDate joiningDate,
            LocalDate lastWorkingDate) {

        return (joiningDate == null || !date.isBefore(joiningDate))
                && (lastWorkingDate == null
                    || !date.isAfter(lastWorkingDate));
    }

    private List<LocalDate> datesBetween(
            LocalDate start, LocalDate end) {
        List<LocalDate> result = new ArrayList<>();
        for (LocalDate date = start;
                !date.isAfter(end);
                date = date.plusDays(1)) {
            result.add(date);
        }
        return result;
    }

    private String toJson(Object value) {
        StringBuilder json = new StringBuilder();
        appendJson(json, value);
        return json.toString();
    }

    private void appendJson(StringBuilder out, Object value) {
        if (value == null) {
            out.append("null");
        } else if (value instanceof String
                || value instanceof Character
                || value instanceof LocalDate
                || value instanceof LocalDateTime
                || value instanceof Enum<?>) {
            appendJsonString(out, value.toString());
        } else if (value instanceof Number
                || value instanceof Boolean) {
            out.append(value);
        } else if (value instanceof Map<?, ?> map) {
            out.append('{');
            boolean first = true;
            for (Map.Entry<?, ?> entry : map.entrySet()) {
                if (!first) out.append(',');
                appendJsonString(out, String.valueOf(entry.getKey()));
                out.append(':');
                appendJson(out, entry.getValue());
                first = false;
            }
            out.append('}');
        } else if (value instanceof Iterable<?> items) {
            out.append('[');
            boolean first = true;
            for (Object item : items) {
                if (!first) out.append(',');
                appendJson(out, item);
                first = false;
            }
            out.append(']');
        } else {
            appendJsonString(out, value.toString());
        }
    }

    private void appendJsonString(StringBuilder out, String value) {
        out.append('"');
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            switch (c) {
                case '"' -> out.append("\\\"");
                case '\\' -> out.append("\\\\");
                case '\b' -> out.append("\\b");
                case '\f' -> out.append("\\f");
                case '\n' -> out.append("\\n");
                case '\r' -> out.append("\\r");
                case '\t' -> out.append("\\t");
                default -> {
                    if (c < 0x20) {
                        out.append(String.format("\\u%04x", (int) c));
                    } else {
                        out.append(c);
                    }
                }
            }
        }
        out.append('"');
    }

    private String normalize(String value) {
        return value == null ? "" : value.trim().toUpperCase(Locale.ROOT);
    }

    private boolean hasText(String value) {
        return value != null && !value.isBlank();
    }

    private LocalDate min(LocalDate a, LocalDate b) {
        return a.isBefore(b) ? a : b;
    }

    private LocalDate max(LocalDate a, LocalDate b) {
        return a.isAfter(b) ? a : b;
    }

    private BigDecimal min(BigDecimal a, BigDecimal b) {
        return a.compareTo(b) <= 0 ? a : b;
    }

    private BigDecimal money(BigDecimal value) {
        return value.setScale(2, java.math.RoundingMode.HALF_UP);
    }

    private static class SegmentData {
        private final SalaryRevision revision;
        private BigDecimal employmentDays = ZERO;
        private BigDecimal payableDays = ZERO;
        private BigDecimal unpaidLeaveDays = ZERO;

        private SegmentData(SalaryRevision revision) {
            this.revision = revision;
        }
    }

    private static class LeaveDay {
        private BigDecimal paidDays = ZERO;
        private BigDecimal unpaidDays = ZERO;
        private boolean reviewRequired;
    }

    private static class DayData {
        private final List<TimeInterval> intervals = new ArrayList<>();
        private int sessionCount;
        private int openSessionCount;
        private int invalidSessionCount;
        private long totalMinutes;
        private boolean automaticCheckout;
        private boolean reviewRequired;
    }

    private record TimeInterval(
            LocalDateTime start, LocalDateTime end) {
    }
}
