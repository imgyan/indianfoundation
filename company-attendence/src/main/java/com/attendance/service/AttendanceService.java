package com.attendance.service;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.LinkedHashMap;
import java.util.Arrays;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.attendance.entity.AttendanceSession;
import com.attendance.entity.Employee;
import com.attendance.repository.AttendanceSessionRepository;
import com.attendance.repository.EmployeeRepository;

@Service
public class AttendanceService {

    private static final ZoneId INDIA =
            ZoneId.of("Asia/Kolkata");

    @Value("${app.attendance.office.latitude:}") private String officeLatitudeConfig;
    @Value("${app.attendance.office.longitude:}") private String officeLongitudeConfig;
    @Value("${app.attendance.office.radius-meters:50}") private double officeRadiusMeters;
    @Value("${app.attendance.office.ips:}") private String officeIpConfig;

    private final EmployeeRepository employeeRepository;
    private final AttendanceSessionRepository attendanceRepository;

    public AttendanceService(
            EmployeeRepository employeeRepository,
            AttendanceSessionRepository attendanceRepository) {

        this.employeeRepository = employeeRepository;
        this.attendanceRepository = attendanceRepository;
    }

    @Transactional
    public Map<String, Object> checkIn(String employeeId, String ip, String userAgent, Double latitude, Double longitude, Double accuracy) {

        requireValidLocation(latitude, longitude, accuracy, ip, userAgent);

        Employee employee = getEmployeeForUpdate(employeeId);

        if (!employee.isActive()) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN, "Employee account is inactive.");
        }

        if (attendanceRepository.existsOpenSessionForEmployee(
                employee.getId())) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "You are already checked in. Please check out first.");
        }

        LocalDateTime now = LocalDateTime.now(INDIA);

        AttendanceSession session = new AttendanceSession();
        session.setEmployee(employee);
        session.setCheckIn(now);
        session.setCheckOut(null);
        session.setCheckOutType("MANUAL");
        // Check-out metadata is intentionally left empty until the employee checks out.
        session.setEmployeeIdSnapshot(employee.getEmployeeId());
        session.setEmployeeNameSnapshot(employee.getName());
        session.setEmployeeDepartmentSnapshot(employee.getDepartment());
        session.setCheckInIp(ip);
        session.setCheckInUserAgent(userAgent);
        session.setCheckInDevice(deviceFrom(userAgent));
        session.setCheckInOs(osFrom(userAgent));
        session.setCheckInBrowser(browserFrom(userAgent));
        session.setCheckInLatitude(validLatitude(latitude));
        session.setCheckInLongitude(validLongitude(longitude));
        session.setCheckInAccuracy(validAccuracy(accuracy));

        attendanceRepository.saveAndFlush(session);

        return Map.of(
                "message", "Check-in successful.",
                "checkIn", now.toString(),
                "sessionId", session.getId()
        );
    }

    @Transactional
    public Map<String, Object> checkOut(String employeeId, String ip, String userAgent, Double latitude, Double longitude, Double accuracy) {

        requireValidLocation(latitude, longitude, accuracy, ip, userAgent);

        Employee employee = getEmployeeForUpdate(employeeId);

        AttendanceSession session = attendanceRepository
                .findFirstOpenByEmployeeId(
                        employee.getId())
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.CONFLICT,
                        "No open attendance session found."));

        LocalDateTime now = LocalDateTime.now(INDIA);

        if (now.isBefore(session.getCheckIn())) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Check-out time cannot be before check-in time.");
        }

        session.setCheckOut(now);
        session.setCheckOutType("MANUAL");
        session.setCheckOutIp(ip);
        session.setCheckOutUserAgent(userAgent);
        session.setCheckOutDevice(deviceFrom(userAgent));
        session.setCheckOutOs(osFrom(userAgent));
        session.setCheckOutBrowser(browserFrom(userAgent));
        session.setCheckOutLatitude(validLatitude(latitude));
        session.setCheckOutLongitude(validLongitude(longitude));
        session.setCheckOutAccuracy(validAccuracy(accuracy));

        attendanceRepository.saveAndFlush(session);

        return Map.of(
                "message", "Check-out successful.",
                "checkIn", session.getCheckIn().toString(),
                "checkOut", now.toString(),
                "durationMinutes", session.getDurationMinutes()
        );
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getToday(String employeeId) {

        Employee employee = employeeRepository
                .findByEmployeeId(employeeId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Employee not found."));

        LocalDate today = LocalDate.now(INDIA);

        LocalDateTime start = today.atStartOfDay();
        LocalDateTime end = today.plusDays(1).atStartOfDay();

        List<AttendanceSession> sessions =
                attendanceRepository
                .findEmployeeSessionsBetween(
                        employee.getId(), start, end);

        long totalMinutes = sessions.stream()
                .mapToLong(session -> {
                    if (session.getCheckOut() != null) {
                        return session.getDurationMinutes();
                    }

                    return Duration.between(
                            session.getCheckIn(),
                            LocalDateTime.now(INDIA)
                    ).toMinutes();
                })
                .sum();

        boolean currentlyWorking = sessions.stream()
                .anyMatch(AttendanceSession::isCurrentlyWorking);

        return Map.of(
                "date", today.toString(),
                "employeeId", employee.getEmployeeId(),
                "totalMinutes", totalMinutes,
                "totalHours", String.format(
                        "%d hours %02d minutes",
                        totalMinutes / 60, totalMinutes % 60),
                "currentlyWorking", currentlyWorking,
                "sessions", sessions.stream()
                        .map(this::sessionResponse)
                        .toList()
        );
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> getHistory(
            String employeeId, LocalDate from, LocalDate to) {

        if (from == null || to == null || to.isBefore(from)) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Please provide a valid date range.");
        }

        if (Duration.between(from.atStartOfDay(),
                to.plusDays(1).atStartOfDay()).toDays() > 366) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Maximum history range is 366 days.");
        }

        Employee employee = employeeRepository
                .findByEmployeeId(employeeId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Employee not found."));

        List<AttendanceSession> sessions =
                attendanceRepository
                .findEmployeeSessionsBetween(
                        employee.getId(),
                        from.atStartOfDay(),
                        to.plusDays(1).atStartOfDay());

        return sessions.stream()
                .map(this::sessionResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> getAllAttendance(
            LocalDate from, LocalDate to) {

        if (from == null || to == null || to.isBefore(from)) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Please provide a valid date range.");
        }

        if (Duration.between(from.atStartOfDay(),
                to.plusDays(1).atStartOfDay()).toDays() > 366) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Maximum report range is 366 days.");
        }

        return attendanceRepository
                .findByCheckInGreaterThanEqualAndCheckInLessThanOrderByCheckInAsc(
                        from.atStartOfDay(),
                        to.plusDays(1).atStartOfDay())
                .stream()
                .map(this::sessionResponse)
                .toList();
    }

    private Employee getEmployeeForUpdate(String employeeId) {

        Employee employee = employeeRepository
                .findByEmployeeId(employeeId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Employee not found."));

        return employeeRepository.findById(employee.getId())
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Employee not found."));
    }

    // GPS readings above 50m are accepted only from the configured office IP
    // and a desktop browser. Mobile and all other networks remain GPS-strict.
    void requireValidLocation(Double latitude, Double longitude, Double accuracy,
                              String ip, String userAgent) {
        if (latitude == null || longitude == null || accuracy == null) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Location is required. Please enable device location and allow browser location access.");
        }

        if (!Double.isFinite(latitude) || latitude < -90 || latitude > 90
                || !Double.isFinite(longitude) || longitude < -180 || longitude > 180) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "Invalid GPS coordinates. Please try again.");
        }

        if (!Double.isFinite(accuracy) || accuracy < 0 || accuracy > 100000) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "Invalid GPS accuracy. Please try again.");
        }

        boolean officeDesktop = isConfiguredOfficeIp(ip)
                && "Desktop".equals(deviceFrom(userAgent));

        if (accuracy > 50 && !officeDesktop) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "GPS accuracy must be 50 metres or better. Only an approved office desktop can use the office-network fallback.");
        }
    }

    private String safe(String v) { return v == null ? "" : v; }
    private Double validLatitude(Double v) { return v != null && v >= -90 && v <= 90 ? v : null; }
    private Double validLongitude(Double v) { return v != null && v >= -180 && v <= 180 ? v : null; }
    private Double validAccuracy(Double v) { return v != null && v >= 0 && v <= 100000 ? v : null; }

    private String locationLabel(Double lat, Double lon, String ip) {
        // A configured office network IP takes priority over GPS for this individual event.
        // This allows Office labeling when browser GPS is unavailable or inaccurate.
        if (isConfiguredOfficeIp(ip)) return "OFFICE";
        if (lat == null || lon == null) return "LOCATION_UNAVAILABLE";
        try {
            if (officeLatitudeConfig == null || officeLatitudeConfig.isBlank() || officeLongitudeConfig == null || officeLongitudeConfig.isBlank()) return "LOCATION_CAPTURED";
            double distance = distanceMeters(lat, lon, Double.parseDouble(officeLatitudeConfig), Double.parseDouble(officeLongitudeConfig));
            return distance <= officeRadiusMeters ? "OFFICE" : "REMOTE";
        } catch (Exception ex) { return "LOCATION_CAPTURED"; }
    }
    private boolean isConfiguredOfficeIp(String ip) {
        if (ip == null || ip.isBlank() || officeIpConfig == null || officeIpConfig.isBlank()) return false;
        String candidate = normalizeIp(ip);
        Set<String> configured = Arrays.stream(officeIpConfig.split(","))
                .map(this::normalizeIp)
                .filter(value -> !value.isBlank())
                .collect(Collectors.toSet());
        return configured.contains(candidate);
    }

    private String normalizeIp(String ip) {
        if (ip == null) return "";
        String value = ip.trim();
        // Remove IPv6 brackets and an optional port from bracketed addresses.
        if (value.startsWith("[") && value.contains("]")) value = value.substring(1, value.indexOf("]"));
        // Normalize IPv4-mapped IPv6 addresses to their IPv4 representation.
        String lower = value.toLowerCase(Locale.ROOT);
        if (lower.startsWith("::ffff:")) value = value.substring(7);
        return value.toLowerCase(Locale.ROOT);
    }

    private double distanceMeters(double lat1, double lon1, double lat2, double lon2) {
        double r = 6371000d; double p1 = Math.toRadians(lat1), p2 = Math.toRadians(lat2);
        double dp = Math.toRadians(lat2-lat1), dl = Math.toRadians(lon2-lon1);
        double a = Math.sin(dp/2)*Math.sin(dp/2)+Math.cos(p1)*Math.cos(p2)*Math.sin(dl/2)*Math.sin(dl/2);
        return 2*r*Math.atan2(Math.sqrt(a), Math.sqrt(1-a));
    }

    private String deviceFrom(String ua) {
        if (ua == null) return "Unknown";
        String u=ua.toLowerCase();
        if (u.contains("ipad") || u.contains("tablet")) return "Tablet";
        if (u.contains("mobile") || u.contains("android") || u.contains("iphone")) return "Mobile";
        return "Desktop";
    }
    private String osFrom(String ua) {
        if (ua == null) return "Unknown";
        String u=ua.toLowerCase();
        if (u.contains("windows")) return "Windows";
        if (u.contains("android")) return "Android";
        if (u.contains("iphone") || u.contains("ipad") || u.contains("ios")) return "iOS";
        if (u.contains("mac os") || u.contains("macintosh")) return "macOS";
        if (u.contains("linux")) return "Linux";
        return "Unknown";
    }
    private String browserFrom(String ua) {
        if (ua == null) return "Unknown";
        String u=ua.toLowerCase();
        if (u.contains("edg/")) return "Edge";
        if (u.contains("chrome/") && !u.contains("chromium")) return "Chrome";
        if (u.contains("firefox/")) return "Firefox";
        if (u.contains("safari/") && !u.contains("chrome")) return "Safari";
        return "Unknown";
    }

    private Map<String, Object> sessionResponse(
            AttendanceSession session) {

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("id", session.getId());
        response.put("employeeId", session.getEmployee() != null ? session.getEmployee().getEmployeeId() : (session.getEmployeeIdSnapshot() == null ? "" : session.getEmployeeIdSnapshot()));
        response.put("employeeName", session.getEmployee() != null ? session.getEmployee().getName() : (session.getEmployeeNameSnapshot() == null ? "" : session.getEmployeeNameSnapshot()));
        response.put("date", session.getCheckIn().toLocalDate().toString());
        response.put("checkIn", session.getCheckIn().toString());
        response.put("checkOut", session.getCheckOut() == null ? "" : session.getCheckOut().toString());
        response.put("checkOutType", session.getCheckOutType() == null ? "MANUAL" : session.getCheckOutType());
        response.put("durationMinutes", session.getDurationMinutes());
        response.put("status", session.getCheckOut() == null ? "WORKING" : "COMPLETED");
        // Device metadata must be included in attendance responses so the admin UI can display it.
        response.put("checkInIp", safe(session.getCheckInIp()));
        response.put("checkInUserAgent", safe(session.getCheckInUserAgent()));
        response.put("checkInDevice", safe(session.getCheckInDevice()));
        response.put("checkInOs", safe(session.getCheckInOs()));
        response.put("checkInBrowser", safe(session.getCheckInBrowser()));
        response.put("checkInLatitude", session.getCheckInLatitude());
        response.put("checkInLongitude", session.getCheckInLongitude());
        response.put("checkInAccuracy", session.getCheckInAccuracy());
        response.put("checkInLocationLabel", locationLabel(session.getCheckInLatitude(), session.getCheckInLongitude(), session.getCheckInIp()));
        response.put("checkOutIp", safe(session.getCheckOutIp()));
        response.put("checkOutUserAgent", safe(session.getCheckOutUserAgent()));
        response.put("checkOutDevice", safe(session.getCheckOutDevice()));
        response.put("checkOutOs", safe(session.getCheckOutOs()));
        response.put("checkOutBrowser", safe(session.getCheckOutBrowser()));
        response.put("checkOutLatitude", session.getCheckOutLatitude());
        response.put("checkOutLongitude", session.getCheckOutLongitude());
        response.put("checkOutAccuracy", session.getCheckOutAccuracy());
        response.put("checkOutLocationLabel", locationLabel(session.getCheckOutLatitude(), session.getCheckOutLongitude(), session.getCheckOutIp()));
        return response;
    }
}
