package com.attendance.controller;

import com.attendance.dto.*;
import com.attendance.service.SalaryPolicyService;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/admin/salary-policies")
public class SalaryPolicyAdminController {

    private final SalaryPolicyService policyService;

    public SalaryPolicyAdminController(SalaryPolicyService policyService) {
        this.policyService = policyService;
    }

    @GetMapping("/calendar")
    public PayrollCalendarSettingsResponse getCalendar() {
        return policyService.getCalendarSettings();
    }

    @PutMapping("/calendar")
    public PayrollCalendarSettingsResponse updateCalendar(
            @Valid @RequestBody PayrollCalendarSettingsRequest request) {
        return policyService.updateCalendarSettings(request);
    }

    @GetMapping("/holidays")
    public List<PayrollHolidayResponse> getHolidays() {
        return policyService.getHolidays();
    }

    @PostMapping("/holidays")
    public ResponseEntity<?> createHoliday(
            @Valid @RequestBody PayrollHolidayRequest request) {
        try {
            return ResponseEntity.status(HttpStatus.CREATED)
                    .body(policyService.createHoliday(request));
        } catch (IllegalArgumentException ex) {
            return badRequest(ex);
        }
    }

    @PutMapping("/holidays/{id}")
    public ResponseEntity<?> updateHoliday(
            @PathVariable Long id,
            @Valid @RequestBody PayrollHolidayRequest request) {
        try {
            return ResponseEntity.ok(
                    policyService.updateHoliday(id, request));
        } catch (IllegalArgumentException ex) {
            return badRequest(ex);
        }
    }

    @PatchMapping("/holidays/{id}/active")
    public ResponseEntity<?> updateHolidayActiveStatus(
            @PathVariable Long id,
            @Valid @RequestBody PayrollHolidayActiveRequest request) {
        try {
            return ResponseEntity.ok(
                    policyService.updateHolidayActiveStatus(id, request));
        } catch (IllegalArgumentException ex) {
            return badRequest(ex);
        }
    }

    @GetMapping("/leave")
    public List<LeaveSalaryPolicyResponse> getLeavePolicies() {
        return policyService.getLeavePolicies();
    }

    @PutMapping("/leave/{leaveType}")
    public ResponseEntity<?> updateLeavePolicy(
            @PathVariable String leaveType,
            @Valid @RequestBody LeaveSalaryPolicyRequest request) {
        try {
            return ResponseEntity.ok(
                    policyService.updateLeavePolicy(leaveType, request));
        } catch (IllegalArgumentException ex) {
            return badRequest(ex);
        }
    }

    @GetMapping("/attendance")
    public AttendanceSalaryPolicyResponse getAttendancePolicy() {
        return policyService.getAttendancePolicy();
    }

    @PutMapping("/attendance")
    public ResponseEntity<?> updateAttendancePolicy(
            @Valid @RequestBody AttendanceSalaryPolicyRequest request) {
        try {
            return ResponseEntity.ok(
                    policyService.updateAttendancePolicy(request));
        } catch (IllegalArgumentException ex) {
            return badRequest(ex);
        }
    }

    private ResponseEntity<Map<String, String>> badRequest(
            IllegalArgumentException ex) {
        String message = ex.getMessage() == null
                ? "Unable to update salary policy."
                : ex.getMessage();

        return ResponseEntity.badRequest()
                .body(Map.of("message", message));
    }
}
