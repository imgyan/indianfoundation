package com.attendance.service;

import com.attendance.dto.AttendanceSalaryPolicyResponse;
import com.attendance.dto.LeaveSalaryPolicyResponse;
import com.attendance.entity.*;
import com.attendance.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class PayrollGenerationServiceTest {

    private EmployeeRepository employeeRepository;
    private EmployeeSalaryStructureRepository structureRepository;
    private SalaryRevisionRepository revisionRepository;
    private SalaryComponentRepository componentRepository;
    private AttendanceSessionRepository attendanceRepository;
    private LeaveRequestRepository leaveRepository;
    private PayrollCalendarSettingsRepository calendarRepository;
    private PayrollHolidayRepository holidayRepository;
    private PayrollRunRepository runRepository;
    private PayrollRecordRepository recordRepository;
    private SalaryPolicyService policyService;

    private PayrollGenerationService service;

    private final LocalDate monthStart = LocalDate.of(2026, 12, 1);
    private Employee employee;
    private SalaryRevision revision;

    @BeforeEach
    void setUp() {
        employeeRepository = mock(EmployeeRepository.class);
        structureRepository = mock(EmployeeSalaryStructureRepository.class);
        revisionRepository = mock(SalaryRevisionRepository.class);
        componentRepository = mock(SalaryComponentRepository.class);
        attendanceRepository = mock(AttendanceSessionRepository.class);
        leaveRepository = mock(LeaveRequestRepository.class);
        calendarRepository = mock(PayrollCalendarSettingsRepository.class);
        holidayRepository = mock(PayrollHolidayRepository.class);
        runRepository = mock(PayrollRunRepository.class);
        recordRepository = mock(PayrollRecordRepository.class);
        policyService = mock(SalaryPolicyService.class);

        service = new PayrollGenerationService(
                employeeRepository,
                structureRepository,
                revisionRepository,
                componentRepository,
                attendanceRepository,
                leaveRepository,
                calendarRepository,
                holidayRepository,
                runRepository,
                recordRepository,
                policyService,
                new PayrollAmountCalculator()
        );

        employee = new Employee();
        employee.setId(100L);
        employee.setEmployeeId("EMP100");
        employee.setName("Test Employee");
        employee.setDepartment("Accounts");
        employee.setRole("EMPLOYEE");
        employee.setActive(true);
        employee.setJoiningDate(monthStart.atStartOfDay());

        EmployeeSalaryStructure structure =
                mock(EmployeeSalaryStructure.class);
        when(structure.getId()).thenReturn(10L);
        when(structure.isActive()).thenReturn(true);

        revision = mock(SalaryRevision.class);
        when(revision.getId()).thenReturn(20L);
        when(revision.getRevisionNumber()).thenReturn(1);
        when(revision.getEffectiveFrom()).thenReturn(monthStart);
        when(revision.getEffectiveTo()).thenReturn(null);
        when(revision.getCalculationMethod())
                .thenReturn(SalaryCalculationMethod.FIXED_MONTHLY);
        when(revision.getBaseAmount()).thenReturn(new BigDecimal("20000.00"));

        when(runRepository.existsByPayrollYearAndPayrollMonth(2026, 12))
                .thenReturn(false);
        when(runRepository.saveAndFlush(any(PayrollRun.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        when(runRepository.save(any(PayrollRun.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        when(employeeRepository.findAll()).thenReturn(List.of(employee));
        when(calendarRepository.findById(1L)).thenReturn(Optional.empty());
        when(holidayRepository
                .findByHolidayDateBetweenAndActiveTrueOrderByHolidayDateAsc(
                        monthStart, monthStart.withDayOfMonth(31)))
                .thenReturn(List.of());

        when(policyService.getAttendancePolicy()).thenReturn(
                new AttendanceSalaryPolicyResponse(480, 240, true, null));
        when(policyService.getLeavePolicies()).thenReturn(List.of());

        when(attendanceRepository.findSessionsOverlappingRange(
                monthStart.atStartOfDay(),
                monthStart.withDayOfMonth(31).plusDays(1).atStartOfDay()))
                .thenReturn(List.of());

        when(leaveRepository.findApprovedOverlappingPeriod(
                100L, monthStart, monthStart.withDayOfMonth(31)))
                .thenReturn(List.of());

        when(structureRepository.findByEmployee_Id(100L))
                .thenReturn(Optional.of(structure));

        when(revisionRepository
                .findBySalaryStructure_IdOrderByEffectiveFromDesc(10L))
                .thenReturn(List.of(revision));

        when(componentRepository.findBySalaryRevision_IdOrderByIdAsc(20L))
                .thenReturn(List.of());

        when(recordRepository.save(any(PayrollRecord.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    void fixedMonthlyShouldPayFullSalaryDespiteOrdinaryMissingAttendance() {
        service.generate(2026, 12);

        ArgumentCaptor<PayrollRecord> captor =
                ArgumentCaptor.forClass(PayrollRecord.class);

        verify(recordRepository).save(captor.capture());

        PayrollRecord record = captor.getValue();

        assertEquals("EMP100", record.getEmployeeIdSnapshot());
        assertEquals("CALCULATED", record.getCalculationStatus());
        assertFalse(record.isReviewRequired());

        assertEquals(0, new BigDecimal("20000.00")
                .compareTo(record.getBasicAmount()));
        assertEquals(0, new BigDecimal("20000.00")
                .compareTo(record.getGrossAmount()));
        assertEquals(0, new BigDecimal("20000.00")
                .compareTo(record.getNetAmount()));

        assertEquals(0, BigDecimal.ZERO
                .compareTo(record.getPayableDays()));

        assertNotNull(record.getSalarySnapshot());
        assertNotNull(record.getAttendanceSnapshot());
        assertNotNull(record.getLeaveSnapshot());
    }

    @Test
    void automaticCheckoutShouldRequireReviewAndKeepNetAmountNull() {
        AttendanceSession session = new AttendanceSession();
        session.setEmployee(employee);
        session.setEmployeeIdSnapshot("EMP100");
        session.setCheckIn(LocalDateTime.of(2026, 12, 1, 9, 0));
        session.setCheckOut(LocalDateTime.of(2026, 12, 1, 17, 0));
        session.setCheckOutType("AUTOMATIC");

        when(attendanceRepository.findSessionsOverlappingRange(
                monthStart.atStartOfDay(),
                monthStart.withDayOfMonth(31).plusDays(1).atStartOfDay()))
                .thenReturn(List.of(session));

        service.generate(2026, 12);

        ArgumentCaptor<PayrollRecord> captor =
                ArgumentCaptor.forClass(PayrollRecord.class);

        verify(recordRepository).save(captor.capture());

        PayrollRecord record = captor.getValue();

        assertTrue(record.isReviewRequired());
        assertEquals("REVIEW_REQUIRED", record.getCalculationStatus());
        assertNull(record.getNetAmount());
        assertNotNull(record.getReviewReason());
        assertTrue(record.getReviewReason().contains("attendance"));
        assertTrue(record.getAttendanceSnapshot()
                .contains("\"automaticCheckout\":true"));
    }

    @Test
    void duplicatePayrollMonthShouldBeRejectedBeforeCreatingRecords() {
        when(runRepository.existsByPayrollYearAndPayrollMonth(2026, 12))
                .thenReturn(true);

        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> service.generate(2026, 12));

        assertTrue(exception.getMessage().contains("already exists"));
        verify(runRepository, never()).saveAndFlush(any(PayrollRun.class));
        verify(recordRepository, never()).save(any(PayrollRecord.class));
    }

    @Test
    void monthlyProrationShouldPayOnlyForFullAttendanceDays() {
        when(revision.getCalculationMethod())
                .thenReturn(SalaryCalculationMethod.MONTHLY_PRORATION);

        AttendanceSession session = new AttendanceSession();
        session.setEmployee(employee);
        session.setEmployeeIdSnapshot("EMP100");
        session.setCheckIn(LocalDateTime.of(2026, 12, 1, 9, 0));
        session.setCheckOut(LocalDateTime.of(2026, 12, 1, 17, 0));
        session.setCheckOutType("MANUAL");

        when(attendanceRepository.findSessionsOverlappingRange(
                monthStart.atStartOfDay(),
                monthStart.withDayOfMonth(31).plusDays(1).atStartOfDay()))
                .thenReturn(List.of(session));

        service.generate(2026, 12);

        ArgumentCaptor<PayrollRecord> captor =
                ArgumentCaptor.forClass(PayrollRecord.class);
        verify(recordRepository).save(captor.capture());

        PayrollRecord record = captor.getValue();

        assertFalse(record.isReviewRequired());
        assertEquals(0, BigDecimal.ONE.compareTo(record.getPayableDays()));
        assertEquals(0, new BigDecimal("645.16")
                .compareTo(record.getGrossAmount()));
        assertEquals(0, new BigDecimal("645.16")
                .compareTo(record.getNetAmount()));
    }

    @Test
    void dailyWageShouldMultiplyDailyBasicSalaryByPayableDays() {
        when(revision.getCalculationMethod())
                .thenReturn(SalaryCalculationMethod.DAILY_WAGE);
        when(revision.getBaseAmount())
                .thenReturn(new BigDecimal("1000.00"));

        AttendanceSession session = new AttendanceSession();
        session.setEmployee(employee);
        session.setEmployeeIdSnapshot("EMP100");
        session.setCheckIn(LocalDateTime.of(2026, 12, 1, 9, 0));
        session.setCheckOut(LocalDateTime.of(2026, 12, 1, 17, 0));
        session.setCheckOutType("MANUAL");

        when(attendanceRepository.findSessionsOverlappingRange(
                monthStart.atStartOfDay(),
                monthStart.withDayOfMonth(31).plusDays(1).atStartOfDay()))
                .thenReturn(List.of(session));

        service.generate(2026, 12);

        ArgumentCaptor<PayrollRecord> captor =
                ArgumentCaptor.forClass(PayrollRecord.class);
        verify(recordRepository).save(captor.capture());

        PayrollRecord record = captor.getValue();

        assertFalse(record.isReviewRequired());
        assertEquals(0, BigDecimal.ONE.compareTo(record.getPayableDays()));
        assertEquals(0, new BigDecimal("1000.00")
                .compareTo(record.getGrossAmount()));
        assertEquals(0, new BigDecimal("1000.00")
                .compareTo(record.getNetAmount()));
    }

    @Test
    void fixedMonthlyShouldProrateForMidMonthJoining() {
        employee.setJoiningDate(
                LocalDate.of(2026, 12, 16).atStartOfDay());

        service.generate(2026, 12);

        ArgumentCaptor<PayrollRecord> captor =
                ArgumentCaptor.forClass(PayrollRecord.class);
        verify(recordRepository).save(captor.capture());

        PayrollRecord record = captor.getValue();

        assertFalse(record.isReviewRequired());
        assertEquals(0, new BigDecimal("16.00")
                .compareTo(record.getScheduledWorkingDays()));
        assertEquals(0, new BigDecimal("10322.58")
                .compareTo(record.getGrossAmount()));
        assertEquals(0, new BigDecimal("10322.58")
                .compareTo(record.getNetAmount()));
    }


    @Test
    void paidLeaveShouldCountAsPayableDayForMonthlyProration() {
        when(revision.getCalculationMethod())
                .thenReturn(SalaryCalculationMethod.MONTHLY_PRORATION);

        LeaveRequest leave = approvedLeave(
                "CASUAL", LocalDate.of(2026, 12, 1), false);

        when(leaveRepository.findApprovedOverlappingPeriod(
                100L, monthStart, monthStart.withDayOfMonth(31)))
                .thenReturn(List.of(leave));

        when(policyService.getLeavePolicies()).thenReturn(List.of(
                new LeaveSalaryPolicyResponse("CASUAL", true, true, null)));

        service.generate(2026, 12);

        ArgumentCaptor<PayrollRecord> captor =
                ArgumentCaptor.forClass(PayrollRecord.class);
        verify(recordRepository).save(captor.capture());

        PayrollRecord record = captor.getValue();

        assertFalse(record.isReviewRequired());
        assertEquals(0, BigDecimal.ONE.compareTo(record.getPayableDays()));
        assertEquals(0, new BigDecimal("645.16")
                .compareTo(record.getGrossAmount()));
        assertEquals(0, new BigDecimal("645.16")
                .compareTo(record.getNetAmount()));
        assertTrue(record.getLeaveSnapshot().contains("CASUAL"));
    }

    @Test
    void unpaidLeaveShouldBeDeductedFromFixedMonthlySalary() {
        LeaveRequest leave = approvedLeave(
                "OTHER", LocalDate.of(2026, 12, 1), false);

        when(leaveRepository.findApprovedOverlappingPeriod(
                100L, monthStart, monthStart.withDayOfMonth(31)))
                .thenReturn(List.of(leave));

        when(policyService.getLeavePolicies()).thenReturn(List.of(
                new LeaveSalaryPolicyResponse("OTHER", false, true, null)));

        service.generate(2026, 12);

        ArgumentCaptor<PayrollRecord> captor =
                ArgumentCaptor.forClass(PayrollRecord.class);
        verify(recordRepository).save(captor.capture());

        PayrollRecord record = captor.getValue();

        assertFalse(record.isReviewRequired());
        assertEquals(0, new BigDecimal("645.16")
                .compareTo(record.getUnpaidLeaveDeduction()));
        assertEquals(0, new BigDecimal("19354.84")
                .compareTo(record.getNetAmount()));
        assertEquals(0, BigDecimal.ZERO
                .compareTo(record.getPayableDays()));
    }

    @Test
    void halfDayPaidLeaveShouldCountAsHalfPayableDay() {
        when(revision.getCalculationMethod())
                .thenReturn(SalaryCalculationMethod.MONTHLY_PRORATION);

        LeaveRequest leave = approvedLeave(
                "CASUAL", LocalDate.of(2026, 12, 1), true);

        when(leaveRepository.findApprovedOverlappingPeriod(
                100L, monthStart, monthStart.withDayOfMonth(31)))
                .thenReturn(List.of(leave));

        when(policyService.getLeavePolicies()).thenReturn(List.of(
                new LeaveSalaryPolicyResponse("CASUAL", true, true, null)));

        service.generate(2026, 12);

        ArgumentCaptor<PayrollRecord> captor =
                ArgumentCaptor.forClass(PayrollRecord.class);
        verify(recordRepository).save(captor.capture());

        PayrollRecord record = captor.getValue();

        assertFalse(record.isReviewRequired());
        assertEquals(0, new BigDecimal("0.50")
                .compareTo(record.getPayableDays()));
        assertEquals(0, new BigDecimal("322.58")
                .compareTo(record.getGrossAmount()));
        assertEquals(0, new BigDecimal("322.58")
                .compareTo(record.getNetAmount()));
    }

    @Test
    void salaryRevisionDuringMonthShouldSplitMonthlySalaryByEffectiveDates() {
        SalaryRevision secondRevision = mock(SalaryRevision.class);
        LocalDate revisionDate = LocalDate.of(2026, 12, 16);

        when(secondRevision.getId()).thenReturn(21L);
        when(secondRevision.getRevisionNumber()).thenReturn(2);
        when(secondRevision.getEffectiveFrom()).thenReturn(revisionDate);
        when(secondRevision.getEffectiveTo()).thenReturn(null);
        when(secondRevision.getCalculationMethod())
                .thenReturn(SalaryCalculationMethod.FIXED_MONTHLY);
        when(secondRevision.getBaseAmount())
                .thenReturn(new BigDecimal("30000.00"));

        when(revision.getEffectiveTo())
                .thenReturn(LocalDate.of(2026, 12, 15));

        when(revisionRepository
                .findBySalaryStructure_IdOrderByEffectiveFromDesc(10L))
                .thenReturn(List.of(secondRevision, revision));

        when(componentRepository.findBySalaryRevision_IdOrderByIdAsc(21L))
                .thenReturn(List.of());

        service.generate(2026, 12);

        ArgumentCaptor<PayrollRecord> captor =
                ArgumentCaptor.forClass(PayrollRecord.class);
        verify(recordRepository).save(captor.capture());

        PayrollRecord record = captor.getValue();

        assertFalse(record.isReviewRequired());
        assertEquals(0, new BigDecimal("25161.29")
                .compareTo(record.getGrossAmount()));
        assertEquals(0, new BigDecimal("25161.29")
                .compareTo(record.getNetAmount()));
        assertTrue(record.getSalarySnapshot().contains("\"revisionNumber\":1"));
        assertTrue(record.getSalarySnapshot().contains("\"revisionNumber\":2"));
    }

    private LeaveRequest approvedLeave(
            String type, LocalDate date, boolean halfDay) {
        LeaveRequest leave = new LeaveRequest();
        leave.setId(500L);
        leave.setLeaveType(type);
        leave.setStartDate(date);
        leave.setEndDate(date);
        leave.setHalfDay(halfDay);
        leave.setStatus("APPROVED");
        leave.setReason("Test leave");
        return leave;
    }


    @Test
    void halfDayAttendanceAndHalfDayPaidLeaveShouldBeCappedAtOneDay() {
        when(revision.getCalculationMethod())
                .thenReturn(SalaryCalculationMethod.MONTHLY_PRORATION);

        AttendanceSession session = new AttendanceSession();
        session.setEmployee(employee);
        session.setEmployeeIdSnapshot("EMP100");
        session.setCheckIn(LocalDateTime.of(2026, 12, 1, 9, 0));
        session.setCheckOut(LocalDateTime.of(2026, 12, 1, 13, 0));
        session.setCheckOutType("MANUAL");

        when(attendanceRepository.findSessionsOverlappingRange(
                monthStart.atStartOfDay(),
                monthStart.withDayOfMonth(31).plusDays(1).atStartOfDay()))
                .thenReturn(List.of(session));

        LeaveRequest leave = approvedLeave(
                "CASUAL", LocalDate.of(2026, 12, 1), true);

        when(leaveRepository.findApprovedOverlappingPeriod(
                100L, monthStart, monthStart.withDayOfMonth(31)))
                .thenReturn(List.of(leave));

        when(policyService.getLeavePolicies()).thenReturn(List.of(
                new LeaveSalaryPolicyResponse("CASUAL", true, true, null)));

        service.generate(2026, 12);

        ArgumentCaptor<PayrollRecord> captor =
                ArgumentCaptor.forClass(PayrollRecord.class);
        verify(recordRepository).save(captor.capture());

        PayrollRecord record = captor.getValue();

        assertFalse(record.isReviewRequired());
        assertEquals(0, BigDecimal.ONE.compareTo(record.getPayableDays()));
        assertEquals(0, new BigDecimal("645.16")
                .compareTo(record.getGrossAmount()));
        assertEquals(0, new BigDecimal("645.16")
                .compareTo(record.getNetAmount()));
    }

    @Test
    void attendanceOverlappingUnpaidLeaveShouldRequireAdminReview() {
        AttendanceSession session = new AttendanceSession();
        session.setEmployee(employee);
        session.setEmployeeIdSnapshot("EMP100");
        session.setCheckIn(LocalDateTime.of(2026, 12, 1, 9, 0));
        session.setCheckOut(LocalDateTime.of(2026, 12, 1, 17, 0));
        session.setCheckOutType("MANUAL");

        when(attendanceRepository.findSessionsOverlappingRange(
                monthStart.atStartOfDay(),
                monthStart.withDayOfMonth(31).plusDays(1).atStartOfDay()))
                .thenReturn(List.of(session));

        LeaveRequest leave = approvedLeave(
                "OTHER", LocalDate.of(2026, 12, 1), false);

        when(leaveRepository.findApprovedOverlappingPeriod(
                100L, monthStart, monthStart.withDayOfMonth(31)))
                .thenReturn(List.of(leave));

        when(policyService.getLeavePolicies()).thenReturn(List.of(
                new LeaveSalaryPolicyResponse("OTHER", false, true, null)));

        service.generate(2026, 12);

        ArgumentCaptor<PayrollRecord> captor =
                ArgumentCaptor.forClass(PayrollRecord.class);
        verify(recordRepository).save(captor.capture());

        PayrollRecord record = captor.getValue();

        assertTrue(record.isReviewRequired());
        assertEquals("REVIEW_REQUIRED", record.getCalculationStatus());
        assertNull(record.getNetAmount());
        assertTrue(record.getReviewReason().contains(
                "attendance overlaps approved unpaid leave"));
    }



    @Test
    void recalculationShouldRefreshExistingRecordAndRunCounts() {
        PayrollRun run = new PayrollRun();
        run.setPayrollYear(2026);
        run.setPayrollMonth(12);
        run.setStatus("REVIEW_REQUIRED");

        PayrollRecord existing = new PayrollRecord();
        existing.setPayrollRun(run);
        existing.setEmployeeIdSnapshot("EMP100");
        existing.setEmployeeNameSnapshot("Old Employee Name");
        existing.setReviewRequired(true);
        existing.setReviewReason("Old review reason");
        existing.setNetAmount(null);

        when(runRepository.findById(1L)).thenReturn(Optional.of(run));
        when(recordRepository
                .findByPayrollRun_IdOrderByEmployeeNameSnapshotAsc(1L))
                .thenReturn(List.of(existing));

        PayrollRun updated = service.recalculate(1L);

        assertSame(run, updated);
        assertEquals("CALCULATED", updated.getStatus());
        assertEquals(1, updated.getEmployeeCount());
        assertEquals(0, updated.getReviewRequiredCount());

        verify(recordRepository).save(existing);
        assertEquals("Test Employee", existing.getEmployeeNameSnapshot());
        assertEquals("CALCULATED", existing.getCalculationStatus());
        assertFalse(existing.isReviewRequired());
        assertNull(existing.getReviewReason());
        assertNull(existing.getExclusionReason());
        assertEquals(0, new BigDecimal("20000.00")
                .compareTo(existing.getNetAmount()));
        assertNotNull(existing.getCalculatedAt());
    }

    @Test
    void recalculationShouldExcludeEmployeesNoLongerEligible() {
        PayrollRun run = new PayrollRun();
        run.setPayrollYear(2026);
        run.setPayrollMonth(12);
        run.setStatus("CALCULATED");

        PayrollRecord existing = new PayrollRecord();
        existing.setPayrollRun(run);
        existing.setEmployeeIdSnapshot("EMP-OLD");
        existing.setEmployeeNameSnapshot("Former Employee");
        existing.setNetAmount(new BigDecimal("15000.00"));

        when(runRepository.findById(1L)).thenReturn(Optional.of(run));
        when(employeeRepository.findAll()).thenReturn(List.of());
        when(recordRepository
                .findByPayrollRun_IdOrderByEmployeeNameSnapshotAsc(1L))
                .thenReturn(List.of(existing));

        PayrollRun updated = service.recalculate(1L);

        assertEquals(0, updated.getEmployeeCount());
        assertEquals(0, updated.getReviewRequiredCount());
        assertEquals("CALCULATED", updated.getStatus());

        assertEquals("EXCLUDED", existing.getCalculationStatus());
        assertNull(existing.getNetAmount());
        assertFalse(existing.isReviewRequired());
        assertNotNull(existing.getExclusionReason());
        assertTrue(existing.getExclusionReason().contains("no longer eligible"));

        verify(recordRepository).save(existing);
    }

    @Test
    void recalculationShouldKeepNetAmountNullForUnresolvedAttendance() {
        PayrollRun run = new PayrollRun();
        run.setPayrollYear(2026);
        run.setPayrollMonth(12);
        run.setStatus("CALCULATED");

        PayrollRecord existing = new PayrollRecord();
        existing.setPayrollRun(run);
        existing.setEmployeeIdSnapshot("EMP100");
        existing.setEmployeeNameSnapshot("Test Employee");

        AttendanceSession session = new AttendanceSession();
        session.setEmployee(employee);
        session.setEmployeeIdSnapshot("EMP100");
        session.setCheckIn(LocalDateTime.of(2026, 12, 1, 9, 0));
        session.setCheckOut(LocalDateTime.of(2026, 12, 1, 17, 0));
        session.setCheckOutType("AUTOMATIC");

        when(runRepository.findById(1L)).thenReturn(Optional.of(run));
        when(recordRepository
                .findByPayrollRun_IdOrderByEmployeeNameSnapshotAsc(1L))
                .thenReturn(List.of(existing));
        when(attendanceRepository.findSessionsOverlappingRange(
                monthStart.atStartOfDay(),
                monthStart.withDayOfMonth(31).plusDays(1).atStartOfDay()))
                .thenReturn(List.of(session));

        PayrollRun updated = service.recalculate(1L);

        assertEquals("REVIEW_REQUIRED", updated.getStatus());
        assertEquals(1, updated.getEmployeeCount());
        assertEquals(1, updated.getReviewRequiredCount());

        assertTrue(existing.isReviewRequired());
        assertEquals("REVIEW_REQUIRED", existing.getCalculationStatus());
        assertNull(existing.getNetAmount());
        assertNotNull(existing.getReviewReason());
        assertTrue(existing.getReviewReason().contains("attendance"));
    }

    @Test
    void approvedPayrollShouldRejectRecalculation() {
        PayrollRun run = new PayrollRun();
        run.setPayrollYear(2026);
        run.setPayrollMonth(12);
        run.setStatus("APPROVED");

        when(runRepository.findById(1L)).thenReturn(Optional.of(run));

        IllegalStateException exception = assertThrows(
                IllegalStateException.class,
                () -> service.recalculate(1L));

        assertTrue(exception.getMessage().contains("Approved payroll"));
        verify(recordRepository, never())
                .findByPayrollRun_IdOrderByEmployeeNameSnapshotAsc(anyLong());
        verify(recordRepository, never()).save(any(PayrollRecord.class));
    }

}
