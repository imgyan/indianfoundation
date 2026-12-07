package com.attendance.service;

import com.attendance.entity.Employee;
import com.attendance.entity.EmployeeDocument;
import com.attendance.repository.EmployeeDocumentRepository;
import com.attendance.repository.EmployeeRepository;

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
import java.util.List;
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
    private static final long DOCUMENT_LIMIT = 500L * 1024L;

    private static final Set<String> IMAGE_TYPES = Set.of("jpg", "jpeg", "png");
    private static final Set<String> DOCUMENT_TYPES = Set.of("pdf", "jpg", "jpeg", "png");

    private final EmployeeRepository employeeRepository;
    private final EmployeeDocumentRepository documentRepository;
    private final Path photoDirectory;
    private final Path documentDirectory;

    public EmployeeFileService(
            EmployeeRepository employeeRepository,
            EmployeeDocumentRepository documentRepository,
            @Value("${app.employee.photo.dir:/app/uploads/employee-photos}") String photoDirectory,
            @Value("${app.employee.documents.dir:/app/uploads/employee-documents}") String documentDirectory) {

        this.employeeRepository = employeeRepository;
        this.documentRepository = documentRepository;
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

    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> uploadMyPhoto(Authentication authentication, MultipartFile file)
            throws IOException {
        return uploadPhoto(getCurrentEmployee(authentication), file);
    }

    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> uploadEmployeePhoto(Long employeeId, MultipartFile file)
            throws IOException {
        return uploadPhoto(getEmployee(employeeId), file);
    }

    private Map<String, Object> uploadPhoto(Employee employee, MultipartFile file) throws IOException {
        validateFile(file, PHOTO_LIMIT, IMAGE_TYPES, "Profile photos must be JPG, JPEG or PNG and 1 MB or smaller.");

        String extension = extension(file.getOriginalFilename());
        String newName = UUID.randomUUID() + "." + extension;
        Path destination = safePath(photoDirectory, newName);
        String oldName = employee.getProfilePhotoFileName();

        try {
            Files.write(destination, file.getBytes(), StandardOpenOption.CREATE_NEW);
            deleteAfterRollback(destination, "new profile photo after transaction rollback");
            employee.setProfilePhotoFileName(newName);
            employeeRepository.saveAndFlush(employee);

            if (oldName != null && !oldName.isBlank() && !oldName.equals(newName)) {
                deleteAfterCommit(safePath(photoDirectory, oldName), "replaced profile photo");
            }

            return Map.of("message", "Profile photo uploaded successfully.");
        } catch (Exception ex) {
            Files.deleteIfExists(destination);
            throw ex;
        }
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
        return uploadDocument(getCurrentEmployee(authentication), file);
    }

    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> uploadEmployeeDocument(Long employeeId, MultipartFile file)
            throws IOException {
        return uploadDocument(getEmployee(employeeId), file);
    }

    private Map<String, Object> uploadDocument(Employee employee, MultipartFile file) throws IOException {
        validateFile(file, DOCUMENT_LIMIT, DOCUMENT_TYPES,
                "Documents must be PDF, JPG, JPEG or PNG and 500 KB or smaller.");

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

        try {
            Files.write(destination, file.getBytes(), StandardOpenOption.CREATE_NEW);
            deleteAfterRollback(destination, "new employee document after transaction rollback");
            EmployeeDocument saved = documentRepository.saveAndFlush(document);
            return documentMetadata(saved);
        } catch (Exception ex) {
            Files.deleteIfExists(destination);
            throw ex;
        }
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
        return Map.of(
                "id", document.getId(),
                "employeeId", document.getEmployeeIdSnapshot(),
                "employeeName", document.getEmployeeNameSnapshot(),
                "fileName", document.getOriginalFileName(),
                "contentType", document.getContentType(),
                "fileSize", document.getFileSize(),
                "uploadedAt", document.getUploadedAt()
        );
    }

    public record FileDownload(Resource resource, String contentType, String originalFileName) {
    }
}
