package com.attendance.service;

import com.attendance.dto.*;
import com.attendance.entity.*;
import com.attendance.repository.*;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.DayOfWeek;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class SalaryPolicyService {

    private static final Long SETTINGS_ID = 1L;

    private static final List<String> LEAVE_TYPES =
            List.of("CASUAL", "SICK", "EARNED", "OTHER");

    private final PayrollCalendarSettingsRepository calendarRepository;
    private final PayrollHolidayRepository holidayRepository;
    private final LeaveSalaryPolicyRepository leavePolicyRepository;
    private final AttendanceSalaryPolicyRepository attendancePolicyRepository;

    public SalaryPolicyService(
            PayrollCalendarSettingsRepository calendarRepository,
            PayrollHolidayRepository holidayRepository,
            LeaveSalaryPolicyRepository leavePolicyRepository,
            AttendanceSalaryPolicyRepository attendancePolicyRepository) {
        this.calendarRepository = calendarRepository;
        this.holidayRepository = holidayRepository;
        this.leavePolicyRepository = leavePolicyRepository;
        this.attendancePolicyRepository = attendancePolicyRepository;
    }

    @Transactional
    public PayrollCalendarSettingsResponse getCalendarSettings() {
        PayrollCalendarSettings settings = calendarRepository
                .findById(SETTINGS_ID)
                .orElseGet(() -> {
                    PayrollCalendarSettings created =
                            new PayrollCalendarSettings();
                    created.setId(SETTINGS_ID);
                    created.setWeeklyOffDays("");
                    return calendarRepository.save(created);
                });

        return toCalendarResponse(settings);
    }

    @Transactional
    public PayrollCalendarSettingsResponse updateCalendarSettings(
            PayrollCalendarSettingsRequest request) {

        if (request == null || request.weeklyOffDays() == null) {
            throw new IllegalArgumentException(
                    "Weekly-off days are required.");
        }

        String days = request.weeklyOffDays().stream()
                .sorted(Comparator.comparingInt(DayOfWeek::getValue))
                .map(DayOfWeek::name)
                .collect(Collectors.joining(","));

        PayrollCalendarSettings settings = calendarRepository
                .findById(SETTINGS_ID)
                .orElseGet(PayrollCalendarSettings::new);

        settings.setId(SETTINGS_ID);
        settings.setWeeklyOffDays(days);

        return toCalendarResponse(calendarRepository.save(settings));
    }

    @Transactional(readOnly = true)
    public List<PayrollHolidayResponse> getHolidays() {
        return holidayRepository.findAllByOrderByHolidayDateAsc()
                .stream()
                .map(this::toHolidayResponse)
                .toList();
    }

    @Transactional
    public PayrollHolidayResponse createHoliday(
            PayrollHolidayRequest request) {

        validateHolidayRequest(request);

        if (holidayRepository.existsByHolidayDate(request.holidayDate())) {
            throw new IllegalArgumentException(
                    "A holiday already exists for this date. Update the existing entry instead.");
        }

        PayrollHoliday holiday = new PayrollHoliday();
        applyHolidayRequest(holiday, request);

        return toHolidayResponse(holidayRepository.save(holiday));
    }

    @Transactional
    public PayrollHolidayResponse updateHoliday(
            Long id, PayrollHolidayRequest request) {

        validateHolidayRequest(request);

        PayrollHoliday holiday = holidayRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException(
                        "Holiday was not found."));

        boolean dateUsedByAnotherHoliday =
                holidayRepository.existsByHolidayDate(request.holidayDate())
                && !holiday.getHolidayDate().equals(request.holidayDate());

        if (dateUsedByAnotherHoliday) {
            throw new IllegalArgumentException(
                    "Another holiday already exists for this date.");
        }

        applyHolidayRequest(holiday, request);

        return toHolidayResponse(holidayRepository.save(holiday));
    }

    @Transactional
    public PayrollHolidayResponse updateHolidayActiveStatus(
            Long id, PayrollHolidayActiveRequest request) {

        if (request == null || request.active() == null) {
            throw new IllegalArgumentException(
                    "Holiday active status is required.");
        }

        PayrollHoliday holiday = holidayRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException(
                        "Holiday was not found."));

        holiday.setActive(request.active());

        return toHolidayResponse(holidayRepository.save(holiday));
    }

    @Transactional
    public List<LeaveSalaryPolicyResponse> getLeavePolicies() {
        initializeLeavePolicies();

        return leavePolicyRepository.findAllByOrderByLeaveTypeAsc()
                .stream()
                .map(this::toLeaveResponse)
                .toList();
    }

    @Transactional
    public LeaveSalaryPolicyResponse updateLeavePolicy(
            String leaveType, LeaveSalaryPolicyRequest request) {

        String normalizedType = normalizeLeaveType(leaveType);

        if (request == null || request.paid() == null) {
            throw new IllegalArgumentException(
                    "Paid or unpaid leave setting is required.");
        }

        initializeLeavePolicies();

        LeaveSalaryPolicy policy = leavePolicyRepository
                .findByLeaveType(normalizedType)
                .orElseThrow(() -> new IllegalArgumentException(
                        "Leave policy was not found."));

        policy.setPaid(request.paid());
        policy.setActive(true);

        return toLeaveResponse(leavePolicyRepository.save(policy));
    }

    @Transactional
    public AttendanceSalaryPolicyResponse getAttendancePolicy() {
        AttendanceSalaryPolicy policy = attendancePolicyRepository
                .findById(SETTINGS_ID)
                .orElseGet(() -> {
                    AttendanceSalaryPolicy created =
                            new AttendanceSalaryPolicy();
                    created.setId(SETTINGS_ID);
                    created.setFullDayMinimumMinutes(480);
                    created.setHalfDayMinimumMinutes(240);
                    created.setAutomaticCheckoutRequiresReview(true);
                    return attendancePolicyRepository.save(created);
                });

        return toAttendanceResponse(policy);
    }

    @Transactional
    public AttendanceSalaryPolicyResponse updateAttendancePolicy(
            AttendanceSalaryPolicyRequest request) {

        if (request == null) {
            throw new IllegalArgumentException(
                    "Attendance salary settings are required.");
        }

        if (request.halfDayMinimumMinutes()
                >= request.fullDayMinimumMinutes()) {
            throw new IllegalArgumentException(
                    "The full-day threshold must be greater than the half-day threshold.");
        }

        AttendanceSalaryPolicy policy = attendancePolicyRepository
                .findById(SETTINGS_ID)
                .orElseGet(AttendanceSalaryPolicy::new);

        policy.setId(SETTINGS_ID);
        policy.setFullDayMinimumMinutes(
                request.fullDayMinimumMinutes());
        policy.setHalfDayMinimumMinutes(
                request.halfDayMinimumMinutes());
        policy.setAutomaticCheckoutRequiresReview(
                request.automaticCheckoutRequiresReview());

        return toAttendanceResponse(
                attendancePolicyRepository.save(policy));
    }

    private void initializeLeavePolicies() {
        for (String type : LEAVE_TYPES) {
            if (leavePolicyRepository.findByLeaveType(type).isEmpty()) {
                LeaveSalaryPolicy policy = new LeaveSalaryPolicy();
                policy.setLeaveType(type);
                policy.setPaid(!"OTHER".equals(type));
                policy.setActive(true);
                leavePolicyRepository.save(policy);
            }
        }
    }

    private String normalizeLeaveType(String leaveType) {
        if (leaveType == null) {
            throw new IllegalArgumentException(
                    "Leave type is required.");
        }

        String normalized = leaveType.trim().toUpperCase(Locale.ROOT);

        if (!LEAVE_TYPES.contains(normalized)) {
            throw new IllegalArgumentException(
                    "Supported leave types are CASUAL, SICK, EARNED and OTHER.");
        }

        return normalized;
    }

    private void validateHolidayRequest(PayrollHolidayRequest request) {
        if (request == null
                || request.holidayDate() == null
                || request.name() == null
                || request.name().isBlank()
                || request.name().trim().length() > 120
                || (request.notes() != null
                    && request.notes().length() > 500)) {
            throw new IllegalArgumentException(
                    "A valid holiday date and name are required. Name must be at most 120 characters and notes at most 500 characters.");
        }
    }

    private void applyHolidayRequest(
            PayrollHoliday holiday, PayrollHolidayRequest request) {
        holiday.setHolidayDate(request.holidayDate());
        holiday.setName(request.name().trim());
        holiday.setNotes(
                request.notes() == null || request.notes().isBlank()
                        ? null : request.notes().trim());
    }

    private PayrollCalendarSettingsResponse toCalendarResponse(
            PayrollCalendarSettings settings) {

        Set<DayOfWeek> days = settings.getWeeklyOffDays() == null
                || settings.getWeeklyOffDays().isBlank()
                ? Set.of()
                : Arrays.stream(settings.getWeeklyOffDays().split(","))
                    .map(String::trim)
                    .filter(value -> !value.isBlank())
                    .map(DayOfWeek::valueOf)
                    .collect(Collectors.toUnmodifiableSet());

        return new PayrollCalendarSettingsResponse(
                days, settings.getUpdatedAt());
    }

    private PayrollHolidayResponse toHolidayResponse(
            PayrollHoliday holiday) {
        return new PayrollHolidayResponse(
                holiday.getId(),
                holiday.getHolidayDate(),
                holiday.getName(),
                holiday.getNotes(),
                holiday.isActive(),
                holiday.getCreatedAt(),
                holiday.getUpdatedAt());
    }

    private LeaveSalaryPolicyResponse toLeaveResponse(
            LeaveSalaryPolicy policy) {
        return new LeaveSalaryPolicyResponse(
                policy.getLeaveType(),
                policy.isPaid(),
                policy.isActive(),
                policy.getUpdatedAt());
    }

    private AttendanceSalaryPolicyResponse toAttendanceResponse(
            AttendanceSalaryPolicy policy) {
        return new AttendanceSalaryPolicyResponse(
                policy.getFullDayMinimumMinutes(),
                policy.getHalfDayMinimumMinutes(),
                policy.isAutomaticCheckoutRequiresReview(),
                policy.getUpdatedAt());
    }
}
