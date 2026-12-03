package com.attendance.controller;


import java.util.Map;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.attendance.dto.PasswordChangeRequest;
import com.attendance.dto.ProfileUpdateRequest;
import com.attendance.service.ProfileService;

@RestController
@RequestMapping("/api/profile")
public class ProfileController {

    private final ProfileService profileService;

    public ProfileController(ProfileService profileService) {
        this.profileService = profileService;
    }

    // Employee and Admin: view own profile
    @GetMapping("/me")
    public ResponseEntity<?> getMyProfile(Authentication authentication) {
        try {
            return ResponseEntity.ok(
                profileService.getMyProfile(authentication)
            );
        } catch (RuntimeException ex) {
            return ResponseEntity.badRequest()
                .body(Map.of("message", ex.getMessage()));
        }
    }

    // Employee and Admin: update own profile
    @PutMapping("/me")
    public ResponseEntity<?> updateMyProfile(
            Authentication authentication,
            @RequestBody ProfileUpdateRequest request) {
        try {
            return ResponseEntity.ok(
                profileService.updateMyProfile(authentication, request)
            );
        } catch (RuntimeException ex) {
            return ResponseEntity.badRequest()
                .body(Map.of("message", ex.getMessage()));
        }
    }

    // Employee and Admin: change own password
    @PutMapping("/change-password")
    public ResponseEntity<?> changeMyPassword(
            Authentication authentication,
            @RequestBody PasswordChangeRequest request) {
        try {
            profileService.changeMyPassword(authentication, request);

            return ResponseEntity.ok(
                Map.of("message", "Password changed successfully. Please log in again.")
            );
        } catch (RuntimeException ex) {
            return ResponseEntity.badRequest()
                .body(Map.of("message", ex.getMessage()));
        }
    }
}
