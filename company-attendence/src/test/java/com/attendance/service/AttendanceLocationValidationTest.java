package com.attendance.service;

import java.lang.reflect.Field;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

import static org.junit.jupiter.api.Assertions.*;

class AttendanceLocationValidationTest {

    private static final String OFFICE_IP = "49.47.130.241";

    private AttendanceService service;

    @BeforeEach
    void setUp() throws Exception {
        service = new AttendanceService(null, null);

        Field field = AttendanceService.class.getDeclaredField("officeIpConfig");
        field.setAccessible(true);
        field.set(service, OFFICE_IP);
    }

    @Test
    void officeIpShouldAcceptMissingGps() {
        assertDoesNotThrow(() ->
                service.requireValidLocation(null, null, null, OFFICE_IP, "Mobile"));
    }

    @Test
    void officeIpShouldAcceptMobileAccuracyAbove50Metres() {
        assertDoesNotThrow(() ->
                service.requireValidLocation(
                        23.3467, 85.3224, 55.0, OFFICE_IP, "Mobile"));
    }

    @Test
    void officeIpShouldAcceptDesktopWithoutGps() {
        assertDoesNotThrow(() ->
                service.requireValidLocation(null, null, null, OFFICE_IP, "Desktop"));
    }

    @Test
    void nonOfficeIpShouldAcceptAccuracyExactly50Metres() {
        assertDoesNotThrow(() ->
                service.requireValidLocation(
                        23.325587, 85.301383, 50.0,
                        "203.0.113.10", "Desktop"));
    }

    @Test
    void nonOfficeIpShouldAcceptAccuracy55Metres() {
        assertDoesNotThrow(() ->
                service.requireValidLocation(
                        23.325587, 85.301383, 55.0,
                        "203.0.113.10", "Desktop"));
    }

    @Test
    void nonOfficeIpShouldAcceptAccuracyExactly70Metres() {
        assertDoesNotThrow(() ->
                service.requireValidLocation(
                        23.325587, 85.301383, 70.0,
                        "203.0.113.10", "Desktop"));
    }

    @Test
    void nonOfficeIpShouldRejectAccuracyAbove70Metres() {
        assertRejected("203.0.113.10", 23.325587, 85.301383, 70.01);
    }

    @Test
    void nonOfficeIpShouldRejectMissingGps() {
        assertRejected("203.0.113.10", null, null, null);
    }

    @Test
    void nonOfficeIpShouldRejectInvalidLatitude() {
        assertRejected("203.0.113.10", 91.0, 85.301383, 10.0);
    }

    @Test
    void nonOfficeIpShouldRejectInvalidLongitude() {
        assertRejected("203.0.113.10", 23.325587, 181.0, 10.0);
    }

    @Test
    void nonOfficeIpShouldRejectNegativeAccuracy() {
        assertRejected("203.0.113.10", 23.325587, 85.301383, -1.0);
    }

    @Test
    void nonOfficeIpShouldRejectAccuracyAboveMaximum() {
        assertRejected("203.0.113.10", 23.325587, 85.301383, 100001.0);
    }

    private void assertRejected(
            String ip, Double latitude, Double longitude, Double accuracy) {

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> service.requireValidLocation(
                        latitude, longitude, accuracy, ip, "Desktop"));

        assertEquals(400, exception.getStatusCode().value());
    }
}
