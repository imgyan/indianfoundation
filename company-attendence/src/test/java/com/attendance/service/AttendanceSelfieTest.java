package com.attendance.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;
import java.util.Optional;
import java.util.Map;
import java.time.LocalDateTime;
import javax.imageio.ImageIO;

import com.attendance.entity.AttendanceSession;
import com.attendance.entity.Employee;
import com.attendance.repository.AttendanceSessionRepository;
import com.attendance.repository.EmployeeRepository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

class AttendanceSelfieTest {

    private AttendanceService service;
    private EmployeeRepository employeeRepository;
    private AttendanceSessionRepository attendanceRepository;

    @TempDir
    Path tempDir;

    @BeforeEach
    void setUp() {
        employeeRepository = mock(EmployeeRepository.class);
        attendanceRepository = mock(AttendanceSessionRepository.class);

        service = new AttendanceService(
                employeeRepository, attendanceRepository);

        ReflectionTestUtils.setField(
                service, "selfieDirectory", tempDir.toString());
        ReflectionTestUtils.setField(
                service, "officeIpConfig", "49.47.130.241");
    }

    @Test
    void mandatorySelfieShouldRejectCheckInWhenMissing() {
        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> service.checkIn(
                        "EMP001", "49.47.130.241", "Desktop",
                        null, null, null));

        assertEquals(400, exception.getStatusCode().value());
        assertTrue(exception.getReason().contains("selfie is required"));

        verifyNoInteractions(employeeRepository, attendanceRepository);
    }

    @Test
    void checkOutShouldRejectMissingSelfie() {
        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> service.checkOut(
                        "EMP001", "49.47.130.241", "Desktop",
                        null, null, null));

        assertEquals(400, exception.getStatusCode().value());
        assertTrue(exception.getReason().contains("selfie is required"));
        verifyNoInteractions(employeeRepository, attendanceRepository);
    }

    @Test
    void validJpegShouldBeStoredAndLinkedToCheckIn() throws Exception {
        Employee employee = new Employee();
        employee.setId(1L);
        employee.setEmployeeId("EMP001");
        employee.setName("Test Employee");
        employee.setActive(true);

        when(employeeRepository.findByEmployeeId("EMP001"))
                .thenReturn(Optional.of(employee));
        when(employeeRepository.findById(1L))
                .thenReturn(Optional.of(employee));
        when(attendanceRepository.existsOpenSessionForEmployee(1L))
                .thenReturn(false);
        when(attendanceRepository.saveAndFlush(any(AttendanceSession.class)))
                .thenAnswer(invocation -> {
                    AttendanceSession session = invocation.getArgument(0);
                    session.setId(11L);
                    return session;
                });

        BufferedImage image = new BufferedImage(
                8, 8, BufferedImage.TYPE_INT_RGB);
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        assertTrue(ImageIO.write(image, "jpg", output));

        byte[] jpegBytes = output.toByteArray();
        String selfieData = "data:image/jpeg;base64,"
                + Base64.getEncoder().encodeToString(jpegBytes);

        var result = service.checkIn(
                "EMP001", "49.47.130.241", "Desktop",
                null, null, null, selfieData);

        assertEquals("Check-in successful.", result.get("message"));
        assertEquals(11L, result.get("sessionId"));

        var captor = org.mockito.ArgumentCaptor.forClass(AttendanceSession.class);
        verify(attendanceRepository, times(2))
                .saveAndFlush(captor.capture());

        AttendanceSession savedSession = captor.getAllValues().get(1);
        String storedFilename = savedSession.getCheckInSelfiePath();

        assertNotNull(storedFilename);
        assertTrue(storedFilename.matches(
                "[0-9a-fA-F-]{36}\\.jpg"));
        assertArrayEquals(
                jpegBytes,
                Files.readAllBytes(tempDir.resolve(storedFilename)));
    }

    @Test
    void selfieLargerThan30KbShouldBeRejected() throws Exception {
        BufferedImage image = new BufferedImage(
                400, 400, BufferedImage.TYPE_INT_RGB);

        java.util.Random random = new java.util.Random(12345);
        for (int y = 0; y < image.getHeight(); y++) {
            for (int x = 0; x < image.getWidth(); x++) {
                image.setRGB(x, y, random.nextInt(0x1000000));
            }
        }

        ByteArrayOutputStream output = new ByteArrayOutputStream();
        assertTrue(ImageIO.write(image, "jpg", output));

        byte[] jpegBytes = output.toByteArray();
        assertTrue(jpegBytes.length > 30_000,
                "Test image must exceed the 30 KB selfie limit");

        String selfieData = "data:image/jpeg;base64,"
                + Base64.getEncoder().encodeToString(jpegBytes);

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> ReflectionTestUtils.invokeMethod(
                        service, "storeCheckInSelfie", selfieData));

        assertEquals(400, exception.getStatusCode().value());
        assertTrue(exception.getReason().contains("30 KB"));

        try (var files = Files.list(tempDir)) {
            assertEquals(0, files.count(),
                    "Rejected selfie must not be stored");
        }
    }

    @Test
    void employeeShouldNotAccessAnotherEmployeesSelfie() {
        AttendanceSession session = new AttendanceSession();

        Employee owner = new Employee();
        owner.setEmployeeId("EMP001");

        session.setEmployee(owner);
        session.setCheckInSelfiePath(
                "123e4567-e89b-12d3-a456-426614174000.jpg");

        when(attendanceRepository.findById(10L))
                .thenReturn(Optional.of(session));

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> service.getCheckInSelfie(10L, "EMP002", false));

        assertEquals(403, exception.getStatusCode().value());
    }

    @Test
    void adminShouldBeAbleToRetrieveStoredSelfie() throws Exception {
        String filename = "123e4567-e89b-12d3-a456-426614174000.jpg";
        byte[] expectedImage = new byte[] {
                (byte) 0xff, (byte) 0xd8, 1, 2, 3, (byte) 0xff, (byte) 0xd9
        };

        Files.write(tempDir.resolve(filename), expectedImage);

        AttendanceSession session = new AttendanceSession();
        session.setCheckInSelfiePath(filename);

        when(attendanceRepository.findById(10L))
                .thenReturn(Optional.of(session));

        byte[] actualImage = service.getCheckInSelfie(
                10L, "ADMIN001", true);

        assertArrayEquals(expectedImage, actualImage);
    }

    @Test
    void adminShouldBeAbleToRetrieveStoredCheckOutSelfie() throws Exception {
        String filename = "123e4567-e89b-12d3-a456-426614174000.jpg";
        byte[] expectedImage = new byte[] {
                (byte) 0xff, (byte) 0xd8, 4, 5, 6, (byte) 0xff, (byte) 0xd9
        };

        Files.write(tempDir.resolve(filename), expectedImage);

        AttendanceSession session = new AttendanceSession();
        session.setCheckOutSelfiePath(filename);

        when(attendanceRepository.findById(10L))
                .thenReturn(Optional.of(session));

        byte[] actualImage = service.getCheckOutSelfie(
                10L, "ADMIN001", true);

        assertArrayEquals(expectedImage, actualImage);
    }

    @Test
    void dashboardShouldReportSelfieAvailabilityFromActualFiles()
            throws Exception {
        String existing = "123e4567-e89b-12d3-a456-426614174000.jpg";
        String missing = "123e4567-e89b-12d3-a456-426614174001.jpg";
        Files.write(tempDir.resolve(existing), new byte[] {1, 2, 3});

        AttendanceSession session = new AttendanceSession();
        session.setCheckIn(LocalDateTime.now());
        session.setCheckInSelfiePath(existing);
        session.setCheckOutSelfiePath(missing);

        Map<String, Object> response = ReflectionTestUtils.invokeMethod(
                service, "sessionResponse", session);

        assertNotNull(response);
        assertEquals(true, response.get("hasCheckInSelfie"));
        assertEquals(false, response.get("hasCheckOutSelfie"));
    }

    @Test
    void missingSelfieShouldReturnNotFound() {
        AttendanceSession session = new AttendanceSession();
        session.setCheckInSelfiePath(null);

        when(attendanceRepository.findById(10L))
                .thenReturn(Optional.of(session));

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> service.getCheckInSelfie(10L, "ADMIN001", true));

        assertEquals(404, exception.getStatusCode().value());
    }
}
