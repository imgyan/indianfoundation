package com.attendance.service;

import com.attendance.entity.Employee;
import com.attendance.entity.PasswordRecovery;
import com.attendance.repository.EmployeeRepository;
import com.attendance.repository.PasswordRecoveryRepository;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;

@Service
public class PasswordRecoveryService {

    private static final SecureRandom RANDOM = new SecureRandom();
    private final Clock clock;

    private static final int OTP_EXPIRY_MINUTES = 5;
    private static final int RESET_TOKEN_EXPIRY_MINUTES = 10;
    private static final int MAX_ATTEMPTS = 5;
    private static final int RESEND_COOLDOWN_SECONDS = 60;
    private static final int MAX_REQUESTS_PER_HOUR = 3;

    private final EmployeeRepository employeeRepository;
    private final PasswordRecoveryRepository recoveryRepository;
    private final PasswordEncoder passwordEncoder;
    private final JavaMailSender mailSender;

    @Value("${spring.mail.username:}")
    private String mailFrom;

    @Autowired
    public PasswordRecoveryService(
            EmployeeRepository employeeRepository,
            PasswordRecoveryRepository recoveryRepository,
            PasswordEncoder passwordEncoder,
            JavaMailSender mailSender) {
        this(employeeRepository, recoveryRepository, passwordEncoder, mailSender, Clock.systemDefaultZone());
    }

    PasswordRecoveryService(
            EmployeeRepository employeeRepository,
            PasswordRecoveryRepository recoveryRepository,
            PasswordEncoder passwordEncoder,
            JavaMailSender mailSender,
            Clock clock) {
        this.employeeRepository = employeeRepository;
        this.recoveryRepository = recoveryRepository;
        this.passwordEncoder = passwordEncoder;
        this.mailSender = mailSender;
        this.clock = clock;
    }

    @Transactional
    public void requestOtp(String loginId, String requestIp) {
        if (loginId == null || loginId.isBlank()) {
            return;
        }

        Employee candidate = employeeRepository
                .findByEmployeeIdOrUsername(loginId.trim(), loginId.trim())
                .filter(Employee::isActive)
                .orElse(null);

        if (candidate == null) {
            return;
        }

        // Serialize recovery requests for this employee.
        Employee employee = employeeRepository
                .findByIdForUpdate(candidate.getId())
                .filter(Employee::isActive)
                .orElse(null);

        if (employee == null || employee.getEmail() == null
                || employee.getEmail().isBlank()) {
            return;
        }

        LocalDateTime now = LocalDateTime.now(clock);

        PasswordRecovery latest = recoveryRepository
                .findTopByEmployee_IdOrderByCreatedAtDesc(employee.getId())
                .orElse(null);

        if (latest != null
                && latest.getCreatedAt().isAfter(now.minusSeconds(RESEND_COOLDOWN_SECONDS))) {
            return;
        }

        long recentRequests = recoveryRepository.countByEmployee_IdAndCreatedAtAfter(
                employee.getId(), now.minusHours(1));

        if (recentRequests >= MAX_REQUESTS_PER_HOUR) {
            return;
        }

        List<PasswordRecovery> oldRequests =
                recoveryRepository.findByEmployee_IdAndConsumedAtIsNull(employee.getId());

        for (PasswordRecovery old : oldRequests) {
            old.setConsumedAt(now);
        }

        String otp = String.format("%06d", RANDOM.nextInt(1_000_000));

        PasswordRecovery recovery = new PasswordRecovery();
        recovery.setEmployee(employee);
        recovery.setOtpHash(passwordEncoder.encode(otp));
        recovery.setOtpExpiresAt(now.plusMinutes(OTP_EXPIRY_MINUTES));
        recovery.setCreatedAt(now);
        recovery.setAttempts(0);
        recovery.setRequestIp(requestIp);

        recoveryRepository.save(recovery);

        SimpleMailMessage message = new SimpleMailMessage();
        if (mailFrom != null && !mailFrom.isBlank()) {
            message.setFrom(mailFrom.trim());
        }
        message.setTo(employee.getEmail());
        message.setSubject("Company Attendance - Password Recovery OTP");
        message.setText(
                "Hello " + employee.getName() + ",\n\n"
                + "Your password recovery OTP is: " + otp + "\n\n"
                + "This OTP expires in 5 minutes and can only be used once.\n"
                + "If you did not request this, you can ignore this email.\n\n"
                + "Company Attendance");

        mailSender.send(message);
    }

    @Transactional
    public String verifyOtp(String loginId, String otp) {
        if (loginId == null || loginId.isBlank()
                || otp == null || !otp.matches("\\d{6}")) {
            return null;
        }

        Employee candidate = employeeRepository
                .findByEmployeeIdOrUsername(loginId.trim(), loginId.trim())
                .filter(Employee::isActive)
                .orElse(null);

        if (candidate == null) {
            return null;
        }

        // Serialize OTP verification with OTP resend requests for this employee.
        Employee employee = employeeRepository
                .findByIdForUpdate(candidate.getId())
                .filter(Employee::isActive)
                .orElse(null);

        if (employee == null) {
            return null;
        }

        PasswordRecovery latest = recoveryRepository
                .findTopByEmployee_IdOrderByCreatedAtDesc(employee.getId())
                .orElse(null);

        if (latest == null) {
            return null;
        }

        PasswordRecovery recovery = recoveryRepository
                .findByIdForUpdate(latest.getId())
                .orElse(null);

        LocalDateTime now = LocalDateTime.now(clock);

        if (recovery == null
                || recovery.getConsumedAt() != null
                || recovery.getVerifiedAt() != null
                || !recovery.getOtpExpiresAt().isAfter(now)
                || recovery.getAttempts() >= MAX_ATTEMPTS) {
            return null;
        }

        if (!passwordEncoder.matches(otp, recovery.getOtpHash())) {
            recovery.setAttempts(recovery.getAttempts() + 1);

            if (recovery.getAttempts() >= MAX_ATTEMPTS) {
                recovery.setConsumedAt(now);
            }

            return null;
        }

        String resetToken = generateResetToken();

        recovery.setVerifiedAt(now);
        recovery.setResetTokenHash(sha256(resetToken));
        recovery.setResetTokenExpiresAt(now.plusMinutes(RESET_TOKEN_EXPIRY_MINUTES));

        return resetToken;
    }

    @Transactional
    public boolean resetPassword(String resetToken, String newPassword) {
        if (resetToken == null || resetToken.isBlank()
                || newPassword == null
                || newPassword.length() < 8
                || newPassword.getBytes(StandardCharsets.UTF_8).length > 72) {
            return false;
        }

        String tokenHash = sha256(resetToken);

        // First perform an unlocked lookup only to identify the employee.
        PasswordRecovery candidate = recoveryRepository
                .findFirstByResetTokenHash(tokenHash)
                .orElse(null);

        if (candidate == null) {
            return false;
        }

        // Keep the same lock order as OTP request and verification:
        // employee row first, recovery row second.
        Employee employee = employeeRepository
                .findByIdForUpdate(candidate.getEmployee().getId())
                .filter(Employee::isActive)
                .orElse(null);

        if (employee == null) {
            return false;
        }

        // Re-read and lock the token record after acquiring the employee lock.
        PasswordRecovery recovery = recoveryRepository
                .findByResetTokenHashForUpdate(tokenHash)
                .orElse(null);

        LocalDateTime now = LocalDateTime.now(clock);

        if (recovery == null
                || !recovery.getEmployee().getId().equals(employee.getId())
                || recovery.getConsumedAt() != null
                || recovery.getVerifiedAt() == null
                || recovery.getResetTokenExpiresAt() == null
                || !recovery.getResetTokenExpiresAt().isAfter(now)
                || !employee.isActive()) {
            return false;
        }

        employee.setPassword(passwordEncoder.encode(newPassword));
        employeeRepository.save(employee);

        recovery.setConsumedAt(now);
        recovery.setResetTokenHash(null);
        recovery.setResetTokenExpiresAt(null);

        List<PasswordRecovery> otherRequests =
                recoveryRepository.findByEmployee_IdAndConsumedAtIsNull(employee.getId());

        for (PasswordRecovery other : otherRequests) {
            other.setConsumedAt(now);
            other.setResetTokenHash(null);
            other.setResetTokenExpiresAt(null);
        }

        return true;
    }

    private String generateResetToken() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private String sha256(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (Exception ex) {
            throw new IllegalStateException("Unable to generate secure token hash", ex);
        }
    }
}
