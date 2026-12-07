package com.attendance.controller;
import java.time.LocalDate;
import java.util.Map;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import jakarta.servlet.http.HttpServletRequest;

import com.attendance.service.AttendanceService;

@RestController
@RequestMapping("/api/attendance")
public class AttendanceController {

    private final AttendanceService attendanceService;

    @Value("${app.attendance.trusted-proxy-address:172.17.0.1}")
    private String trustedProxyAddress;

    public AttendanceController(AttendanceService attendanceService) {
        this.attendanceService = attendanceService;
    }

    @PostMapping("/check-in")
    public ResponseEntity<?> checkIn(Authentication authentication, HttpServletRequest request, @RequestBody(required=false) Map<String, Object> location) {
        String selfie = location != null && location.get("selfie") != null
                ? String.valueOf(location.get("selfie")) : null;
        return ResponseEntity.ok(attendanceService.checkIn(authentication.getName(),
                clientIp(request), request.getHeader("User-Agent"),
                latitude(location), longitude(location), accuracy(location), selfie));
    }

    @GetMapping("/{sessionId}/selfie")
    public ResponseEntity<byte[]> checkInSelfie(
            @org.springframework.web.bind.annotation.PathVariable Long sessionId,
            Authentication authentication) {
        boolean admin = authentication.getAuthorities().stream()
                .anyMatch(authority -> "ROLE_ADMIN".equals(authority.getAuthority()));

        byte[] image = attendanceService.getCheckInSelfie(
                sessionId, authentication.getName(), admin);

        return ResponseEntity.ok()
                .contentType(MediaType.IMAGE_JPEG)
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .header("X-Content-Type-Options", "nosniff")
                .body(image);
    }

    @GetMapping("/{sessionId}/check-out-selfie")
    public ResponseEntity<byte[]> checkOutSelfie(
            @PathVariable Long sessionId,
            Authentication authentication) {
        boolean admin = authentication.getAuthorities().stream()
                .anyMatch(authority -> "ROLE_ADMIN".equals(authority.getAuthority()));

        byte[] image = attendanceService.getCheckOutSelfie(
                sessionId, authentication.getName(), admin);

        return ResponseEntity.ok()
                .contentType(MediaType.IMAGE_JPEG)
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .header("X-Content-Type-Options", "nosniff")
                .body(image);
    }

    @PostMapping("/check-out")
    public ResponseEntity<?> checkOut(Authentication authentication, HttpServletRequest request, @RequestBody(required=false) Map<String, Object> location) {
        String selfie = location != null && location.get("selfie") != null
                ? String.valueOf(location.get("selfie")) : null;
        return ResponseEntity.ok(attendanceService.checkOut(authentication.getName(),
                clientIp(request), request.getHeader("User-Agent"),
                latitude(location), longitude(location), accuracy(location), selfie));
    }

    private Double latitude(Map<String,Object> data) { return number(data, "latitude"); }
    private Double longitude(Map<String,Object> data) { return number(data, "longitude"); }
    private Double accuracy(Map<String,Object> data) { return number(data, "accuracy"); }
    private Double number(Map<String,Object> data, String key) {
        if (data == null || data.get(key) == null) return null;
        try { double v = Double.parseDouble(String.valueOf(data.get(key))); return Double.isFinite(v) ? v : null; } catch (Exception e) { return null; }
    }

    private String clientIp(HttpServletRequest request) {
        String remoteAddress = request.getRemoteAddr();

        // Only trust X-Real-IP when the request came from our Nginx proxy.
        if (remoteAddress == null || !remoteAddress.equals(trustedProxyAddress)) {
            return remoteAddress;
        }

        String realIp = request.getHeader("X-Real-IP");
        return realIp != null && !realIp.isBlank()
                ? realIp.trim()
                : remoteAddress;
    }

    @GetMapping("/today")
    public ResponseEntity<?> today(Authentication authentication) {

        return ResponseEntity.ok(
                attendanceService.getToday(authentication.getName()));
    }

    @GetMapping("/history")
    public ResponseEntity<?> history(
            Authentication authentication,
            @RequestParam(name = "from")
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
            LocalDate from,
            @RequestParam(name = "to")
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
            LocalDate to) {

        return ResponseEntity.ok(
                attendanceService.getHistory(
                        authentication.getName(), from, to));
    }


    @GetMapping("/admin/reports/analytics")
    public ResponseEntity<?> adminReportAnalytics(
            Authentication authentication,
            @RequestParam(name = "from")
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
            LocalDate from,
            @RequestParam(name = "to")
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
            LocalDate to) {

        if (authentication.getAuthorities().stream()
                .noneMatch(authority ->
                        authority.getAuthority().equals("ROLE_ADMIN"))) {
            return ResponseEntity.status(403)
                    .body(Map.of("message", "Admin access required."));
        }

        return ResponseEntity.ok(
                attendanceService.getAttendanceAnalytics(from, to));
    }

    @GetMapping("/admin/reports")
    public ResponseEntity<?> adminReports(
            Authentication authentication,
            @RequestParam(name = "from")
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
            LocalDate from,
            @RequestParam(name = "to")
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
            LocalDate to) {

        if (authentication.getAuthorities().stream()
                .noneMatch(authority ->
                        authority.getAuthority().equals("ROLE_ADMIN"))) {
            return ResponseEntity.status(403)
                    .body(Map.of("message", "Admin access required."));
        }

        return ResponseEntity.ok(
                attendanceService.getAllAttendance(from, to));
    }
}
