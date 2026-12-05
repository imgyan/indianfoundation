package com.attendance.service;

import com.attendance.entity.Employee;
import com.attendance.entity.PasswordRecovery;
import com.attendance.repository.EmployeeRepository;
import com.attendance.repository.PasswordRecoveryRepository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

class PasswordRecoveryServiceTest {

    private EmployeeRepository employeeRepository;
    private PasswordRecoveryRepository recoveryRepository;
    private PasswordEncoder passwordEncoder;
    private JavaMailSender mailSender;
    private PasswordRecoveryService service;
    private Employee employee;

    @BeforeEach
    void setUp() {
        employeeRepository = mock(EmployeeRepository.class);
        recoveryRepository = mock(PasswordRecoveryRepository.class);
        passwordEncoder = new BCryptPasswordEncoder();
        mailSender = mock(JavaMailSender.class);

        service = new PasswordRecoveryService(
                employeeRepository,
                recoveryRepository,
                passwordEncoder,
                mailSender
        );

        employee = new Employee();
        employee.setId(100L);
        employee.setEmployeeId("EMP100");
        employee.setUsername("employee100");
        employee.setName("Test Employee");
        employee.setEmail("employee@example.com");
        employee.setActive(true);

        when(employeeRepository.findByEmployeeIdOrUsername("EMP100", "EMP100"))
                .thenReturn(Optional.of(employee));
        when(employeeRepository.findByIdForUpdate(100L))
                .thenReturn(Optional.of(employee));
    }

    @Test
    void requestOtpShouldStoreHashedOtpAndSendEmail() {
        when(recoveryRepository.findTopByEmployee_IdOrderByCreatedAtDesc(100L))
                .thenReturn(Optional.empty());
        when(recoveryRepository.countByEmployee_IdAndCreatedAtAfter(
                eq(100L), any(LocalDateTime.class))).thenReturn(0L);
        when(recoveryRepository.findByEmployee_IdAndConsumedAtIsNull(100L))
                .thenReturn(List.of());

        service.requestOtp("EMP100", "127.0.0.1");

        var recoveryCaptor =
                org.mockito.ArgumentCaptor.forClass(PasswordRecovery.class);
        verify(recoveryRepository).save(recoveryCaptor.capture());

        PasswordRecovery saved = recoveryCaptor.getValue();

        assertNotNull(saved.getOtpHash());
        assertNotEquals(6, saved.getOtpHash().length());
        assertTrue(saved.getOtpExpiresAt().isAfter(LocalDateTime.now()));
        assertEquals(0, saved.getAttempts());
        assertEquals("127.0.0.1", saved.getRequestIp());

        var messageCaptor =
                org.mockito.ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(mailSender).send(messageCaptor.capture());

        SimpleMailMessage message = messageCaptor.getValue();
        assertEquals("employee@example.com", message.getTo()[0]);

        String body = message.getText();
        String otp = body.replaceAll("(?s).*OTP is: (\\d{6}).*", "$1");

        assertTrue(otp.matches("\\d{6}"));
        assertTrue(passwordEncoder.matches(otp, saved.getOtpHash()));
    }

    @Test
    void fifthWrongOtpAttemptShouldConsumeRecoveryRequest() throws Exception {
        PasswordRecovery recovery = newRecovery();
        recovery.setOtpHash(passwordEncoder.encode("123456"));
        recovery.setAttempts(0);

        when(recoveryRepository.findTopByEmployee_IdOrderByCreatedAtDesc(100L))
                .thenReturn(Optional.of(recovery));
        when(recoveryRepository.findByIdForUpdate(55L))
                .thenReturn(Optional.of(recovery));

        for (int i = 0; i < 5; i++) {
            assertNull(service.verifyOtp("EMP100", "000000"));
        }

        assertEquals(5, recovery.getAttempts());
        assertNotNull(recovery.getConsumedAt());

        assertNull(service.verifyOtp("EMP100", "123456"));
    }

    @Test
    void expiredOtpShouldNotBeAccepted() throws Exception {
        PasswordRecovery recovery = newRecovery();
        recovery.setOtpHash(passwordEncoder.encode("123456"));
        recovery.setOtpExpiresAt(LocalDateTime.now().minusMinutes(1));

        when(recoveryRepository.findTopByEmployee_IdOrderByCreatedAtDesc(100L))
                .thenReturn(Optional.of(recovery));
        when(recoveryRepository.findByIdForUpdate(55L))
                .thenReturn(Optional.of(recovery));

        assertNull(service.verifyOtp("EMP100", "123456"));
        assertNull(recovery.getVerifiedAt());
    }

    @Test
    void otpMustBeRejectedAtExactExpiryTime() throws Exception {
        Instant instant = Instant.parse("2026-12-06T00:00:00Z");
        LocalDateTime exactNow = LocalDateTime.ofInstant(instant, ZoneOffset.UTC);

        service = new PasswordRecoveryService(
                employeeRepository, recoveryRepository, passwordEncoder, mailSender,
                Clock.fixed(instant, ZoneOffset.UTC));

        PasswordRecovery recovery = newRecovery();
        recovery.setOtpHash(passwordEncoder.encode("123456"));
        recovery.setOtpExpiresAt(exactNow);

        when(recoveryRepository.findTopByEmployee_IdOrderByCreatedAtDesc(100L))
                .thenReturn(Optional.of(recovery));
        when(recoveryRepository.findByIdForUpdate(55L))
                .thenReturn(Optional.of(recovery));

        assertNull(service.verifyOtp("EMP100", "123456"));
        assertNull(recovery.getVerifiedAt());
    }

    @Test
    void resetTokenMustBeRejectedAtExactExpiryTime() throws Exception {
        Instant instant = Instant.parse("2026-12-06T00:00:00Z");
        LocalDateTime exactNow = LocalDateTime.ofInstant(instant, ZoneOffset.UTC);
        String token = "test-reset-token-exact-expiry";

        service = new PasswordRecoveryService(
                employeeRepository, recoveryRepository, passwordEncoder, mailSender,
                Clock.fixed(instant, ZoneOffset.UTC));

        PasswordRecovery recovery = newRecovery();
        recovery.setVerifiedAt(exactNow.minusMinutes(1));
        recovery.setResetTokenHash(sha256(token));
        recovery.setResetTokenExpiresAt(exactNow);

        when(recoveryRepository.findFirstByResetTokenHash(anyString()))
                .thenReturn(Optional.of(recovery));
        when(recoveryRepository.findByResetTokenHashForUpdate(anyString()))
                .thenReturn(Optional.of(recovery));

        assertFalse(service.resetPassword(token, "NewPassword123"));
        verify(employeeRepository, never()).save(employee);
        assertNull(recovery.getConsumedAt());
    }

    @Test
    void validOtpShouldReturnTokenButStoreOnlyItsHash() throws Exception {
        PasswordRecovery recovery = newRecovery();
        recovery.setOtpHash(passwordEncoder.encode("123456"));

        when(recoveryRepository.findTopByEmployee_IdOrderByCreatedAtDesc(100L))
                .thenReturn(Optional.of(recovery));
        when(recoveryRepository.findByIdForUpdate(55L))
                .thenReturn(Optional.of(recovery));

        String token = service.verifyOtp("EMP100", "123456");

        assertNotNull(token);
        assertFalse(token.isBlank());
        assertNotEquals(token, recovery.getResetTokenHash());
        assertEquals(64, recovery.getResetTokenHash().length());
        assertEquals(sha256(token), recovery.getResetTokenHash());
        assertNotNull(recovery.getVerifiedAt());
        assertTrue(recovery.getResetTokenExpiresAt().isAfter(LocalDateTime.now()));
    }

    @Test
    void resetPasswordShouldSaveBcryptPasswordAndAllowOnlyOneUse() throws Exception {
        PasswordRecovery recovery = newRecovery();

        String token = "test-reset-token-123456789";
        recovery.setVerifiedAt(LocalDateTime.now());
        recovery.setResetTokenHash(sha256(token));
        recovery.setResetTokenExpiresAt(LocalDateTime.now().plusMinutes(10));

        when(recoveryRepository.findFirstByResetTokenHash(anyString()))
                .thenReturn(Optional.of(recovery));
        when(recoveryRepository.findByResetTokenHashForUpdate(anyString()))
                .thenReturn(Optional.of(recovery));
        when(recoveryRepository.findByEmployee_IdAndConsumedAtIsNull(100L))
                .thenReturn(List.of());

        boolean firstAttempt = service.resetPassword(token, "NewPassword123");
        boolean secondAttempt = service.resetPassword(token, "AnotherPassword123");

        assertTrue(firstAttempt);
        assertFalse(secondAttempt);
        assertTrue(passwordEncoder.matches("NewPassword123", employee.getPassword()));
        assertNotEquals("NewPassword123", employee.getPassword());
        assertNotNull(recovery.getConsumedAt());
        assertNull(recovery.getResetTokenHash());

        verify(employeeRepository, times(1)).save(employee);
    }


    @Test
    void requestOtpWithinCooldownShouldNotSendAnotherEmail() {
        PasswordRecovery latest = newRecoveryForRateLimit(
                LocalDateTime.now().minusSeconds(30));

        when(recoveryRepository.findTopByEmployee_IdOrderByCreatedAtDesc(100L))
                .thenReturn(Optional.of(latest));

        service.requestOtp("EMP100", "127.0.0.1");

        verify(employeeRepository).findByIdForUpdate(100L);
        verify(recoveryRepository, never()).save(any(PasswordRecovery.class));
        verify(mailSender, never()).send(any(SimpleMailMessage.class));
        verify(recoveryRepository, never())
                .countByEmployee_IdAndCreatedAtAfter(any(), any());
    }

    @Test
    void fourthRequestWithinOneHourShouldNotSendAnotherEmail() {
        PasswordRecovery latest = newRecoveryForRateLimit(
                LocalDateTime.now().minusMinutes(2));

        when(recoveryRepository.findTopByEmployee_IdOrderByCreatedAtDesc(100L))
                .thenReturn(Optional.of(latest));
        when(recoveryRepository.countByEmployee_IdAndCreatedAtAfter(
                eq(100L), any(LocalDateTime.class))).thenReturn(3L);

        service.requestOtp("EMP100", "127.0.0.1");

        verify(employeeRepository).findByIdForUpdate(100L);
        verify(recoveryRepository, never()).save(any(PasswordRecovery.class));
        verify(mailSender, never()).send(any(SimpleMailMessage.class));
    }

    private PasswordRecovery newRecoveryForRateLimit(LocalDateTime createdAt) {
        PasswordRecovery recovery = new PasswordRecovery();
        recovery.setEmployee(employee);
        recovery.setCreatedAt(createdAt);
        recovery.setOtpExpiresAt(createdAt.plusMinutes(5));
        recovery.setAttempts(0);
        return recovery;
    }

    private PasswordRecovery newRecovery() throws Exception {
        PasswordRecovery recovery = new PasswordRecovery();
        setRecoveryId(recovery, 55L);
        recovery.setEmployee(employee);
        recovery.setCreatedAt(LocalDateTime.now());
        recovery.setOtpExpiresAt(LocalDateTime.now().plusMinutes(5));
        recovery.setAttempts(0);
        return recovery;
    }

    private void setRecoveryId(PasswordRecovery recovery, Long id) throws Exception {
        Field field = PasswordRecovery.class.getDeclaredField("id");
        field.setAccessible(true);
        field.set(recovery, id);
    }

    private String sha256(String value) throws Exception {
        byte[] hash = MessageDigest.getInstance("SHA-256")
                .digest(value.getBytes(StandardCharsets.UTF_8));
        return HexFormat.of().formatHex(hash);
    }
}
