package com.attendance.controller;

import com.attendance.entity.Employee;
import com.attendance.repository.EmployeeRepository;
import com.attendance.repository.AttendanceSessionRepository;
import com.attendance.repository.ExpenseRepository;
import com.attendance.repository.LeaveRequestRepository;
import com.attendance.repository.PayrollRecordRepository;
import com.attendance.entity.PayrollRecord;
import com.attendance.service.NotificationService;
import com.attendance.service.EmployeeFileService;
import com.attendance.service.TaskService;
import com.attendance.entity.AttendanceSession;
import com.attendance.entity.Expense;
import com.attendance.entity.LeaveRequest;
import org.springframework.transaction.annotation.Transactional;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;
import org.springframework.security.core.Authentication;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ContentDisposition;
import org.springframework.web.multipart.MultipartFile;
import com.attendance.service.EmployeeFileService.FileDownload;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/admin/employees")
public class EmployeeController {

    private static final Logger log = LoggerFactory.getLogger(EmployeeController.class);

	private final EmployeeRepository employeeRepository;
	private final PasswordEncoder passwordEncoder;
    private final AttendanceSessionRepository attendanceRepository;
    private final ExpenseRepository expenseRepository;
    private final LeaveRequestRepository leaveRepository;
    private final PayrollRecordRepository payrollRecordRepository;
    private final NotificationService notificationService;
    private final EmployeeFileService employeeFileService;
    private final TaskService taskService;

    public EmployeeController(EmployeeRepository employeeRepository, PasswordEncoder passwordEncoder,
            AttendanceSessionRepository attendanceRepository, ExpenseRepository expenseRepository,
            LeaveRequestRepository leaveRepository,
            PayrollRecordRepository payrollRecordRepository,
            NotificationService notificationService,
            EmployeeFileService employeeFileService,
            TaskService taskService) {
        this.employeeRepository = employeeRepository;
        this.passwordEncoder = passwordEncoder;
        this.attendanceRepository = attendanceRepository;
        this.expenseRepository = expenseRepository;
        this.leaveRepository = leaveRepository;
        this.payrollRecordRepository = payrollRecordRepository;
        this.notificationService = notificationService;
        this.employeeFileService = employeeFileService;
        this.taskService = taskService;
    }

	@GetMapping
	public List<Map<String, Object>> getEmployees() {
		return employeeRepository.findAll().stream().map(this::toResponse).toList();
	}

	@PostMapping
	public ResponseEntity<?> addEmployee(@RequestBody EmployeeRequest request) {

		if (isBlank(request.employeeId()) || isBlank(request.username()) || isBlank(request.password())
				|| isBlank(request.name()) || request.joiningDate() == null) {
			return ResponseEntity.badRequest()
					.body(Map.of("message", "Employee ID, username, name, password and joining date are required."));
		}

		if (request.password().length() < 8) {
			return ResponseEntity.badRequest().body(Map.of("message", "Password must contain at least 8 characters."));
		}

		if (employeeRepository.existsByEmployeeId(request.employeeId())
				|| employeeRepository.existsByUsername(request.username())) {
			return ResponseEntity.status(HttpStatus.CONFLICT)
					.body(Map.of("message", "Employee ID or username already exists."));
		}

		Employee employee = new Employee();
		employee.setEmployeeId(request.employeeId().trim());
		employee.setUsername(request.username().trim());
		employee.setPassword(passwordEncoder.encode(request.password()));
		employee.setName(request.name().trim());
		employee.setEmail(request.email());
		employee.setPhone(request.phone());
		employee.setDepartment(request.department());
		employee.setDesignation(request.designation());
               employee.setJoiningDate(request.joiningDate().atStartOfDay());

		if (request.lastWorkingDate() != null
				&& employee.getJoiningDate() != null
				&& request.lastWorkingDate().isBefore(request.joiningDate())) {
			return ResponseEntity.badRequest().body(
					Map.of("message", "Last working date cannot be earlier than the joining date."));
		}
		employee.setLastWorkingDate(request.lastWorkingDate());

		employee.setRole("EMPLOYEE");
		employee.setActive(true);
		employee.setCreatedAt(LocalDateTime.now(ZoneId.of("Asia/Kolkata")));

		employeeRepository.save(employee);

		return ResponseEntity.status(HttpStatus.CREATED).body(Map.of("message", "Employee created successfully."));
	}

    @PutMapping("/{id}/reset-password")
    @Transactional
    public ResponseEntity<?> resetEmployeePassword(@PathVariable("id") Long id,
            @RequestBody(required = false) PasswordResetRequest request, Authentication authentication) {
        if (request == null || request.newPassword() == null || request.newPassword().length() < 8
                || request.newPassword().isBlank()) {
            return ResponseEntity.badRequest().body(Map.of("message", "Temporary password must contain at least 8 characters."));
        }
        try {
            Employee employee = employeeRepository.findById(id).orElse(null);
            if (employee == null) {
                log.warn("Admin password reset requested for missing employee database id {} by {}", id,
                        authentication == null ? "unknown" : authentication.getName());
                return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("message", "Employee account not found."));
            }
            if (!"EMPLOYEE".equalsIgnoreCase(employee.getRole())) {
                return ResponseEntity.badRequest().body(Map.of("message", "Only employee passwords can be reset here."));
            }
            employee.setPassword(passwordEncoder.encode(request.newPassword()));
            employeeRepository.saveAndFlush(employee);
            log.info("Admin {} reset password for employee {} (database id {})",
                    authentication == null ? "unknown" : authentication.getName(), employee.getEmployeeId(), id);
            return ResponseEntity.ok(Map.of("message", "Password reset saved successfully for employee "
                    + employee.getEmployeeId() + ". The employee can now sign in using the temporary password."));
        } catch (Exception ex) {
            log.error("Password reset failed for employee database id {}", id, ex);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("message", "Password reset could not be saved. Check the server log for the reset failure."));
        }
    }

	@PutMapping("/{id}")
	public ResponseEntity<?> updateEmployee(@PathVariable("id") Long id, @RequestBody EmployeeUpdateRequest request) {

		return employeeRepository.findById(id).map(employee -> {
			if (employee.getRole().equals("ADMIN")) {
				return ResponseEntity.badRequest()
						.body(Map.of("message", "Use a separate administrator account workflow."));
			}

			if (isBlank(request.name()) || isBlank(request.username())) {
				return ResponseEntity.badRequest().body(Map.of("message", "Name and username are required."));
			}

			boolean usernameTaken = employeeRepository.findByUsername(request.username())
					.filter(other -> !other.getId().equals(id)).isPresent();

			if (usernameTaken) {
				return ResponseEntity.status(HttpStatus.CONFLICT)
						.body(Map.of("message", "Username is already in use."));
			}

			employee.setName(request.name().trim());
			employee.setUsername(request.username().trim());
			employee.setEmail(request.email());
			employee.setPhone(request.phone());
			employee.setDepartment(request.department());
			                        employee.setDesignation(request.designation());
                        LocalDate joiningDate = request.joiningDate() != null
                                ? request.joiningDate()
                                : employee.getJoiningDate() == null
                                        ? null : employee.getJoiningDate().toLocalDate();

                        if (joiningDate == null) {
                                return ResponseEntity.badRequest().body(
                                        Map.of("message", "Please enter the employee's actual joining date."));
                        }

                        if (request.joiningDate() != null) {
                               employee.setJoiningDate(request.joiningDate().atStartOfDay());
                        }

                        if (request.lastWorkingDate() != null
                                && request.lastWorkingDate().isBefore(joiningDate)) {
                                return ResponseEntity.badRequest().body(
                                        Map.of("message", "Last working date cannot be earlier than the joining date."));
                        }

                        employee.setLastWorkingDate(request.lastWorkingDate());

			employeeRepository.save(employee);

			return ResponseEntity.ok(Map.of("message", "Employee updated successfully."));
		}).orElseGet(() -> ResponseEntity.notFound().build());
	}

	@DeleteMapping("/{id}")
	public ResponseEntity<?> deactivateEmployee(@PathVariable("id") Long id) {

		return employeeRepository.findById(id).map(employee -> {
			if (employee.getRole().equals("ADMIN")) {
				return ResponseEntity.badRequest()
						.body(Map.of("message", "Administrator account cannot be deactivated here."));
			}

			employee.setActive(false);
			employeeRepository.save(employee);

			return ResponseEntity.ok(Map.of("message", "Employee account deactivated successfully."));
		}).orElseGet(() -> ResponseEntity.notFound().build());
	}

    @PutMapping("/{id}/activate")
    public ResponseEntity<?> activateEmployee(@PathVariable("id") Long id) {
        return employeeRepository.findById(id).map(employee -> {
            if ("ADMIN".equals(employee.getRole())) {
                return ResponseEntity.badRequest().body(Map.of("message", "Administrator account cannot be activated here."));
            }
            employee.setActive(true);
            employeeRepository.save(employee);
            return ResponseEntity.ok(Map.of("message", "Employee account activated successfully."));
        }).orElseGet(() -> ResponseEntity.notFound().build());
    }

    /**
     * Permanently removes the employee login/account while retaining all historical
     * attendance, leave and expense records with immutable employee identity snapshots.
     */
    @DeleteMapping("/{id}/permanent")
    @Transactional
    public ResponseEntity<?> permanentlyDeleteEmployee(@PathVariable("id") Long id) {
        Employee employee = employeeRepository.findById(id).orElse(null);
        if (employee == null) return ResponseEntity.notFound().build();
        if ("ADMIN".equals(employee.getRole())) {
            return ResponseEntity.badRequest().body(Map.of("message", "Administrator account cannot be permanently deleted here."));
        }

        List<AttendanceSession> sessions = attendanceRepository.findByEmployeeIdOrderByCheckInDesc(id);
        for (AttendanceSession session : sessions) {
            session.setEmployeeIdSnapshot(employee.getEmployeeId());
            session.setEmployeeNameSnapshot(employee.getName());
            session.setEmployeeDepartmentSnapshot(employee.getDepartment());
            session.setEmployee(null);
        }
        attendanceRepository.saveAll(sessions);
        attendanceRepository.flush();

        List<Expense> expenses = expenseRepository.findByEmployeeIdOrderBySubmittedAtDesc(id);
        for (Expense expense : expenses) {
            expense.setEmployeeIdSnapshot(employee.getEmployeeId());
            expense.setEmployeeNameSnapshot(employee.getName());
            expense.setEmployeeDepartmentSnapshot(employee.getDepartment());
            expense.setEmployee(null);
        }
        expenseRepository.saveAll(expenses);
        expenseRepository.flush();

        List<LeaveRequest> leaveRequests = leaveRepository.findByEmployeeIdOrderByAppliedAtDesc(id);
        for (LeaveRequest request : leaveRequests) {
            request.setEmployeeIdSnapshot(employee.getEmployeeId());
            request.setEmployeeNameSnapshot(employee.getName());
            request.setEmployeeDepartmentSnapshot(employee.getDepartment());
            request.setEmployee(null);
        }
        leaveRepository.saveAll(leaveRequests);
        leaveRepository.flush();

        // Preserve employee documents and remove the profile photo after commit.
        employeeFileService.preserveFilesForPermanentDeletion(employee);

        // Preserve task assignment history before deleting the employee account.
        taskService.detachEmployeeAssignments(id);

        // Detach notifications before deleting the employee to avoid FK violations.
        notificationService.detachEmployeeNotifications(id);

        // Preserve payroll history while detaching the employee account.
        List<PayrollRecord> payrollRecords =
                payrollRecordRepository.findByEmployee_Id(id);
        for (PayrollRecord record : payrollRecords) {
            record.setEmployee(null);
        }
        payrollRecordRepository.saveAll(payrollRecords);
        payrollRecordRepository.flush();

        employeeRepository.delete(employee);
        employeeRepository.flush();
        return ResponseEntity.ok(Map.of(
            "message", "Employee account permanently deleted. Attendance, leave, expense and task history has been preserved."
        ));
    }


    // Admin-only employee profile photo and document management.
    @GetMapping("/{id}/photo")
    public ResponseEntity<Resource> getEmployeePhoto(@PathVariable("id") Long id) throws IOException {
        return employeeFileResponse(employeeFileService.getEmployeePhoto(id), true);
    }

    @DeleteMapping("/{id}/photo")
    public ResponseEntity<?> deleteEmployeePhoto(@PathVariable("id") Long id) throws IOException {
        employeeFileService.deleteEmployeePhoto(id);
        return ResponseEntity.ok(Map.of("message", "Employee profile photo deleted."));
    }

    @GetMapping("/{id}/documents")
    public ResponseEntity<?> getEmployeeDocuments(@PathVariable("id") Long id) {
        return ResponseEntity.ok(employeeFileService.getEmployeeDocuments(id));
    }

    @GetMapping("/{id}/documents/{documentId}")
    public ResponseEntity<Resource> getEmployeeDocument(
            @PathVariable("id") Long id,
            @PathVariable("documentId") Long documentId) throws IOException {
        return employeeFileResponse(employeeFileService.getEmployeeDocument(id, documentId), false);
    }

    @DeleteMapping("/{id}/documents/{documentId}")
    public ResponseEntity<?> deleteEmployeeDocument(
            @PathVariable("id") Long id,
            @PathVariable("documentId") Long documentId) throws IOException {
        employeeFileService.deleteEmployeeDocument(id, documentId);
        return ResponseEntity.ok(Map.of("message", "Employee document deleted."));
    }

    private ResponseEntity<Resource> employeeFileResponse(FileDownload file, boolean inline) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.parseMediaType(file.contentType()));
        headers.setContentDisposition((inline
                ? ContentDisposition.inline()
                : ContentDisposition.attachment())
                .filename(file.originalFileName())
                .build());
        headers.setCacheControl("private, no-store");
        headers.set("X-Content-Type-Options", "nosniff");
        return ResponseEntity.ok().headers(headers).body(file.resource());
    }

    private Map<String, Object> toResponse(Employee employee) {
        return Map.ofEntries(
                Map.entry("id", employee.getId()),
                Map.entry("employeeId", employee.getEmployeeId()),
                Map.entry("username", employee.getUsername()),
                Map.entry("name", employee.getName()),
                Map.entry("email", employee.getEmail() == null ? "" : employee.getEmail()),
                Map.entry("phone", employee.getPhone() == null ? "" : employee.getPhone()),
                Map.entry("department", employee.getDepartment() == null ? "" : employee.getDepartment()),
                Map.entry("designation", employee.getDesignation() == null ? "" : employee.getDesignation()),
                Map.entry("role", employee.getRole()),
                Map.entry("active", employee.isActive()),
                Map.entry("joiningDate", employee.getJoiningDate() == null
                        ? "" : employee.getJoiningDate().toLocalDate().toString()),
                Map.entry("lastWorkingDate", employee.getLastWorkingDate() == null
                        ? "" : employee.getLastWorkingDate().toString())
        );
}

        private boolean isBlank(String value) {
		return value == null || value.isBlank();
	}

	public record EmployeeRequest(String employeeId, String username, String password, String name, String email,
			String phone, String department, String designation, LocalDate joiningDate, LocalDate lastWorkingDate) {
	}

	public record EmployeeUpdateRequest(String username, String name, String email, String phone, String department,
			String designation, LocalDate joiningDate, LocalDate lastWorkingDate) {
	}

	public record PasswordResetRequest(String newPassword) {
	}
}
