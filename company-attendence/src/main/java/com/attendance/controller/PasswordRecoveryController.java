package com.attendance.controller;

import com.attendance.service.PasswordRecoveryService;

import jakarta.servlet.http.HttpServletRequest;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/auth")
public class PasswordRecoveryController {

    private static final Logger LOGGER = LoggerFactory.getLogger(PasswordRecoveryController.class);

    private final PasswordRecoveryService recoveryService;

    public PasswordRecoveryController(PasswordRecoveryService recoveryService) {
        this.recoveryService = recoveryService;
    }

    @PostMapping("/forgot-password")
    public ResponseEntity<?> forgotPassword(
            @RequestBody ForgotPasswordRequest request,
            HttpServletRequest httpRequest) {

        // Always return the same response to avoid revealing whether an account exists.
        try {
            recoveryService.requestOtp(
                    request == null ? null : request.loginId(),
                    httpRequest.getRemoteAddr());
        } catch (Exception ignored) {
            // Log no email address, OTP, or exception details.
            LOGGER.warn("Password recovery request could not be completed.");
        }

        return ResponseEntity.ok(Map.of(
                "message",
                "If an active account has a registered email, a recovery OTP will be sent."));
    }

    @PostMapping("/verify-reset-otp")
    public ResponseEntity<?> verifyOtp(@RequestBody VerifyOtpRequest request) {

        if (request == null || request.loginId() == null || request.otp() == null) {
            return ResponseEntity.badRequest()
                    .body(Map.of("message", "Invalid or expired OTP."));
        }

        String resetToken = recoveryService.verifyOtp(
                request.loginId(), request.otp());

        if (resetToken == null) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                    .body(Map.of("message", "Invalid or expired OTP."));
        }

        return ResponseEntity.ok(Map.of(
                "message", "OTP verified successfully.",
                "resetToken", resetToken));
    }

    @PostMapping("/reset-password")
    public ResponseEntity<?> resetPassword(@RequestBody ResetPasswordRequest request) {

        if (request == null || request.resetToken() == null
                || request.newPassword() == null) {
            return ResponseEntity.badRequest()
                    .body(Map.of("message", "Invalid or expired reset request."));
        }

        boolean changed = recoveryService.resetPassword(
                request.resetToken(), request.newPassword());

        if (!changed) {
            return ResponseEntity.badRequest()
                    .body(Map.of("message", "Invalid or expired reset request."));
        }

        return ResponseEntity.ok(Map.of(
                "message", "Password reset successfully. You can now log in."));
    }

    public record ForgotPasswordRequest(String loginId) {
    }

    public record VerifyOtpRequest(String loginId, String otp) {
    }

    public record ResetPasswordRequest(String resetToken, String newPassword) {
    }
}
