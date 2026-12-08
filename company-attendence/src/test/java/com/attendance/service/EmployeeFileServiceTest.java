package com.attendance.service;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.env.Environment;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import com.attendance.entity.Employee;
import com.attendance.entity.EmployeeDocument;
import com.attendance.repository.EmployeeDocumentRepository;
import com.attendance.repository.EmployeeRepository;

@SpringBootTest
@ActiveProfiles("test")
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class EmployeeFileServiceTest {

    private static final Path TEST_STORAGE = Path.of(
            System.getProperty("java.io.tmpdir"),
            "attendance-employee-file-tests-" + UUID.randomUUID()
    );

    private static final byte[] PNG_HEADER = {
            (byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A
    };

    private static final byte[] PDF_HEADER = "%PDF-1.7".getBytes();

    @DynamicPropertySource
    static void employeeFileStorage(DynamicPropertyRegistry registry) {
        registry.add("app.employee.photo.dir",
                () -> TEST_STORAGE.resolve("photos").toString());
        registry.add("app.employee.documents.dir",
                () -> TEST_STORAGE.resolve("documents").toString());
    }

    @Autowired
    private EmployeeFileService employeeFileService;

    @Autowired
    private EmployeeRepository employeeRepository;

    @Autowired
    private EmployeeDocumentRepository documentRepository;

    @Autowired
    private PlatformTransactionManager transactionManager;

    private TransactionTemplate transactions;
    private Path photoDirectory;
    private Path documentDirectory;

    @BeforeEach
    void setUp() throws IOException {
        transactions = new TransactionTemplate(transactionManager);
        transactions.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRED);

        photoDirectory = TEST_STORAGE.resolve("photos");
        documentDirectory = TEST_STORAGE.resolve("documents");

        Files.createDirectories(photoDirectory);
        Files.createDirectories(documentDirectory);
    }

    private Employee createEmployee() {
        String suffix = UUID.randomUUID().toString().replace("-", "");

        Employee employee = new Employee();
        employee.setEmployeeId("FILE-" + suffix);
        employee.setUsername("file-" + suffix);
        employee.setPassword("test-password");
        employee.setName("Employee File Test");
        employee.setRole("EMPLOYEE");
        employee.setActive(true);

        return employeeRepository.saveAndFlush(employee);
    }

    @Test
    void administratorPhotoUploadIsForbidden() {
        Employee employee = createEmployee();

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> employeeFileService.uploadEmployeePhoto(
                        employee.getId(),
                        new MockMultipartFile("file", "photo.png", "image/png", PNG_HEADER)
                )
        );

        assertEquals(403, exception.getStatusCode().value());
        assertNull(employeeRepository.findById(employee.getId())
                .orElseThrow().getProfilePhotoFileName());
        try (var files = Files.list(photoDirectory)) {
            assertEquals(0, files.count(), "No photo should be created");
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    @Test
    void administratorDocumentUploadIsForbidden() {
        Employee employee = createEmployee();

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> employeeFileService.uploadEmployeeDocument(
                        employee.getId(),
                        new MockMultipartFile("file", "identity.pdf",
                                "application/pdf", PDF_HEADER)
                )
        );

        assertEquals(403, exception.getStatusCode().value());
        assertTrue(documentRepository
                .findByEmployee_IdOrderByUploadedAtDesc(employee.getId()).isEmpty());
        try (var files = Files.list(documentDirectory)) {
            assertEquals(0, files.count(), "No document should be created");
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    @Test
    void legacyDocumentWithoutCategoryIsReturnedAsUncategorized() {
        Employee employee = createEmployee();

        EmployeeDocument document = new EmployeeDocument();
        document.setEmployee(employee);
        document.setEmployeeIdSnapshot(employee.getEmployeeId());
        document.setEmployeeNameSnapshot(employee.getName());
        document.setOriginalFileName("legacy-identity.pdf");
        document.setStoredFileName(UUID.randomUUID() + ".pdf");
        document.setContentType("application/pdf");
        document.setFileSize(PDF_HEADER.length);
        document.setUploadedAt(LocalDateTime.now());
        document.setDocumentCategory(null);

        documentRepository.saveAndFlush(document);

        // Simulate a legacy database row created before verification_status existed.
        document.setVerificationStatus(null);
        documentRepository.saveAndFlush(document);

        var documents = employeeFileService.getEmployeeDocuments(employee.getId());

        assertEquals(1, documents.size());
        assertNull(documents.get(0).get("documentCategory"));
        assertEquals("Uncategorized", documents.get(0).get("documentCategoryLabel"));
        assertEquals("APPROVED", documents.get(0).get("verificationStatus"));
    }

    @Test
    void photoDeletionWaitsUntilTransactionCommits() throws IOException {
        Employee employee = createEmployee();
        String storedName = UUID.randomUUID() + ".png";
        Path storedFile = photoDirectory.resolve(storedName);

        Files.write(storedFile, PNG_HEADER);
        employee.setProfilePhotoFileName(storedName);
        employeeRepository.saveAndFlush(employee);

        transactions.executeWithoutResult(status -> {
            try {
                employeeFileService.deleteEmployeePhoto(employee.getId());
            } catch (IOException e) {
                throw new RuntimeException(e);
            }

            assertTrue(Files.exists(storedFile),
                    "Photo must remain available until the transaction commits");
        });

        assertFalse(Files.exists(storedFile));
        assertNull(employeeRepository.findById(employee.getId())
                .orElseThrow().getProfilePhotoFileName());
    }

    @Test
    void documentDeletionWaitsUntilTransactionCommits() throws IOException {
        Employee employee = createEmployee();
        String storedName = UUID.randomUUID() + ".pdf";
        Path storedFile = documentDirectory.resolve(storedName);

        Files.write(storedFile, PDF_HEADER);

        EmployeeDocument document = new EmployeeDocument();
        document.setEmployee(employee);
        document.setEmployeeIdSnapshot(employee.getEmployeeId());
        document.setEmployeeNameSnapshot(employee.getName());
        document.setOriginalFileName("identity.pdf");
        document.setStoredFileName(storedName);
        document.setContentType("application/pdf");
        document.setFileSize(PDF_HEADER.length);
        document.setUploadedAt(LocalDateTime.now());

        document = documentRepository.saveAndFlush(document);
        Long documentId = document.getId();
        Long employeeId = employee.getId();

        transactions.executeWithoutResult(status -> {
            try {
                employeeFileService.deleteEmployeeDocument(employeeId, documentId);
            } catch (IOException e) {
                throw new RuntimeException(e);
            }

            assertTrue(Files.exists(storedFile),
                    "Document must remain available until the transaction commits");
        });

        assertFalse(Files.exists(storedFile));
        assertTrue(documentRepository.findById(documentId).isEmpty());
    }
}
