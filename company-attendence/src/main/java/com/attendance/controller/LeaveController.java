package com.attendance.controller;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.attendance.service.LeaveService;

@RestController
@RequestMapping("/api/leaves")
public class LeaveController {

    private final LeaveService leaveService;

    public LeaveController(LeaveService leaveService) {
        this.leaveService = leaveService;
    }

    private void requireAdmin(Authentication authentication) {
        boolean isAdmin = authentication.getAuthorities()
            .stream()
            .anyMatch(authority ->
                authority.getAuthority().equals("ROLE_ADMIN")
            );

        if (!isAdmin) {
            throw new org.springframework.security.access.AccessDeniedException(
                "Admin access required."
            );
        }
    }

    // Employee: submit leave application
    @PostMapping
    public ResponseEntity<?> applyLeave(
            Authentication authentication,
            @RequestBody Map<String, Object> body) {

        try {
            String leaveType = String.valueOf(body.getOrDefault("leaveType", ""));
            LocalDate startDate = LocalDate.parse(String.valueOf(body.get("startDate")));
            LocalDate endDate = LocalDate.parse(String.valueOf(body.get("endDate")));
            String reason = String.valueOf(body.getOrDefault("reason", ""));

            return ResponseEntity.ok(
                leaveService.applyLeave(
                    authentication,
                    leaveType,
                    startDate,
                    endDate,
                    reason,
                    Boolean.parseBoolean(String.valueOf(body.getOrDefault("halfDay", false)))
                )
            );

        } catch (RuntimeException ex) {
            return ResponseEntity.badRequest()
                .body(Map.of("message", ex.getMessage()));
        }
    }

    // Employee: view own leave applications
    @GetMapping("/my")
    public List<Map<String, Object>> getMyLeaves(
            Authentication authentication) {

        return leaveService.getMyLeaves(authentication);
    }

    // Admin: view all employee leave applications
    @GetMapping("/admin/all")
    public List<Map<String, Object>> getAllLeaves(
            Authentication authentication) {

        requireAdmin(authentication);
        return leaveService.getAllLeaves();
    }

    // Admin: approve or reject a leave request
    @PutMapping("/admin/{id}/review")
    public ResponseEntity<?> reviewLeave(
            Authentication authentication,
            @PathVariable("id") Long id,
            @RequestBody Map<String, String> body) {

        requireAdmin(authentication);

        try {
            String decision = body.get("decision");
            String remarks = body.get("remarks");

            return ResponseEntity.ok(
                leaveService.reviewLeave(id, decision, remarks)
            );

        } catch (RuntimeException ex) {
            return ResponseEntity.badRequest()
                .body(Map.of("message", ex.getMessage()));
        }
    }
}

