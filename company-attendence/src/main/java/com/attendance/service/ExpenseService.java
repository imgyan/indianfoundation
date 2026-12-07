package com.attendance.service;

import java.io.IOException;

import java.math.BigDecimal;

import java.nio.file.Files;

import java.nio.file.Path;

import java.nio.file.Paths;

import java.nio.file.StandardCopyOption;

import java.time.LocalDate;

import java.time.LocalDateTime;

import java.time.ZoneId;

import java.util.LinkedHashMap;

import java.util.List;

import java.util.Locale;

import java.util.Map;

import java.util.Set;

import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;

import org.springframework.core.io.Resource;

import org.springframework.core.io.UrlResource;

import org.springframework.security.core.Authentication;

import org.springframework.stereotype.Service;

import org.springframework.transaction.annotation.Transactional;

import org.springframework.web.multipart.MultipartFile;

import com.attendance.entity.Employee;

import com.attendance.entity.Expense;

import com.attendance.repository.EmployeeRepository;

import com.attendance.repository.ExpenseRepository;

@Service

public class ExpenseService {

	private final ExpenseRepository expenseRepository;

	private final EmployeeRepository employeeRepository;

	private final NotificationService notificationService;

	private final Path uploadDirectory;

	private final ZoneId indiaZone = ZoneId.of("Asia/Kolkata");

	public ExpenseService(

			ExpenseRepository expenseRepository,

			EmployeeRepository employeeRepository,

			NotificationService notificationService,

			@Value("${app.upload.dir:./private-uploads/expenses}") String uploadDir) {

		this.expenseRepository = expenseRepository;

		this.employeeRepository = employeeRepository;

		this.notificationService = notificationService;

		this.uploadDirectory = Paths.get(uploadDir).toAbsolutePath().normalize();

		try {

			Files.createDirectories(this.uploadDirectory);

		} catch (IOException ex) {

			throw new IllegalStateException(

					"Could not initialize private expense storage.", ex

			);

		}

	}

	private Employee getLoggedInEmployee(Authentication authentication) {

		String loginId = authentication.getName();

		return employeeRepository

				.findByEmployeeIdOrUsername(loginId, loginId)

				.filter(Employee::isActive)

				.orElseThrow(() ->

				new RuntimeException("Employee account not found or inactive.")

				);

	}

	@Transactional

	public Map<String, Object> submitExpense(

			Authentication authentication,

			String title,

			String category,

			BigDecimal amount,

			LocalDate expenseDate,

			String description,

			MultipartFile file) throws IOException {

		Employee employee = getLoggedInEmployee(authentication);

		if (title == null || title.isBlank() || title.length() > 100) {

			throw new RuntimeException("Enter a title (maximum 100 characters).");

		}

		if (category == null || category.isBlank() || category.length() > 60) {

			throw new RuntimeException("Select a valid expense category.");

		}

		if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0

				|| amount.scale() > 2) {

			throw new RuntimeException("Enter a valid amount greater than zero (maximum 2 decimal places).");

		}

		if (expenseDate == null || expenseDate.isAfter(LocalDate.now(indiaZone))) {

			throw new RuntimeException("Enter a valid expense date. Future dates are not allowed.");

		}

		if (description != null && description.length() > 1000) {

			throw new RuntimeException("Description cannot exceed 1000 characters.");

		}

		validateFile(file);

		String extension = getExtension(file.getOriginalFilename());

		String storedName = UUID.randomUUID() + "." + extension;

		Path destination = uploadDirectory.resolve(storedName).normalize();

		if (!destination.startsWith(uploadDirectory)) {

			throw new RuntimeException("Invalid document path.");

		}

		try {

			Files.copy(file.getInputStream(), destination,

					StandardCopyOption.REPLACE_EXISTING);

			Expense expense = new Expense();

			expense.setEmployee(employee);

			expense.setTitle(title.trim());

			expense.setCategory(category.trim());

			expense.setAmount(amount);

			expense.setExpenseDate(expenseDate);

			expense.setDescription(

					description == null ? null : description.trim()

			);

			expense.setOriginalFileName(

					Paths.get(file.getOriginalFilename()).getFileName().toString()

			);

			expense.setStoredFileName(storedName);

			expense.setContentType(file.getContentType());

			expense.setFileSize(file.getSize());

			expense.setStatus("PENDING");

			Expense saved = expenseRepository.save(expense);

			notificationService.notifyAdminSubmission(
					employee,
					"EXPENSE",
					saved.getId(),
					saved.getTitle() + " - " + saved.getAmount()
			);

			return toResponse(saved);

		} catch (Exception ex) {

			Files.deleteIfExists(destination);

			throw ex;

		}

	}

	
	

@Transactional
public Map<String, Object> updateExpense(
        Long id,
        Authentication authentication,
        String title,
        String category,
        BigDecimal amount,
        LocalDate expenseDate,
        String description,
        MultipartFile file) throws IOException {

    Employee employee = getLoggedInEmployee(authentication);

    Expense expense = expenseRepository
            .findByIdAndEmployeeId(id, employee.getId())
            .orElseThrow(() ->
                    new RuntimeException("Expense claim not found or access denied."));

    if (!"PENDING".equals(expense.getStatus())) {
        throw new RuntimeException(
                "Only pending expense claims can be edited.");
    }

    // Validate expense details
    if (title == null || title.isBlank() || title.length() > 100) {
        throw new RuntimeException(
                "Enter a title (maximum 100 characters).");
    }

    if (category == null || category.isBlank() || category.length() > 60) {
        throw new RuntimeException("Select a valid expense category.");
    }

    if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0
            || amount.scale() > 2) {
        throw new RuntimeException("Enter a valid amount.");
    }

    if (expenseDate == null
            || expenseDate.isAfter(LocalDate.now(indiaZone))) {
        throw new RuntimeException("Invalid expense date.");
    }

    if (description != null && description.length() > 1000) {
        throw new RuntimeException(
                "Description cannot exceed 1000 characters.");
    }

    // Update expense information
    expense.setTitle(title.trim());
    expense.setCategory(category.trim());
    expense.setAmount(amount);
    expense.setExpenseDate(expenseDate);
    expense.setDescription(
            description == null ? null : description.trim());

    String newStoredName = null;
    Path newDestination = null;
    String oldStoredName = expense.getStoredFileName();

    try {
        // Replace attachment only when a new file is supplied
        if (file != null && !file.isEmpty()) {

            validateFile(file);

            String extension = getExtension(file.getOriginalFilename());

            newStoredName = UUID.randomUUID() + "." + extension;

            newDestination = uploadDirectory
                    .resolve(newStoredName).normalize();

            if (!newDestination.startsWith(uploadDirectory)) {
                throw new RuntimeException("Invalid document path.");
            }

            Files.copy(file.getInputStream(), newDestination);

            expense.setStoredFileName(newStoredName);
            expense.setOriginalFileName(
                    Paths.get(file.getOriginalFilename())
                            .getFileName().toString());
            expense.setContentType(file.getContentType());
            expense.setFileSize(file.getSize());
        }

        // Save updated claim
        Expense saved = expenseRepository.save(expense);

        // Remove old attachment only after successful save
        if (newStoredName != null && oldStoredName != null
                && !oldStoredName.equals(newStoredName)) {

            Path oldPath = uploadDirectory
                    .resolve(oldStoredName).normalize();

            if (oldPath.startsWith(uploadDirectory)) {
                Files.deleteIfExists(oldPath);
            }
        }

        return toResponse(saved);

    } catch (Exception ex) {

        // Remove newly uploaded file if update fails
        if (newDestination != null) {
            Files.deleteIfExists(newDestination);
        }

        throw ex;
    }
}

@Transactional
public void deleteExpense(
        Long id,
        Authentication authentication) throws IOException {

    Employee employee = getLoggedInEmployee(authentication);

    Expense expense = expenseRepository
            .findByIdAndEmployeeId(id, employee.getId())
            .orElseThrow(() ->
                    new RuntimeException("Expense claim not found or access denied."));

    if (!"PENDING".equals(expense.getStatus())) {
        throw new RuntimeException(
                "Only pending expense claims can be deleted.");
    }

    String storedName = expense.getStoredFileName();

    // Delete database record
    expenseRepository.delete(expense);

    // Delete private attachment
    if (storedName != null && !storedName.isBlank()) {

        Path filePath = uploadDirectory
                .resolve(storedName).normalize();

        if (filePath.startsWith(uploadDirectory)) {
            Files.deleteIfExists(filePath);
        }
    }
}

	
	
	
	private void validateFile(MultipartFile file) throws IOException {

		if (file == null || file.isEmpty()) {

			throw new RuntimeException("Please attach a bill or receipt.");

		}

		if (file.getSize() > 500 * 1024) {

			throw new RuntimeException("Each attachment must be 500 KB or smaller.");

		}

		String extension = getExtension(file.getOriginalFilename());

		if (!Set.of("pdf", "jpg", "jpeg", "png").contains(extension)) {

			throw new RuntimeException("Only PDF, JPG, JPEG and PNG files are allowed.");

		}

		byte[] header = file.getInputStream().readNBytes(8);

		boolean validSignature = switch (extension) {

		case "pdf" -> header.length >= 5

				&& header[0] == '%'

				&& header[1] == 'P'

				&& header[2] == 'D'

				&& header[3] == 'F'

				&& header[4] == '-';

		case "jpg", "jpeg" -> header.length >= 3

				&& (header[0] & 0xFF) == 0xFF

				&& (header[1] & 0xFF) == 0xD8

				&& (header[2] & 0xFF) == 0xFF;

		case "png" -> header.length >= 8

				&& (header[0] & 0xFF) == 0x89

				&& header[1] == 'P'

				&& header[2] == 'N'

				&& header[3] == 'G'

				&& (header[4] & 0xFF) == 0x0D

				&& (header[5] & 0xFF) == 0x0A

				&& (header[6] & 0xFF) == 0x1A

				&& (header[7] & 0xFF) == 0x0A;

		default -> false;

		};

		if (!validSignature) {

			throw new RuntimeException("The uploaded file does not match its file extension.");

		}

	}

	private String getExtension(String filename) {

		if (filename == null || !filename.contains(".")) {

			throw new RuntimeException("Invalid attachment filename.");

		}

		return filename.substring(filename.lastIndexOf('.') + 1)

				.toLowerCase(Locale.ROOT);

	}

	@Transactional(readOnly = true)

	public List<Map<String, Object>> getMyExpenses(Authentication authentication) {

		Employee employee = getLoggedInEmployee(authentication);

		return expenseRepository

				.findByEmployeeIdOrderBySubmittedAtDesc(employee.getId())

				.stream().map(this::toResponse).toList();

	}

	@Transactional(readOnly = true)

	public List<Map<String, Object>> getAllExpenses() {

		return expenseRepository.findAllByOrderBySubmittedAtDesc()

				.stream().map(this::toResponse).toList();

	}

	@Transactional

	public Map<String, Object> reviewExpense(

			Long id, String decision, String remarks) {

		Expense expense = expenseRepository.findById(id)

				.orElseThrow(() -> new RuntimeException("Expense claim not found."));

		if (!"PENDING".equals(expense.getStatus())) {

			throw new RuntimeException("This expense has already been reviewed.");

		}

		if (!"APPROVED".equals(decision) && !"REJECTED".equals(decision)) {

			throw new RuntimeException("Decision must be APPROVED or REJECTED.");

		}

		if (remarks != null && remarks.length() > 1000) {

			throw new RuntimeException("Remarks cannot exceed 1000 characters.");

		}

		if ("REJECTED".equals(decision)

				&& (remarks == null || remarks.isBlank())) {

			throw new RuntimeException("Please provide a reason for rejection.");

		}

		expense.setStatus(decision);

		expense.setAdminRemarks(

				remarks == null || remarks.isBlank() ? null : remarks.trim()

		);

		expense.setReviewedAt(LocalDateTime.now(indiaZone));

		Expense saved = expenseRepository.save(expense);

		if (saved.getEmployee() != null) {
			notificationService.notifyDecision(
					saved.getEmployee(), "EXPENSE", saved.getId(),
					decision, saved.getAdminRemarks()
			);
		}

		return toResponse(saved);

	}

	@Transactional(readOnly = true)

	public Resource getExpenseFile(

			Long id, Authentication authentication, boolean admin) throws IOException {

		Expense expense = expenseRepository.findById(id)

				.orElseThrow(() -> new RuntimeException("Expense claim not found."));

		if (!admin) {

			Employee employee = getLoggedInEmployee(authentication);

			if (expense.getEmployee() == null || !expense.getEmployee().getId().equals(employee.getId())) {

				throw new org.springframework.security.access.AccessDeniedException(

						"You cannot access another employee's expense document."

				);

			}

		}

		Path filePath = uploadDirectory.resolve(expense.getStoredFileName())

				.normalize();

		if (!filePath.startsWith(uploadDirectory) || !Files.exists(filePath)) {

			throw new RuntimeException("Expense attachment not found.");

		}

		return new UrlResource(filePath.toUri());

	}

	@Transactional(readOnly = true)

	public Expense getExpense(Long id) {

		return expenseRepository.findById(id)

				.orElseThrow(() -> new RuntimeException("Expense claim not found."));

	}

	private Map<String, Object> toResponse(Expense expense) {

		Map<String, Object> result = new LinkedHashMap<>();

		result.put("id", expense.getId());

		result.put("employeeId", expense.getEmployee() != null ? expense.getEmployee().getEmployeeId() : expense.getEmployeeIdSnapshot());

		result.put("employeeName", expense.getEmployee() != null ? expense.getEmployee().getName() : expense.getEmployeeNameSnapshot());

		result.put("title", expense.getTitle());

		result.put("category", expense.getCategory());

		result.put("amount", expense.getAmount());

		result.put("expenseDate", expense.getExpenseDate());

		result.put("description", expense.getDescription());

		result.put("status", expense.getStatus());

		result.put("adminRemarks", expense.getAdminRemarks());

		result.put("originalFileName", expense.getOriginalFileName());

		result.put("fileSize", expense.getFileSize());

		result.put("submittedAt", expense.getSubmittedAt());

		result.put("reviewedAt", expense.getReviewedAt());

		result.put("attachmentUrl", "/api/expenses/" + expense.getId() + "/attachment");

		return result;

	}

}