package com.attendance.service;

import java.lang.reflect.Field;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

import static org.junit.jupiter.api.Assertions.*;

class AttendanceLocationValidationTest {

    private static final String OFFICE_IP = "49.47.130.241";

    private static final String DESKTOP_UA =
            "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 Chrome/120.0 Safari/537.36";

    private static final String MOBILE_UA =
            "Mozilla/5.0 (Linux; Android 14; Pixel) AppleWebKit/537.36 Chrome/120.0 Mobile Safari/537.36";

    private static final String TABLET_UA =
            "Mozilla/5.0 (iPad; CPU OS 17_0 like Mac OS X) AppleWebKit/605.1.15";

    private AttendanceService service;

    @BeforeEach
    void setUp() throws Exception {
        service = new AttendanceService(null, null);

        Field field = AttendanceService.class.getDeclaredField("officeIpConfig");
        field.setAccessible(true);
        field.set(service, OFFICE_IP);
    }

    @Test
    void officeDesktopShouldAcceptAccuracyAbove50Metres() {
        assertDoesNotThrow(() ->
                service.requireValidLocation(
                        23.3467, 85.3224, 55.0,
                        OFFICE_IP, DESKTOP_UA));
    }

    @Test
    void officeDesktopShouldAcceptAccuracyExactly50Metres() {
        assertDoesNotThrow(() ->
                service.requireValidLocation(
                        23.3467, 85.3224, 50.0,
                        OFFICE_IP, DESKTOP_UA));
    }

    @Test
    void officeMobileShouldRejectAccuracyAbove50Metres() {
        assertRejected(OFFICE_IP, MOBILE_UA, 55.0);
    }

    @Test
    void nonOfficeDesktopShouldRejectAccuracyAbove50Metres() {
        assertRejected("203.0.113.10", DESKTOP_UA, 55.0);
    }

    @Test
    void officeTabletShouldRejectAccuracyAbove50Metres() {
        assertRejected(OFFICE_IP, TABLET_UA, 55.0);
    }

    @Test
    void anyDeviceShouldRejectAccuracyAboveAllowedLimit() {
        assertRejected(OFFICE_IP, DESKTOP_UA, 100001.0);
    }

    @Test
    void anyDeviceShouldRejectInvalidCoordinates() {
        assertThrows(ResponseStatusException.class, () ->
                service.requireValidLocation(
                        91.0, 85.3224, 10.0,
                        OFFICE_IP, DESKTOP_UA));
    }

    @Test
    void anyDeviceShouldRejectMissingLocation() {
        assertThrows(ResponseStatusException.class, () ->
                service.requireValidLocation(
                        null, 85.3224, 10.0,
                        OFFICE_IP, DESKTOP_UA));
    }

    private void assertRejected(String ip, String userAgent, double accuracy) {
        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> service.requireValidLocation(
                        23.3467, 85.3224, accuracy, ip, userAgent));

        assertEquals(400, exception.getStatusCode().value());
    }
}
