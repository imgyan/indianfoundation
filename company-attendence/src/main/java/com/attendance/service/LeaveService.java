package com.attendance.service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.attendance.entity.Employee;
import com.attendance.entity.LeaveRequest;
import com.attendance.repository.EmployeeRepository;
import com.attendance.repository.LeaveRequestRepository;

@Service
public class LeaveService {

    private final LeaveRequestRepository leaveRepository;
    private final EmployeeRepository employeeRepository;
    private final NotificationService notificationService;

    private final ZoneId indiaZone = ZoneId.of("Asia/Kolkata");

    public LeaveService(
            LeaveRequestRepository leaveRepository,
            EmployeeRepository employeeRepository,
            NotificationService notificationService) {
        this.leaveRepository = leaveRepository;
        this.employeeRepository = employeeRepository;
        this.notificationService = notificationService;
    }

    private Employee getLoggedInEmployee(Authentication authentication) {
        String loginId = authentication.getName();

        return employeeRepository
            .findByEmployeeIdOrUsername(loginId, loginId)
            .filter(Employee::isActive)
            .orElseThrow(() ->
                new RuntimeException("Employee account not found or inactive.")
            );
    }

    @Transactional
    public Map<String, Object> applyLeave(
            Authentication authentication,
            String leaveType,
            LocalDate startDate,
            LocalDate endDate,
            String reason,
            boolean halfDay) {

        Employee employee = getLoggedInEmployee(authentication);

        if (leaveType == null || leaveType.isBlank()) {
            throw new RuntimeException("Please select a leave type.");
        }

        if (startDate == null || endDate == null) {
            throw new RuntimeException("Please select leave dates.");
        }

        if (startDate.isBefore(LocalDate.now(indiaZone))) {
            throw new RuntimeException("Past-date leave applications are not allowed.");
        }

        if (endDate.isBefore(startDate)) {
            throw new RuntimeException("End date cannot be before start date.");
        }

        String normalizedType = leaveType.trim().toUpperCase();
        long requestedDays = java.time.temporal.ChronoUnit.DAYS.between(startDate, endDate) + 1;
        if (halfDay && (!"CASUAL".equals(normalizedType) || !startDate.equals(endDate))) {
            throw new RuntimeException("Half-day leave is available only for a single-day Casual Leave request.");
        }
        if ("CASUAL".equals(normalizedType) && !halfDay && requestedDays > 3) {
            throw new RuntimeException("Casual Leave can be requested for a maximum of 3 consecutive days. Apply separately for a longer absence or choose the appropriate leave type.");
        }

        if (reason == null || reason.isBlank()) {
            throw new RuntimeException("Please enter the reason for leave.");
        }

        if (reason.length() > 1000) {
            throw new RuntimeException("Reason cannot exceed 1000 characters.");
        }

        Long employeeId = employee.getId();

        boolean pendingOverlap =
            leaveRepository
                .existsByEmployeeIdAndStatusAndStartDateLessThanEqualAndEndDateGreaterThanEqual(
                    employeeId, "PENDING", endDate, startDate
                );

        boolean approvedOverlap =
            leaveRepository
                .existsByEmployeeIdAndStatusAndStartDateLessThanEqualAndEndDateGreaterThanEqual(
                    employeeId, "APPROVED", endDate, startDate
                );

        if (pendingOverlap || approvedOverlap) {
            throw new RuntimeException(
                "You already have a pending or approved leave request for these dates."
            );
        }

        LeaveRequest request = new LeaveRequest();
        request.setEmployee(employee);
        request.setLeaveType(leaveType.trim());
        request.setStartDate(startDate);
        request.setEndDate(endDate);
        request.setReason(reason.trim());
        request.setHalfDay(halfDay);
        request.setStatus("PENDING");

        leaveRepository.save(request);

        notificationService.notifyAdminSubmission(
            employee,
            "LEAVE",
            request.getId(),
            request.getLeaveType() + " (" + startDate + " to " + endDate + ")"
        );

        return toResponse(request);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> getMyLeaves(
            Authentication authentication) {

        Employee employee = getLoggedInEmployee(authentication);

        return leaveRepository
            .findByEmployeeIdOrderByAppliedAtDesc(employee.getId())
            .stream()
            .map(this::toResponse)
            .toList();
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> getAllLeaves() {
        return leaveRepository
            .findAllByOrderByAppliedAtDesc()
            .stream()
            .map(this::toResponse)
            .toList();
    }

    @Transactional
    public Map<String, Object> reviewLeave(
            Long leaveId,
            String decision,
            String remarks) {

        LeaveRequest request = leaveRepository.findById(leaveId)
            .orElseThrow(() ->
                new RuntimeException("Leave request not found.")
            );

        if (!"PENDING".equals(request.getStatus())) {
            throw new RuntimeException(
                "This leave request has already been reviewed."
            );
        }

        if (!"APPROVED".equals(decision)
                && !"REJECTED".equals(decision)) {
            throw new RuntimeException("Invalid leave decision.");
        }

        if (remarks != null && remarks.length() > 1000) {
            throw new RuntimeException("Remarks cannot exceed 1000 characters.");
        }

        request.setStatus(decision);
        request.setAdminRemarks(
            remarks == null || remarks.isBlank() ? null : remarks.trim()
        );
        request.setReviewedAt(LocalDateTime.now(indiaZone));

        leaveRepository.save(request);

        if (request.getEmployee() != null) {
            notificationService.notifyDecision(
                request.getEmployee(), "LEAVE", request.getId(),
                decision, request.getAdminRemarks()
            );
        }

        return toResponse(request);
    }

    private Map<String, Object> toResponse(LeaveRequest request) {
        Map<String, Object> result = new LinkedHashMap<>();

        result.put("id", request.getId());
        result.put("employeeId", request.getEmployee() != null ? request.getEmployee().getEmployeeId() : request.getEmployeeIdSnapshot());
        result.put("employeeName", request.getEmployee() != null ? request.getEmployee().getName() : request.getEmployeeNameSnapshot());
        result.put("leaveType", request.getLeaveType());
        result.put("startDate", request.getStartDate());
        result.put("endDate", request.getEndDate());
        result.put("reason", request.getReason());
        result.put("halfDay", request.isHalfDay());
        result.put("status", request.getStatus());
        result.put("adminRemarks", request.getAdminRemarks());
        result.put("appliedAt", request.getAppliedAt());
        result.put("reviewedAt", request.getReviewedAt());

        return result;
    }
}
