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
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.Base64;
import java.util.UUID;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import javax.imageio.ImageIO;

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

    private static final int MAX_ATTENDANCE_SELFIE_BYTES = 30_000;

    private static final ZoneId INDIA =
            ZoneId.of("Asia/Kolkata");

    @Value("${app.attendance.office.latitude:}") private String officeLatitudeConfig;
    @Value("${app.attendance.office.longitude:}") private String officeLongitudeConfig;
    @Value("${app.attendance.office.radius-meters:50}") private double officeRadiusMeters;
    @Value("${app.attendance.office.ips:}") private String officeIpConfig;
    @Value("${app.attendance.selfie.dir:/app/uploads/attendance-selfies}")
    private String selfieDirectory;
    private final EmployeeRepository employeeRepository;
    private final AttendanceSessionRepository attendanceRepository;

    public AttendanceService(
            EmployeeRepository employeeRepository,
            AttendanceSessionRepository attendanceRepository) {

        this.employeeRepository = employeeRepository;
        this.attendanceRepository = attendanceRepository;
    }

    @Transactional
    public Map<String, Object> checkIn(String employeeId, String ip, String userAgent,
            Double latitude, Double longitude, Double accuracy) {
        return checkIn(employeeId, ip, userAgent, latitude, longitude, accuracy, null);
    }

    @Transactional
    public Map<String, Object> checkIn(String employeeId, String ip, String userAgent,
            Double latitude, Double longitude, Double accuracy, String selfieData) {

        if (selfieData == null || selfieData.isBlank()) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "A selfie is required before check-in.");
        }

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

        if (selfieData != null && !selfieData.isBlank()) {
            session.setCheckInSelfiePath(storeCheckInSelfie(selfieData));
            attendanceRepository.saveAndFlush(session);
        }

        return Map.of(
                "message", "Check-in successful.",
                "checkIn", now.toString(),
                "sessionId", session.getId()
        );
    }

    @Transactional(readOnly = true)
    public byte[] getCheckInSelfie(Long sessionId, String requesterEmployeeId,
                                   boolean admin) {
        AttendanceSession session = attendanceRepository.findById(sessionId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Attendance session not found."));

        if (!admin) {
            Employee owner = session.getEmployee();
            if (owner == null || requesterEmployeeId == null
                    || !requesterEmployeeId.equals(owner.getEmployeeId())) {
                throw new ResponseStatusException(
                        HttpStatus.FORBIDDEN, "You can only view your own attendance selfie.");
            }
        }

        String filename = session.getCheckInSelfiePath();
        if (filename == null || !filename.matches(
                "[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}\\.jpg")) {
            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND, "No selfie is available for this session.");
        }

        try {
            Path directory = Path.of(selfieDirectory).toAbsolutePath().normalize();
            Path image = directory.resolve(filename).normalize();
            if (!directory.equals(image.getParent()) || !Files.isRegularFile(image)) {
                throw new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Selfie image not found.");
            }
            return Files.readAllBytes(image);
        } catch (IOException ex) {
            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND, "Selfie image not found.");
        }
    }

    @Transactional(readOnly = true)
    public byte[] getCheckOutSelfie(Long sessionId, String requesterEmployeeId,
                                    boolean admin) {
        AttendanceSession session = attendanceRepository.findById(sessionId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Attendance session not found."));

        if (!admin) {
            Employee owner = session.getEmployee();
            if (owner == null || requesterEmployeeId == null
                    || !requesterEmployeeId.equals(owner.getEmployeeId())) {
                throw new ResponseStatusException(
                        HttpStatus.FORBIDDEN, "You can only view your own attendance selfie.");
            }
        }

        String filename = session.getCheckOutSelfiePath();
        if (filename == null || !filename.matches(
                "[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}\\.jpg")) {
            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND, "No check-out selfie is available for this session.");
        }

        try {
            Path directory = Path.of(selfieDirectory).toAbsolutePath().normalize();
            Path image = directory.resolve(filename).normalize();
            if (!directory.equals(image.getParent()) || !Files.isRegularFile(image)) {
                throw new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Selfie image not found.");
            }
            return Files.readAllBytes(image);
        } catch (IOException ex) {
            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND, "Selfie image not found.");
        }
    }

    private String storeCheckInSelfie(String dataUrl) {
        try {
            final String prefix = "data:image/jpeg;base64,";
            final int maxEncodedLength =
                    4 * ((MAX_ATTENDANCE_SELFIE_BYTES + 2) / 3);

            if (dataUrl == null || !dataUrl.startsWith(prefix)) {
                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST, "Invalid selfie image. Please capture a JPEG image again.");
            }

            if (dataUrl.length() > prefix.length() + maxEncodedLength) {
                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST, "Selfie must be no larger than 30 KB.");
            }

            byte[] imageBytes = Base64.getDecoder().decode(dataUrl.substring(prefix.length()));
            if (imageBytes.length == 0
                    || imageBytes.length > MAX_ATTENDANCE_SELFIE_BYTES
                    || imageBytes.length < 4
                    || (imageBytes[0] & 0xff) != 0xff
                    || (imageBytes[1] & 0xff) != 0xd8) {
                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST, "Selfie must be a valid JPEG image no larger than 30 KB.");
            }

            try (javax.imageio.stream.ImageInputStream imageInput =
                    ImageIO.createImageInputStream(new ByteArrayInputStream(imageBytes))) {
                if (imageInput == null) {
                    throw new ResponseStatusException(
                            HttpStatus.BAD_REQUEST, "Invalid selfie image.");
                }

                var readers = ImageIO.getImageReaders(imageInput);
                if (!readers.hasNext()) {
                    throw new ResponseStatusException(
                            HttpStatus.BAD_REQUEST, "Invalid selfie image.");
                }

                var reader = readers.next();
                try {
                    reader.setInput(imageInput, true, true);

                    int width = reader.getWidth(0);
                    int height = reader.getHeight(0);

                    if (width <= 0 || height <= 0
                            || width > 3000 || height > 3000
                            || (long) width * height > 9_000_000L) {
                        throw new ResponseStatusException(
                                HttpStatus.BAD_REQUEST, "Invalid selfie image dimensions.");
                    }

                    if (reader.read(0) == null) {
                        throw new ResponseStatusException(
                                HttpStatus.BAD_REQUEST, "Invalid selfie image.");
                    }
                } finally {
                    reader.dispose();
                }
            }

            Path directory = Path.of(selfieDirectory).toAbsolutePath().normalize();
            Files.createDirectories(directory);
            String filename = UUID.randomUUID() + ".jpg";
            Path destination = directory.resolve(filename).normalize();
            if (!destination.getParent().equals(directory)) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid selfie destination.");
            }
            Files.write(destination, imageBytes);
            return filename;
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid selfie encoding.");
        } catch (IOException ex) {
            throw new ResponseStatusException(
                    HttpStatus.INTERNAL_SERVER_ERROR, "Unable to store the attendance selfie.");
        }
    }

    @Transactional
    public Map<String, Object> checkOut(String employeeId, String ip, String userAgent,
            Double latitude, Double longitude, Double accuracy) {
        return checkOut(employeeId, ip, userAgent, latitude, longitude, accuracy, null);
    }

    @Transactional
    public Map<String, Object> checkOut(String employeeId, String ip, String userAgent,
            Double latitude, Double longitude, Double accuracy, String selfieData) {

        if (selfieData == null || selfieData.isBlank()) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "A selfie is required before check-out.");
        }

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

        session.setCheckOutSelfiePath(storeCheckInSelfie(selfieData));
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


    /**
     * Builds management analytics from attendance sessions.
     * Employee snapshots are used when an employee account has been deleted.
     */
    @Transactional(readOnly = true)
    public Map<String, Object> getAttendanceAnalytics(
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

        List<AttendanceSession> sessions =
                attendanceRepository
                .findByCheckInGreaterThanEqualAndCheckInLessThanOrderByCheckInAsc(
                        from.atStartOfDay(),
                        to.plusDays(1).atStartOfDay());

        Map<String, Map<String, Object>> employees = new LinkedHashMap<>();
        Map<String, Set<LocalDate>> employeePresentDays = new LinkedHashMap<>();
        Map<String, Set<String>> employeeDepartments = new LinkedHashMap<>();
        Map<String, Map<String, Object>> departments = new LinkedHashMap<>();
        Map<String, Map<String, Object>> daily = new LinkedHashMap<>();
        Map<String, Set<String>> dailyEmployees = new LinkedHashMap<>();

        long completedSessions = 0;
        long openSessions = 0;
        long totalMinutes = 0;
        long automaticCheckouts = 0;

        for (AttendanceSession session : sessions) {
            Employee linkedEmployee = session.getEmployee();

            // Attendance snapshots represent the employee's details at check-in.
            // Use current profile values only for legacy records with missing snapshots.
            String employeeId = safe(session.getEmployeeIdSnapshot());
            if (employeeId.isBlank() && linkedEmployee != null) {
                employeeId = safe(linkedEmployee.getEmployeeId());
            }

            String employeeName = safe(session.getEmployeeNameSnapshot());
            if (employeeName.isBlank() && linkedEmployee != null) {
                employeeName = safe(linkedEmployee.getName());
            }

            String department = safe(session.getEmployeeDepartmentSnapshot());
            if (department.isBlank() && linkedEmployee != null) {
                department = safe(linkedEmployee.getDepartment());
            }

            if (employeeId.isBlank()) employeeId = "UNKNOWN-" + session.getId();
            if (employeeName.isBlank()) employeeName = "Unknown employee";
            if (department.isBlank()) department = "Unassigned";

            final String reportEmployeeId = employeeId;
            final String reportEmployeeName = employeeName;
            final String reportDepartment = department;

            LocalDate date = session.getCheckIn().toLocalDate();
            String dateKey = date.toString();
            employeePresentDays.computeIfAbsent(
                    employeeId, key -> new java.util.HashSet<>()).add(date);
            employeeDepartments.computeIfAbsent(
                    employeeId, key -> new java.util.HashSet<>()).add(department);

            boolean completed = session.getCheckOut() != null;
            long minutes = completed ? session.getDurationMinutes() : 0L;
            boolean automatic = completed
                    && "AUTOMATIC".equalsIgnoreCase(session.getCheckOutType());

            if (completed) {
                completedSessions++;
                totalMinutes += minutes;
            } else {
                openSessions++;
            }

            if (automatic) automaticCheckouts++;

            Map<String, Object> employee = employees.computeIfAbsent(
                    employeeId, key -> {
                        Map<String, Object> row = new LinkedHashMap<>();
                        row.put("employeeId", reportEmployeeId);
                        row.put("employeeName", reportEmployeeName);
                        row.put("department", reportDepartment);
                        row.put("daysPresent", 0L);
                        row.put("sessions", 0L);
                        row.put("completedSessions", 0L);
                        row.put("openSessions", 0L);
                        row.put("totalMinutes", 0L);
                        row.put("automaticCheckouts", 0L);
                        return row;
                    });

            employee.put("sessions", (Long) employee.get("sessions") + 1L);
            if (completed) {
                employee.put("completedSessions",
                        (Long) employee.get("completedSessions") + 1L);
                employee.put("totalMinutes",
                        (Long) employee.get("totalMinutes") + minutes);
            } else {
                employee.put("openSessions",
                        (Long) employee.get("openSessions") + 1L);
            }
            if (automatic) {
                employee.put("automaticCheckouts",
                        (Long) employee.get("automaticCheckouts") + 1L);
            }

            Map<String, Object> departmentRow = departments.computeIfAbsent(
                    department, key -> {
                        Map<String, Object> row = new LinkedHashMap<>();
                        row.put("department", reportDepartment);
                        row.put("sessions", 0L);
                        row.put("completedSessions", 0L);
                        row.put("openSessions", 0L);
                        row.put("totalMinutes", 0L);
                        row.put("automaticCheckouts", 0L);
                        row.put("employeeIds", new java.util.HashSet<String>());
                        return row;
                    });

            departmentRow.put("sessions",
                    (Long) departmentRow.get("sessions") + 1L);
            if (completed) {
                departmentRow.put("completedSessions",
                        (Long) departmentRow.get("completedSessions") + 1L);
                departmentRow.put("totalMinutes",
                        (Long) departmentRow.get("totalMinutes") + minutes);
            } else {
                departmentRow.put("openSessions",
                        (Long) departmentRow.get("openSessions") + 1L);
            }
            if (automatic) {
                departmentRow.put("automaticCheckouts",
                        (Long) departmentRow.get("automaticCheckouts") + 1L);
            }

            @SuppressWarnings("unchecked")
            Set<String> departmentEmployeeIds =
                    (Set<String>) departmentRow.get("employeeIds");
            departmentEmployeeIds.add(employeeId);

            Map<String, Object> day = daily.computeIfAbsent(
                    dateKey, key -> {
                        Map<String, Object> row = new LinkedHashMap<>();
                        row.put("date", dateKey);
                        row.put("sessions", 0L);
                        row.put("completedSessions", 0L);
                        row.put("openSessions", 0L);
                        row.put("totalMinutes", 0L);
                        row.put("employeeCount", 0L);
                        return row;
                    });

            day.put("sessions", (Long) day.get("sessions") + 1L);
            if (completed) {
                day.put("completedSessions",
                        (Long) day.get("completedSessions") + 1L);
                day.put("totalMinutes",
                        (Long) day.get("totalMinutes") + minutes);
            } else {
                day.put("openSessions", (Long) day.get("openSessions") + 1L);
            }

            dailyEmployees.computeIfAbsent(
                    dateKey, key -> new java.util.HashSet<>()).add(employeeId);
        }

        for (Map.Entry<String, Map<String, Object>> entry : employees.entrySet()) {
            Map<String, Object> row = entry.getValue();
            long daysPresent = employeePresentDays
                    .getOrDefault(entry.getKey(), java.util.Collections.emptySet())
                    .size();

            row.put("daysPresent", (long) daysPresent);

            Set<String> historicalDepartments = employeeDepartments
                    .getOrDefault(entry.getKey(), java.util.Collections.emptySet());
            row.put("department", historicalDepartments.size() > 1
                    ? "Multiple departments"
                    : historicalDepartments.stream().findFirst().orElse("Unassigned"));

            long minutes = (Long) row.get("totalMinutes");
            row.put("averageMinutesPerPresentDay",
                    daysPresent == 0 ? 0L
                            : Math.round(minutes / (double) daysPresent));
        }

        for (Map.Entry<String, Map<String, Object>> entry : departments.entrySet()) {
            Map<String, Object> row = entry.getValue();
            @SuppressWarnings("unchecked")
            Set<String> ids = (Set<String>) row.remove("employeeIds");
            row.put("employeeCount", ids.size());
        }

        for (Map.Entry<String, Map<String, Object>> entry : daily.entrySet()) {
            entry.getValue().put(
                    "employeeCount",
                    (long) dailyEmployees.get(entry.getKey()).size());
        }

        Map<String, Object> overview = new LinkedHashMap<>();
        overview.put("totalSessions", (long) sessions.size());
        overview.put("uniqueEmployees", employees.size());
        overview.put("completedSessions", completedSessions);
        overview.put("openSessions", openSessions);
        overview.put("totalMinutes", totalMinutes);
        overview.put("totalHours", Math.round(totalMinutes / 60.0 * 100.0) / 100.0);
        overview.put("averageMinutesPerCompletedSession",
                completedSessions == 0 ? 0L
                        : Math.round(totalMinutes / (double) completedSessions));
        overview.put("automaticCheckouts", automaticCheckouts);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("from", from.toString());
        result.put("to", to.toString());
        result.put("overview", overview);
        result.put("employees", new java.util.ArrayList<>(employees.values()));
        result.put("departments", new java.util.ArrayList<>(departments.values()));
        result.put("dailyTrend", new java.util.ArrayList<>(daily.values()));
        List<Map<String, Object>> analyticsSessions = sessions.stream()
                .map(session -> {
                    Map<String, Object> row =
                            new LinkedHashMap<>(sessionResponse(session));
                    Employee linkedEmployee = session.getEmployee();

                    String historicalEmployeeId =
                            safe(session.getEmployeeIdSnapshot());
                    if (historicalEmployeeId.isBlank() && linkedEmployee != null) {
                        historicalEmployeeId =
                                safe(linkedEmployee.getEmployeeId());
                    }

                    String historicalEmployeeName =
                            safe(session.getEmployeeNameSnapshot());
                    if (historicalEmployeeName.isBlank() && linkedEmployee != null) {
                        historicalEmployeeName = safe(linkedEmployee.getName());
                    }

                    String historicalDepartment =
                            safe(session.getEmployeeDepartmentSnapshot());
                    if (historicalDepartment.isBlank() && linkedEmployee != null) {
                        historicalDepartment =
                                safe(linkedEmployee.getDepartment());
                    }

                    row.put("employeeId", historicalEmployeeId.isBlank()
                            ? "UNKNOWN-" + session.getId() : historicalEmployeeId);
                    row.put("employeeName", historicalEmployeeName.isBlank()
                            ? "Unknown employee" : historicalEmployeeName);
                    row.put("department", historicalDepartment.isBlank()
                            ? "Unassigned" : historicalDepartment);
                    return row;
                })
                .toList();

        result.put("sessions", analyticsSessions);

        return result;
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

    // Approved office IP takes priority over GPS for this attendance event.
    // All other networks require valid GPS with accuracy of 50m or better.
    void requireValidLocation(Double latitude, Double longitude, Double accuracy,
                              String ip, String userAgent) {

        if (isConfiguredOfficeIp(ip)) {
            return;
        }

        if (latitude == null || longitude == null || accuracy == null) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "GPS location is required outside the approved office network. Please allow browser location access.");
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

        if (accuracy > 70) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "GPS accuracy must be 70 metres or better outside the approved office network.");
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

    private boolean selfieFileExists(String filename) {
        if (filename == null
                || !filename.matches(
                        "(?i)^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}\\.jpg$")) {
            return false;
        }

        try {
            Path directory =
                    Path.of(selfieDirectory).toAbsolutePath().normalize();
            Path file = directory.resolve(filename).normalize();

            return directory.equals(file.getParent())
                    && Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS);
        } catch (RuntimeException exception) {
            return false;
        }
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
        response.put("hasCheckInSelfie",
                selfieFileExists(session.getCheckInSelfiePath()));
        response.put("hasCheckOutSelfie",
                selfieFileExists(session.getCheckOutSelfiePath()));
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
