package com.attendance.service;

import com.attendance.entity.Employee;
import com.attendance.entity.EmployeeDocument;
import com.attendance.repository.EmployeeDocumentRepository;
import com.attendance.repository.EmployeeRepository;
import com.attendance.repository.EmployeeFilePermissionRequestRepository;
import com.attendance.repository.EmployeePhotoSubmissionRepository;
import com.attendance.repository.EmployeeDocumentRequirementRepository;
import com.attendance.service.NotificationService;
import com.attendance.entity.EmployeeFilePermissionRequest;
import com.attendance.entity.EmployeePhotoSubmission;
import com.attendance.entity.EmployeeDocumentRequirement;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.LocalDateTime;
import java.time.LocalDate;
import java.time.DayOfWeek;
import java.time.ZoneId;
import java.time.temporal.TemporalAdjusters;
import java.util.List;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Service
public class EmployeeFileService {

    private static final Logger log = LoggerFactory.getLogger(EmployeeFileService.class);

    private static final long PHOTO_LIMIT = 1024L * 1024L;
    private static final long DOCUMENT_LIMIT = 100L * 1024L;

    private static final Set<String> IMAGE_TYPES = Set.of("jpg", "jpeg", "png");
    private static final Set<String> DOCUMENT_TYPES = Set.of("pdf", "jpg", "jpeg", "png");

    private final EmployeeRepository employeeRepository;
    private final EmployeeDocumentRepository documentRepository;
    private final EmployeeFilePermissionRequestRepository permissionRequestRepository;
    private final EmployeePhotoSubmissionRepository photoSubmissionRepository;
    private final EmployeeDocumentRequirementRepository documentRequirementRepository;
    private final NotificationService notificationService;
    private final Path photoDirectory;
    private final Path documentDirectory;

    public EmployeeFileService(
            EmployeeRepository employeeRepository,
            EmployeeDocumentRepository documentRepository,
            EmployeeFilePermissionRequestRepository permissionRequestRepository,
            EmployeePhotoSubmissionRepository photoSubmissionRepository,
            EmployeeDocumentRequirementRepository documentRequirementRepository,
            NotificationService notificationService,
            @Value("${app.employee.photo.dir:/app/uploads/employee-photos}") String photoDirectory,
            @Value("${app.employee.documents.dir:/app/uploads/employee-documents}") String documentDirectory) {

        this.employeeRepository = employeeRepository;
        this.documentRepository = documentRepository;
        this.permissionRequestRepository = permissionRequestRepository;
        this.photoSubmissionRepository = photoSubmissionRepository;
        this.documentRequirementRepository = documentRequirementRepository;
        this.notificationService = notificationService;
        this.photoDirectory = Path.of(photoDirectory).toAbsolutePath().normalize();
        this.documentDirectory = Path.of(documentDirectory).toAbsolutePath().normalize();

        try {
            Files.createDirectories(this.photoDirectory);
            Files.createDirectories(this.documentDirectory);
        } catch (IOException ex) {
            throw new IllegalStateException("Could not initialize employee file storage.", ex);
        }
    }

    /**
     * Preserves employee document history and schedules profile-photo cleanup
     * only after the employee deletion transaction commits.
     */
    @Transactional(rollbackFor = Exception.class)
    public void preserveFilesForPermanentDeletion(Employee employee) {
        List<EmployeeDocument> documents =
                documentRepository.findByEmployee_IdOrderByUploadedAtDesc(employee.getId());

        for (EmployeeDocument document : documents) {
            document.setEmployeeIdSnapshot(employee.getEmployeeId());
            document.setEmployeeNameSnapshot(employee.getName());
            document.setEmployee(null);
        }
        documentRepository.saveAll(documents);
        documentRepository.flush();

        String oldPhoto = employee.getProfilePhotoFileName();
        employee.setProfilePhotoFileName(null);
        employeeRepository.saveAndFlush(employee);

        if (oldPhoto == null || oldPhoto.isBlank()) {
            return;
        }

        deleteAfterCommit(safePath(photoDirectory, oldPhoto),
                "profile photo after employee deletion");
    }

    private static final Map<String, String> DOCUMENT_CATEGORIES = Map.of(
            "AADHAAR", "Aadhaar",
            "PAN", "PAN",
            "EDUCATION_CERTIFICATES", "Education Certificates",
            "BANK_DETAILS", "Bank Details",
            "EXPERIENCE_LETTERS", "Experience Letters",
            "OTHER_DOCUMENTS", "Other Documents"
    );

    @Transactional(readOnly = true)
    public List<Map<String, Object>> getMyPermissionRequests(Authentication authentication) {
        Employee employee = getCurrentEmployee(authentication);
        return permissionRequestRepository
                .findByEmployee_IdOrderByRequestedAtDesc(employee.getId())
                .stream().map(request -> {
                    Map<String, Object> item = new LinkedHashMap<>();
                    item.put("id", request.getId());
                    item.put("fileType", request.getFileType());
                    item.put("documentCategory", request.getDocumentCategory());
                    item.put("status", request.getStatus());
                    item.put("adminRemarks", request.getAdminRemarks());
                    item.put("requestedAt", request.getRequestedAt());
                    item.put("reviewedAt", request.getReviewedAt());
                    item.put("reviewedBy", request.getReviewedByName());
                    return item;
                }).toList();
    }

    private void ensureDefaultDocumentRequirements() {
        for (Map.Entry<String, String> category : DOCUMENT_CATEGORIES.entrySet()) {
            if (!documentRequirementRepository.existsByCategoryKey(category.getKey())) {
                EmployeeDocumentRequirement requirement = new EmployeeDocumentRequirement();
                requirement.setCategoryKey(category.getKey());
                requirement.setLabel(category.getValue());
                requirement.setRequired(Set.of("AADHAAR", "PAN", "BANK_DETAILS")
                        .contains(category.getKey()));
                requirement.setActive(true);
                documentRequirementRepository.save(requirement);
            }
        }
        documentRequirementRepository.flush();
    }

    @Transactional
    public List<Map<String, Object>> getDocumentRequirements(Authentication authentication) {
        getCurrentEmployee(authentication);
        ensureDefaultDocumentRequirements();
        return documentRequirementRepository.findByActiveTrueOrderByIdAsc()
                .stream().map(requirement -> {
                    Map<String, Object> item = new LinkedHashMap<>();
                    item.put("category", requirement.getCategoryKey());
                    item.put("label", requirement.getLabel());
                    item.put("required", requirement.isRequired());
                    item.put("active", requirement.isActive());
                    return item;
                }).toList();
    }

    @Transactional
    public Map<String, Object> getMyDocumentChecklist(Authentication authentication) {
        Employee employee = getCurrentEmployee(authentication);
        ensureDefaultDocumentRequirements();
        List<EmployeeDocument> documents =
                documentRepository.findByEmployee_IdOrderByUploadedAtDesc(employee.getId());

        List<Map<String, Object>> categories = new ArrayList<>();
        for (EmployeeDocumentRequirement requirement :
                documentRequirementRepository.findByActiveTrueOrderByIdAsc()) {
            EmployeeDocument latest = documents.stream()
                    .filter(document -> requirement.getCategoryKey()
                            .equalsIgnoreCase(document.getDocumentCategory() == null
                                    ? "" : document.getDocumentCategory()))
                    .findFirst().orElse(null);

            Map<String, Object> item = new LinkedHashMap<>();
            item.put("category", requirement.getCategoryKey());
            item.put("label", requirement.getLabel());
            item.put("required", requirement.isRequired());

            if (latest == null) {
                item.put("status", "MISSING");
                item.put("document", null);
            } else {
                String status = latest.getEffectiveVerificationStatus();
                item.put("status", "APPROVED".equals(status) ? "VERIFIED" : status);
                item.put("document", documentMetadata(latest));
            }
            categories.add(item);
        }

        long legacyVerifiedCount = documents.stream()
                .filter(document -> document.getDocumentCategory() == null
                        || document.getDocumentCategory().isBlank())
                .filter(document -> "APPROVED".equals(
                        document.getEffectiveVerificationStatus()))
                .count();

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("categories", categories);
        result.put("legacyUncategorizedVerifiedCount", legacyVerifiedCount);
        result.put("totalDocuments", documents.size());
        return result;
    }

    /**
     * Sends at most one missing-required-document reminder per employee,
     * category, and ISO week. Pending/rejected submissions are handled by
     * their separate review notifications and are not reminded here.
     */
    @Transactional
    public int notifyMissingRequiredDocuments() {
        ensureDefaultDocumentRequirements();

        LocalDate weekStart = LocalDate.now(ZoneId.of("Asia/Kolkata"))
                .with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        String weekKey = weekStart.toString();

        List<EmployeeDocumentRequirement> requiredCategories =
                documentRequirementRepository.findByActiveTrueOrderByIdAsc()
                        .stream()
                        .filter(EmployeeDocumentRequirement::isRequired)
                        .toList();

        int remindersCreated = 0;

        for (Employee employee : employeeRepository.findByActiveTrue()) {
            if (!"EMPLOYEE".equalsIgnoreCase(employee.getRole())) {
                continue;
            }

            List<EmployeeDocument> documents =
                    documentRepository.findByEmployee_IdOrderByUploadedAtDesc(employee.getId());

            for (EmployeeDocumentRequirement requirement : requiredCategories) {
                EmployeeDocument latest = documents.stream()
                        .filter(document -> requirement.getCategoryKey()
                                .equalsIgnoreCase(document.getDocumentCategory() == null
                                        ? "" : document.getDocumentCategory()))
                        .findFirst()
                        .orElse(null);

                if (latest == null) {
                    if (notificationService.notifyMissingRequiredDocument(
                            employee,
                            requirement.getCategoryKey(),
                            requirement.getLabel(),
                            weekKey)) {
                        remindersCreated++;
                    }
                    continue;
                }

                String status = latest.getEffectiveVerificationStatus();
                // Pending uploads and rejected uploads already have their own
                // employee notifications and should not receive missing reminders.
                if ("PENDING".equalsIgnoreCase(status)
                        || "REJECTED".equalsIgnoreCase(status)) {
                    continue;
                }
            }
        }

        return remindersCreated;
    }

    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> requestUploadPermission(
            Authentication authentication, String fileType, String documentCategory) {
        Employee employee = getCurrentEmployee(authentication);
        String normalizedType = fileType == null ? "" : fileType.trim().toUpperCase(Locale.ROOT);
        String normalizedCategory = documentCategory == null || documentCategory.isBlank()
                ? null : documentCategory.trim().toUpperCase(Locale.ROOT);

        if (!Set.of("PHOTO", "DOCUMENT").contains(normalizedType)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose PHOTO or DOCUMENT.");
        }
        if ("PHOTO".equals(normalizedType)) {
            normalizedCategory = null;
        } else if (normalizedCategory == null || !DOCUMENT_CATEGORIES.containsKey(normalizedCategory)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose a valid document category.");
        }

        if ("DOCUMENT".equals(normalizedType)) {
            final String categoryKey = normalizedCategory;
            EmployeeDocumentRequirement requirement = documentRequirementRepository
                    .findByCategoryKey(categoryKey).orElseGet(() -> {
                        EmployeeDocumentRequirement created = new EmployeeDocumentRequirement();
                        created.setCategoryKey(categoryKey);
                        created.setLabel(DOCUMENT_CATEGORIES.get(categoryKey));
                        created.setRequired(Set.of("AADHAAR", "PAN", "BANK_DETAILS").contains(categoryKey));
                        created.setActive(true);
                        return documentRequirementRepository.save(created);
                    });
            if (!requirement.isActive()) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "This document category is not currently available.");
            }
        }

        if ("ADMIN".equalsIgnoreCase(employee.getRole())) {
            return Map.of("status", "NOT_REQUIRED",
                    "message", "Administrators can upload their own files directly; permission is not required.");
        }

        var latest = permissionRequestRepository
                .findFirstByEmployee_IdAndFileTypeAndDocumentCategoryOrderByRequestedAtDesc(
                        employee.getId(), normalizedType, normalizedCategory);
        if (latest.isPresent() && Set.of("PENDING", "APPROVED").contains(latest.get().getStatus())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "A permission request is already pending or an approved upload permission is unused.");
        }

        EmployeeFilePermissionRequest request = new EmployeeFilePermissionRequest();
        request.setEmployee(employee);
        request.setEmployeeIdSnapshot(employee.getEmployeeId());
        request.setEmployeeNameSnapshot(employee.getName());
        request.setFileType(normalizedType);
        request.setDocumentCategory(normalizedCategory);
        request.setStatus("PENDING");
        EmployeeFilePermissionRequest saved = permissionRequestRepository.saveAndFlush(request);

        notificationService.notifyFileWorkflowAdmins(employee, "PERMISSION_REQUEST", saved.getId(),
                "requested permission to upload " + ("PHOTO".equals(normalizedType)
                        ? "a profile photo" : DOCUMENT_CATEGORIES.get(normalizedCategory)) + ".");
        return Map.of("id", saved.getId(), "status", saved.getStatus(),
                "message", "Permission request submitted for administrator approval.");
    }

    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> uploadMyPhoto(Authentication authentication, MultipartFile file)
            throws IOException {
        Employee employee = getCurrentEmployee(authentication);
        validateFile(file, PHOTO_LIMIT, IMAGE_TYPES,
                "Profile photos must be JPG, JPEG or PNG and 1 MB or smaller.");
        boolean adminUpload = "ADMIN".equalsIgnoreCase(employee.getRole());
        EmployeeFilePermissionRequest permission = null;
        if (!adminUpload) {
            permission = permissionRequestRepository
                    .findFirstByEmployee_IdAndFileTypeAndDocumentCategoryOrderByRequestedAtDesc(
                            employee.getId(), "PHOTO", null)
                    .filter(request -> "APPROVED".equals(request.getStatus()))
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN,
                            "Administrator permission is required before uploading a profile photo."));
        }

        String extension = extension(file.getOriginalFilename());
        String storedName = UUID.randomUUID() + "." + extension;
        Path destination = safePath(photoDirectory, storedName);
        EmployeePhotoSubmission submission = new EmployeePhotoSubmission();
        submission.setEmployee(employee);
        submission.setEmployeeIdSnapshot(employee.getEmployeeId());
        submission.setEmployeeNameSnapshot(employee.getName());
        submission.setOriginalFileName(cleanOriginalName(file.getOriginalFilename()));
        submission.setStoredFileName(storedName);
        submission.setContentType(contentType(extension));
        submission.setFileSize(file.getSize());
        submission.setStatus(adminUpload ? "APPROVED" : "PENDING");

        try {
            Files.write(destination, file.getBytes(), StandardOpenOption.CREATE_NEW);
            deleteAfterRollback(destination, "new profile photo after transaction rollback");
            EmployeePhotoSubmission saved = photoSubmissionRepository.saveAndFlush(submission);

            if (adminUpload) {
                String oldPhoto = employee.getProfilePhotoFileName();
                employee.setProfilePhotoFileName(storedName);
                employeeRepository.saveAndFlush(employee);

                if (oldPhoto != null && !oldPhoto.isBlank() && !oldPhoto.equals(storedName)) {
                    deleteAfterCommit(safePath(photoDirectory, oldPhoto),
                            "previous administrator profile photo after replacement");
                }

                return Map.of("id", saved.getId(), "status", saved.getStatus(),
                        "message", "Profile photo uploaded and activated successfully.");
            }

            permission.setStatus("CONSUMED");
            permissionRequestRepository.saveAndFlush(permission);
            notificationService.notifyFileWorkflowAdmins(employee, "PHOTO_SUBMISSION", saved.getId(),
                    "uploaded a profile photo awaiting verification.");
            return Map.of("id", saved.getId(), "status", saved.getStatus(),
                    "message", "Profile photo submitted and is awaiting administrator verification.");
        } catch (Exception ex) {
            Files.deleteIfExists(destination);
            throw ex;
        }
    }

    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> uploadEmployeePhoto(Long employeeId, MultipartFile file)
            throws IOException {
        throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                "Administrators review employee photo submissions; they do not upload photos on employees' behalf.");
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> getPendingPermissionRequests(Authentication authentication) {
        requireAdmin(authentication);
        return permissionRequestRepository.findByStatusOrderByRequestedAtAsc("PENDING")
                .stream().map(request -> {
                    Map<String, Object> item = new java.util.LinkedHashMap<>();
                    item.put("id", request.getId());
                    item.put("employeeId", request.getEmployeeIdSnapshot());
                    item.put("employeeName", request.getEmployeeNameSnapshot());
                    item.put("fileType", request.getFileType());
                    item.put("documentCategory", request.getDocumentCategory());
                    item.put("status", request.getStatus());
                    item.put("requestedAt", request.getRequestedAt());
                    return item;
                }).toList();
    }

    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> reviewPermissionRequest(
            Authentication authentication, Long requestId, String decision, String remarks) {
        Employee admin = requireAdmin(authentication);
        EmployeeFilePermissionRequest request = permissionRequestRepository.findById(requestId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Permission request not found."));

        if (!"PENDING".equals(request.getStatus())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "This permission request has already been reviewed.");
        }

        String status = normalizeDecision(decision);
        String reason = remarks == null ? "" : remarks.trim();
        if ("REJECTED".equals(status) && reason.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "A reason is required when rejecting a permission request.");
        }

        request.setStatus(status);
        request.setAdminRemarks(reason.isBlank() ? null : reason);
        request.setReviewedBy(admin);
        request.setReviewedByName(admin.getName());
        request.setReviewedAt(LocalDateTime.now());
        permissionRequestRepository.saveAndFlush(request);

        String fileDescription = "PHOTO".equals(request.getFileType())
                ? "profile photo" : DOCUMENT_CATEGORIES.getOrDefault(
                        request.getDocumentCategory(), "document");
        notificationService.notifyFileWorkflowEmployee(
                request.getEmployee(),
                "Upload permission " + status.toLowerCase(Locale.ROOT),
                "Your request to upload " + fileDescription + " was "
                        + status.toLowerCase(Locale.ROOT)
                        + (reason.isBlank() ? "." : ". Reason: " + reason),
                "FILE_PERMISSION",
                request.getId());

        return Map.of("id", request.getId(), "status", status,
                "message", "Permission request " + status.toLowerCase(Locale.ROOT) + ".");
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> getMyPhotoSubmissions(Authentication authentication) {
        Employee employee = getCurrentEmployee(authentication);
        return photoSubmissionRepository.findByEmployee_IdOrderByUploadedAtDesc(employee.getId())
                .stream().map(submission -> {
                    Map<String, Object> item = new LinkedHashMap<>();
                    item.put("id", submission.getId());
                    item.put("fileName", submission.getOriginalFileName());
                    item.put("fileSize", submission.getFileSize());
                    item.put("status", submission.getStatus());
                    item.put("adminRemarks", submission.getAdminRemarks());
                    item.put("uploadedAt", submission.getUploadedAt());
                    item.put("reviewedAt", submission.getReviewedAt());
                    item.put("reviewedBy", submission.getReviewedByName());
                    return item;
                }).toList();
    }

    @Transactional(readOnly = true)
    public FileDownload getPhotoSubmissionForAdmin(Authentication authentication, Long submissionId)
            throws IOException {
        requireAdmin(authentication);
        EmployeePhotoSubmission submission = photoSubmissionRepository.findById(submissionId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Photo submission not found."));
        Path path = safePath(photoDirectory, submission.getStoredFileName());
        if (!Files.isRegularFile(path)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND,
                    "Submitted profile photo file not found.");
        }
        return new FileDownload(new UrlResource(path.toUri()), submission.getContentType(),
                submission.getOriginalFileName());
    }

    @Transactional
    public List<Map<String, Object>> getAllDocumentRequirements(Authentication authentication) {
        requireAdmin(authentication);
        ensureDefaultDocumentRequirements();
        return documentRequirementRepository.findAll().stream()
                .sorted(java.util.Comparator.comparing(EmployeeDocumentRequirement::getId))
                .map(requirement -> {
                    Map<String, Object> item = new LinkedHashMap<>();
                    item.put("category", requirement.getCategoryKey());
                    item.put("label", requirement.getLabel());
                    item.put("required", requirement.isRequired());
                    item.put("active", requirement.isActive());
                    item.put("updatedAt", requirement.getUpdatedAt());
                    return item;
                }).toList();
    }

    @Transactional
    public Map<String, Object> updateDocumentRequirement(
            Authentication authentication, String category, Boolean required, Boolean active) {
        requireAdmin(authentication);
        String key = category == null ? "" : category.trim().toUpperCase(Locale.ROOT);
        EmployeeDocumentRequirement requirement = documentRequirementRepository.findByCategoryKey(key)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Document category not found."));
        if (required != null) requirement.setRequired(required);
        if (active != null) requirement.setActive(active);
        documentRequirementRepository.saveAndFlush(requirement);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("category", requirement.getCategoryKey());
        result.put("label", requirement.getLabel());
        result.put("required", requirement.isRequired());
        result.put("active", requirement.isActive());
        result.put("updatedAt", requirement.getUpdatedAt());
        return result;
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> getPendingPhotoSubmissions(Authentication authentication) {
        requireAdmin(authentication);
        return photoSubmissionRepository.findByStatusOrderByUploadedAtAsc("PENDING")
                .stream().map(submission -> {
                    Map<String, Object> item = new java.util.LinkedHashMap<>();
                    item.put("id", submission.getId());
                    item.put("employeeId", submission.getEmployeeIdSnapshot());
                    item.put("employeeName", submission.getEmployeeNameSnapshot());
                    item.put("fileName", submission.getOriginalFileName());
                    item.put("fileSize", submission.getFileSize());
                    item.put("uploadedAt", submission.getUploadedAt());
                    item.put("status", submission.getStatus());
                    return item;
                }).toList();
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> getPendingDocumentReviews(Authentication authentication) {
        requireAdmin(authentication);
        return documentRepository.findAllByOrderByUploadedAtDesc().stream()
                .filter(document -> "PENDING".equals(document.getEffectiveVerificationStatus()))
                .map(this::documentMetadata).toList();
    }

    @Transactional(readOnly = true)
    public FileDownload getPendingDocumentForAdmin(Authentication authentication, Long documentId)
            throws IOException {
        requireAdmin(authentication);
        EmployeeDocument document = documentRepository.findById(documentId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Employee document not found."));
        if (!"PENDING".equals(document.getEffectiveVerificationStatus())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "This document is not awaiting verification.");
        }
        return documentDownload(document);
    }

    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> reviewPhotoSubmission(
            Authentication authentication, Long submissionId, String decision, String remarks) {
        Employee admin = requireAdmin(authentication);
        EmployeePhotoSubmission submission = photoSubmissionRepository.findById(submissionId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Photo submission not found."));

        if (!"PENDING".equals(submission.getStatus())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "This photo submission has already been reviewed.");
        }

        String status = normalizeDecision(decision);
        String reason = remarks == null ? "" : remarks.trim();
        if ("REJECTED".equals(status) && reason.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "A reason is required when rejecting a profile photo.");
        }

        if ("APPROVED".equals(status)) {
            Employee employee = submission.getEmployee();
            String oldPhoto = employee.getProfilePhotoFileName();
            employee.setProfilePhotoFileName(submission.getStoredFileName());
            employeeRepository.saveAndFlush(employee);
            if (oldPhoto != null && !oldPhoto.isBlank()
                    && !oldPhoto.equals(submission.getStoredFileName())) {
                deleteAfterCommit(safePath(photoDirectory, oldPhoto),
                        "previous profile photo after replacement approval");
            }
        }

        submission.setStatus(status);
        submission.setAdminRemarks(reason.isBlank() ? null : reason);
        submission.setReviewedBy(admin);
        submission.setReviewedByName(admin.getName());
        submission.setReviewedAt(LocalDateTime.now());
        photoSubmissionRepository.saveAndFlush(submission);

        notificationService.notifyFileWorkflowEmployee(
                submission.getEmployee(),
                "Profile photo " + status.toLowerCase(Locale.ROOT),
                "Your submitted profile photo was " + status.toLowerCase(Locale.ROOT)
                        + (reason.isBlank() ? "." : ". Reason: " + reason),
                "PHOTO_SUBMISSION",
                submission.getId());

        return Map.of("id", submission.getId(), "status", status,
                "message", "Profile photo " + status.toLowerCase(Locale.ROOT) + ".");
    }

    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> reviewDocument(
            Authentication authentication, Long documentId, String decision, String remarks) {
        Employee admin = requireAdmin(authentication);
        EmployeeDocument document = documentRepository.findById(documentId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Employee document not found."));

        if (!"PENDING".equals(document.getEffectiveVerificationStatus())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "This document has already been reviewed.");
        }

        String status = normalizeDecision(decision);
        String reason = remarks == null ? "" : remarks.trim();
        if ("REJECTED".equals(status) && reason.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "A reason is required when rejecting a document.");
        }

        document.setVerificationStatus(status);
        document.setReviewRemarks(reason.isBlank() ? null : reason);
        document.setReviewedBy(admin);
        document.setReviewedByName(admin.getName());
        document.setReviewedAt(LocalDateTime.now());
        documentRepository.saveAndFlush(document);

        notificationService.notifyFileWorkflowEmployee(
                document.getEmployee(),
                "Document " + status.toLowerCase(Locale.ROOT),
                "Your " + DOCUMENT_CATEGORIES.getOrDefault(
                        document.getDocumentCategory(), "document")
                        + " was " + status.toLowerCase(Locale.ROOT)
                        + (reason.isBlank() ? "." : ". Reason: " + reason)
                        + ("REJECTED".equals(status)
                                ? " Please submit a replacement after requesting upload permission."
                                : "."),
                "EMPLOYEE_DOCUMENT",
                document.getId());

        return Map.of("id", document.getId(), "status", status,
                "message", "Document " + status.toLowerCase(Locale.ROOT) + ".");
    }

    private Employee requireAdmin(Authentication authentication) {
        Employee employee = getCurrentEmployee(authentication);
        if (!"ADMIN".equalsIgnoreCase(employee.getRole())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Administrator access is required.");
        }
        return employee;
    }

    private String normalizeDecision(String decision) {
        String normalized = decision == null ? "" : decision.trim().toUpperCase(Locale.ROOT);
        if (!Set.of("APPROVED", "REJECTED").contains(normalized)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Decision must be APPROVED or REJECTED.");
        }
        return normalized;
    }

    @Transactional(readOnly = true)
    public FileDownload getMyPhoto(Authentication authentication) throws IOException {
        return getPhoto(getCurrentEmployee(authentication));
    }

    @Transactional(readOnly = true)
    public FileDownload getEmployeePhoto(Long employeeId) throws IOException {
        return getPhoto(getEmployee(employeeId));
    }

    private FileDownload getPhoto(Employee employee) throws IOException {
        String storedName = employee.getProfilePhotoFileName();
        if (storedName == null || storedName.isBlank()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Profile photo not found.");
        }

        Path path = safePath(photoDirectory, storedName);
        if (!Files.isRegularFile(path)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Profile photo file not found.");
        }

        return new FileDownload(new UrlResource(path.toUri()), imageContentType(extension(storedName)),
                "profile-photo." + extension(storedName));
    }

    @Transactional(rollbackFor = Exception.class)
    public void deleteMyPhoto(Authentication authentication) throws IOException {
        deletePhoto(getCurrentEmployee(authentication));
    }

    @Transactional(rollbackFor = Exception.class)
    public void deleteEmployeePhoto(Long employeeId) throws IOException {
        deletePhoto(getEmployee(employeeId));
    }

    private void deletePhoto(Employee employee) throws IOException {
        String oldName = employee.getProfilePhotoFileName();
        employee.setProfilePhotoFileName(null);
        employeeRepository.saveAndFlush(employee);

        if (oldName != null && !oldName.isBlank()) {
            deleteAfterCommit(safePath(photoDirectory, oldName), "deleted profile photo");
        }
    }

    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> uploadMyDocument(Authentication authentication, MultipartFile file)
            throws IOException {
        throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                "Select a document category and request administrator permission before uploading.");
    }

    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> uploadMyDocument(
            Authentication authentication, String documentCategory, MultipartFile file) throws IOException {
        Employee employee = getCurrentEmployee(authentication);
        String category = documentCategory == null ? "" : documentCategory.trim().toUpperCase(Locale.ROOT);
        if (!DOCUMENT_CATEGORIES.containsKey(category)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose a valid document category.");
        }
        validateFile(file, DOCUMENT_LIMIT, DOCUMENT_TYPES,
                "Documents must be PDF, JPG, JPEG or PNG and 100 KB or smaller.");
        boolean adminUpload = "ADMIN".equalsIgnoreCase(employee.getRole());
        EmployeeFilePermissionRequest permission = null;

        if (adminUpload) {
            EmployeeDocumentRequirement requirement = documentRequirementRepository
                    .findByCategoryKey(category).orElseGet(() -> {
                        EmployeeDocumentRequirement created = new EmployeeDocumentRequirement();
                        created.setCategoryKey(category);
                        created.setLabel(DOCUMENT_CATEGORIES.get(category));
                        created.setRequired(Set.of("AADHAAR", "PAN", "BANK_DETAILS").contains(category));
                        created.setActive(true);
                        return documentRequirementRepository.save(created);
                    });
            if (!requirement.isActive()) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "This document category is not currently available.");
            }
        } else {
            permission = permissionRequestRepository
                    .findFirstByEmployee_IdAndFileTypeAndDocumentCategoryOrderByRequestedAtDesc(
                            employee.getId(), "DOCUMENT", category)
                    .filter(request -> "APPROVED".equals(request.getStatus()))
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN,
                            "Administrator permission is required for this document category before uploading."));
        }

        String extension = extension(file.getOriginalFilename());
        String storedName = UUID.randomUUID() + "." + extension;
        Path destination = safePath(documentDirectory, storedName);
        EmployeeDocument document = new EmployeeDocument();
        document.setEmployee(employee);
        document.setEmployeeIdSnapshot(employee.getEmployeeId());
        document.setEmployeeNameSnapshot(employee.getName());
        document.setOriginalFileName(cleanOriginalName(file.getOriginalFilename()));
        document.setStoredFileName(storedName);
        document.setContentType(contentType(extension));
        document.setFileSize(file.getSize());
        document.setUploadedAt(LocalDateTime.now());
        document.setDocumentCategory(category);
        document.setVerificationStatus(adminUpload ? "APPROVED" : "PENDING");

        try {
            Files.write(destination, file.getBytes(), StandardOpenOption.CREATE_NEW);
            deleteAfterRollback(destination, "new employee document after transaction rollback");
            EmployeeDocument saved = documentRepository.saveAndFlush(document);

            if (adminUpload) {
                return documentMetadata(saved);
            }

            permission.setStatus("CONSUMED");
            permissionRequestRepository.saveAndFlush(permission);
            notificationService.notifyFileWorkflowAdmins(employee, "DOCUMENT_SUBMISSION", saved.getId(),
                    "uploaded " + DOCUMENT_CATEGORIES.get(category) + " awaiting verification.");
            return documentMetadata(saved);
        } catch (Exception ex) {
            Files.deleteIfExists(destination);
            throw ex;
        }
    }

    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> uploadEmployeeDocument(Long employeeId, MultipartFile file)
            throws IOException {
        throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                "Administrators review employee documents; they do not upload documents on employees' behalf.");
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> getMyDocuments(Authentication authentication) {
        Employee employee = getCurrentEmployee(authentication);
        return documentRepository.findByEmployee_IdOrderByUploadedAtDesc(employee.getId())
                .stream().map(this::documentMetadata).toList();
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> getEmployeeDocuments(Long employeeId) {
        getEmployee(employeeId);
        return documentRepository.findByEmployee_IdOrderByUploadedAtDesc(employeeId)
                .stream().map(this::documentMetadata).toList();
    }

    @Transactional(readOnly = true)
    public FileDownload getMyDocument(Authentication authentication, Long documentId) throws IOException {
        Employee employee = getCurrentEmployee(authentication);
        EmployeeDocument document = documentRepository
                .findByIdAndEmployee_Id(documentId, employee.getId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "Employee document not found."));
        return documentDownload(document);
    }

    @Transactional(readOnly = true)
    public FileDownload getEmployeeDocument(Long employeeId, Long documentId) throws IOException {
        getEmployee(employeeId);
        EmployeeDocument document = documentRepository
                .findByIdAndEmployee_Id(documentId, employeeId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "Employee document not found."));
        return documentDownload(document);
    }

    private FileDownload documentDownload(EmployeeDocument document) throws IOException {
        Path path = safePath(documentDirectory, document.getStoredFileName());
        if (!Files.isRegularFile(path)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Employee document file not found.");
        }
        return new FileDownload(new UrlResource(path.toUri()), document.getContentType(),
                document.getOriginalFileName());
    }

    @Transactional(rollbackFor = Exception.class)
    public void deleteMyDocument(Authentication authentication, Long documentId) throws IOException {
        Employee employee = getCurrentEmployee(authentication);
        deleteDocument(documentRepository.findByIdAndEmployee_Id(documentId, employee.getId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "Employee document not found.")));
    }

    @Transactional(rollbackFor = Exception.class)
    public void deleteEmployeeDocument(Long employeeId, Long documentId) throws IOException {
        getEmployee(employeeId);
        deleteDocument(documentRepository.findByIdAndEmployee_Id(documentId, employeeId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "Employee document not found.")));
    }

    private void deleteDocument(EmployeeDocument document) throws IOException {
        documentRepository.delete(document);
        documentRepository.flush();
        deleteAfterCommit(safePath(documentDirectory, document.getStoredFileName()),
                "deleted employee document");
    }

    private void deleteAfterCommit(Path path, String description) {
        Runnable cleanup = () -> deleteFileQuietly(path, description);
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    cleanup.run();
                }
            });
        } else {
            cleanup.run();
        }
    }

    private void deleteAfterRollback(Path path, String description) {
        Runnable cleanup = () -> deleteFileQuietly(path, description);
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCompletion(int status) {
                    if (status == TransactionSynchronization.STATUS_ROLLED_BACK) {
                        cleanup.run();
                    }
                }
            });
        } else {
            cleanup.run();
        }
    }

    private void deleteFileQuietly(Path path, String description) {
        try {
            Files.deleteIfExists(path);
        } catch (IOException ex) {
            log.warn("Could not remove {}: {}", description, path.getFileName(), ex);
        }
    }

    private Employee getCurrentEmployee(Authentication authentication) {
        if (authentication == null || authentication.getName() == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Please sign in again.");
        }

        String loginId = authentication.getName();
        return employeeRepository.findByEmployeeIdOrUsername(loginId, loginId)
                .filter(Employee::isActive)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "Your employee account was not found or is inactive."));
    }

    private Employee getEmployee(Long employeeId) {
        return employeeRepository.findById(employeeId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "Employee account not found."));
    }

    private void validateFile(MultipartFile file, long maxSize, Set<String> allowedTypes, String message)
            throws IOException {
        if (file == null || file.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Please select a file.");
        }
        if (file.getSize() > maxSize) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
        }

        String extension = extension(file.getOriginalFilename());
        if (!allowedTypes.contains(extension)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
        }

        byte[] header;
        try (var input = file.getInputStream()) {
            header = input.readNBytes(8);
        }
        boolean valid = switch (extension) {
            case "pdf" -> header.length >= 5
                    && header[0] == '%' && header[1] == 'P'
                    && header[2] == 'D' && header[3] == 'F' && header[4] == '-';
            case "jpg", "jpeg" -> header.length >= 3
                    && (header[0] & 0xFF) == 0xFF
                    && (header[1] & 0xFF) == 0xD8
                    && (header[2] & 0xFF) == 0xFF;
            case "png" -> header.length >= 8
                    && (header[0] & 0xFF) == 0x89
                    && header[1] == 'P' && header[2] == 'N' && header[3] == 'G'
                    && (header[4] & 0xFF) == 0x0D && (header[5] & 0xFF) == 0x0A
                    && (header[6] & 0xFF) == 0x1A && (header[7] & 0xFF) == 0x0A;
            default -> false;
        };

        if (!valid) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "The uploaded file content does not match its extension.");
        }
    }

    private String extension(String filename) {
        if (filename == null || filename.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid filename.");
        }
        String normalized = filename.replace('\\', '/');
        int slash = normalized.lastIndexOf('/');
        String baseName = normalized.substring(slash + 1);
        int dot = baseName.lastIndexOf('.');
        if (dot <= 0 || dot == baseName.length() - 1) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid filename.");
        }
        return baseName.substring(dot + 1).toLowerCase(Locale.ROOT);
    }

    private String cleanOriginalName(String filename) {
        String normalized = filename == null ? "document" : filename.replace('\\', '/');
        String baseName = normalized.substring(normalized.lastIndexOf('/') + 1)
                .replaceAll("[\\r\\n\\t]", "_");
        if (baseName.isBlank()) {
            baseName = "document";
        }
        return baseName.length() > 255 ? baseName.substring(baseName.length() - 255) : baseName;
    }

    private Path safePath(Path directory, String storedName) {
        Path path = directory.resolve(storedName).normalize();
        if (!path.startsWith(directory) || path.equals(directory)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid file path.");
        }
        return path;
    }

    private String contentType(String extension) {
        return switch (extension) {
            case "pdf" -> "application/pdf";
            case "jpg", "jpeg" -> "image/jpeg";
            case "png" -> "image/png";
            default -> "application/octet-stream";
        };
    }

    private String imageContentType(String extension) {
        return contentType(extension);
    }

    private Map<String, Object> documentMetadata(EmployeeDocument document) {
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("id", document.getId());
        item.put("employeeId", document.getEmployeeIdSnapshot());
        item.put("employeeName", document.getEmployeeNameSnapshot());
        item.put("fileName", document.getOriginalFileName());
        item.put("contentType", document.getContentType());
        item.put("fileSize", document.getFileSize());
        item.put("uploadedAt", document.getUploadedAt());
        item.put("documentCategory", document.getDocumentCategory());
        String category = document.getDocumentCategory();
        item.put("documentCategoryLabel",
                category == null
                        ? "Uncategorized"
                        : DOCUMENT_CATEGORIES.getOrDefault(category, "Uncategorized"));
        item.put("verificationStatus", document.getEffectiveVerificationStatus());
        item.put("reviewRemarks", document.getReviewRemarks());
        item.put("reviewedBy", document.getReviewedByName());
        item.put("reviewedAt", document.getReviewedAt());
        return item;
    }

    public record FileDownload(Resource resource, String contentType, String originalFileName) {
    }
}
