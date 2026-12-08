package com.attendance.controller;

import com.attendance.service.EmployeeFileService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/admin/file-workflow")
public class EmployeeFileWorkflowAdminController {

    private final EmployeeFileService employeeFileService;

    public EmployeeFileWorkflowAdminController(EmployeeFileService employeeFileService) {
        this.employeeFileService = employeeFileService;
    }

    @GetMapping("/permission-requests")
    public List<Map<String, Object>> getPendingPermissionRequests(Authentication authentication) {
        return employeeFileService.getPendingPermissionRequests(authentication);
    }

    @PutMapping("/permission-requests/{id}/review")
    public ResponseEntity<?> reviewPermissionRequest(
            Authentication authentication,
            @PathVariable Long id,
            @RequestBody ReviewRequest request) {
        return ResponseEntity.ok(employeeFileService.reviewPermissionRequest(
                authentication, id, request.decision(), request.remarks()));
    }

    @GetMapping("/document-requirements")
    public List<Map<String, Object>> getDocumentRequirements(Authentication authentication) {
        return employeeFileService.getAllDocumentRequirements(authentication);
    }

    @PutMapping("/document-requirements/{category}")
    public ResponseEntity<?> updateDocumentRequirement(
            Authentication authentication,
            @PathVariable String category,
            @RequestBody RequirementUpdateRequest request) {
        return ResponseEntity.ok(employeeFileService.updateDocumentRequirement(
                authentication, category, request.required(), request.active()));
    }

    @GetMapping("/photo-submissions")
    public List<Map<String, Object>> getPendingPhotoSubmissions(Authentication authentication) {
        return employeeFileService.getPendingPhotoSubmissions(authentication);
    }

    @GetMapping("/photo-submissions/{id}/file")
    public ResponseEntity<org.springframework.core.io.Resource> getPhotoSubmissionFile(
            Authentication authentication, @PathVariable Long id) throws java.io.IOException {
        EmployeeFileService.FileDownload file =
                employeeFileService.getPhotoSubmissionForAdmin(authentication, id);
        return ResponseEntity.ok()
                .contentType(org.springframework.http.MediaType.parseMediaType(file.contentType()))
                .header(org.springframework.http.HttpHeaders.CONTENT_DISPOSITION,
                        org.springframework.http.ContentDisposition.inline()
                                .filename(file.originalFileName()).build().toString())
                .header(org.springframework.http.HttpHeaders.CACHE_CONTROL, "private, no-store")
                .header("X-Content-Type-Options", "nosniff")
                .body(file.resource());
    }

    @PutMapping("/photo-submissions/{id}/review")
    public ResponseEntity<?> reviewPhotoSubmission(
            Authentication authentication,
            @PathVariable Long id,
            @RequestBody ReviewRequest request) {
        return ResponseEntity.ok(employeeFileService.reviewPhotoSubmission(
                authentication, id, request.decision(), request.remarks()));
    }

    @GetMapping("/documents")
    public List<Map<String, Object>> getPendingDocumentReviews(Authentication authentication) {
        return employeeFileService.getPendingDocumentReviews(authentication);
    }

    @GetMapping("/documents/{id}/file")
    public ResponseEntity<org.springframework.core.io.Resource> getPendingDocumentFile(
            Authentication authentication, @PathVariable Long id) throws java.io.IOException {
        EmployeeFileService.FileDownload file =
                employeeFileService.getPendingDocumentForAdmin(authentication, id);
        return ResponseEntity.ok()
                .contentType(org.springframework.http.MediaType.parseMediaType(file.contentType()))
                .header(org.springframework.http.HttpHeaders.CONTENT_DISPOSITION,
                        org.springframework.http.ContentDisposition.attachment()
                                .filename(file.originalFileName()).build().toString())
                .header(org.springframework.http.HttpHeaders.CACHE_CONTROL, "private, no-store")
                .header("X-Content-Type-Options", "nosniff")
                .body(file.resource());
    }

    @PutMapping("/documents/{id}/review")
    public ResponseEntity<?> reviewDocument(
            Authentication authentication,
            @PathVariable Long id,
            @RequestBody ReviewRequest request) {
        return ResponseEntity.ok(employeeFileService.reviewDocument(
                authentication, id, request.decision(), request.remarks()));
    }

    public record ReviewRequest(String decision, String remarks) {
    }

    public record RequirementUpdateRequest(Boolean required, Boolean active) {
    }
}
