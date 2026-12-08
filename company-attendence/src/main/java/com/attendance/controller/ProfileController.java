package com.attendance.controller;


import java.util.Map;
import java.io.IOException;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ContentDisposition;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;
import com.attendance.service.EmployeeFileService;
import com.attendance.service.EmployeeFileService.FileDownload;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.attendance.dto.PasswordChangeRequest;
import com.attendance.dto.ProfileUpdateRequest;
import com.attendance.service.ProfileService;

@RestController
@RequestMapping("/api/profile")
public class ProfileController {

    private final ProfileService profileService;
    private final EmployeeFileService employeeFileService;

    public ProfileController(ProfileService profileService, EmployeeFileService employeeFileService) {
        this.profileService = profileService;
        this.employeeFileService = employeeFileService;
    }


    @PostMapping("/me/file-permission-requests")
    public ResponseEntity<?> requestFilePermission(
            Authentication authentication,
            @RequestBody Map<String, String> request) {
        return ResponseEntity.ok(employeeFileService.requestUploadPermission(
                authentication, request.get("fileType"), request.get("documentCategory")));
    }

    @GetMapping("/me/file-permission-requests")
    public ResponseEntity<?> getMyFilePermissionRequests(Authentication authentication) {
        return ResponseEntity.ok(employeeFileService.getMyPermissionRequests(authentication));
    }

    @GetMapping("/me/document-requirements")
    public ResponseEntity<?> getDocumentRequirements(Authentication authentication) {
        return ResponseEntity.ok(employeeFileService.getDocumentRequirements(authentication));
    }

    @GetMapping("/me/document-checklist")
    public ResponseEntity<?> getMyDocumentChecklist(Authentication authentication) {
        return ResponseEntity.ok(employeeFileService.getMyDocumentChecklist(authentication));
    }

    // Employee and Admin: manage their own profile photo.
    @PostMapping(value = "/me/photo", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<?> uploadMyPhoto(
            Authentication authentication,
            @RequestParam("file") MultipartFile file) throws IOException {
        return ResponseEntity.ok(employeeFileService.uploadMyPhoto(authentication, file));
    }

    @GetMapping("/me/photo")
    public ResponseEntity<Resource> getMyPhoto(Authentication authentication) throws IOException {
        return fileResponse(employeeFileService.getMyPhoto(authentication), true);
    }

    @GetMapping("/me/photo-submissions")
    public ResponseEntity<?> getMyPhotoSubmissions(Authentication authentication) {
        return ResponseEntity.ok(employeeFileService.getMyPhotoSubmissions(authentication));
    }

    @DeleteMapping("/me/photo")
    public ResponseEntity<?> deleteMyPhoto(Authentication authentication) throws IOException {
        employeeFileService.deleteMyPhoto(authentication);
        return ResponseEntity.ok(Map.of("message", "Profile photo deleted."));
    }

    // Employee and Admin: manage their own documents.
    @PostMapping(value = "/me/documents", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<?> uploadMyDocument(
            Authentication authentication,
            @RequestParam("category") String category,
            @RequestParam("file") MultipartFile file) throws IOException {
        return ResponseEntity.ok(
                employeeFileService.uploadMyDocument(authentication, category, file));
    }

    @GetMapping("/me/documents")
    public ResponseEntity<?> getMyDocuments(Authentication authentication) {
        return ResponseEntity.ok(employeeFileService.getMyDocuments(authentication));
    }

    @GetMapping("/me/documents/{documentId}")
    public ResponseEntity<Resource> getMyDocument(
            Authentication authentication,
            @PathVariable("documentId") Long documentId) throws IOException {
        return fileResponse(employeeFileService.getMyDocument(authentication, documentId), false);
    }

    @DeleteMapping("/me/documents/{documentId}")
    public ResponseEntity<?> deleteMyDocument(
            Authentication authentication,
            @PathVariable("documentId") Long documentId) throws IOException {
        employeeFileService.deleteMyDocument(authentication, documentId);
        return ResponseEntity.ok(Map.of("message", "Document deleted."));
    }

    private ResponseEntity<Resource> fileResponse(FileDownload file, boolean inline) {
        MediaType mediaType = MediaType.parseMediaType(file.contentType());
        ContentDisposition disposition = inline
                ? ContentDisposition.inline().filename(file.originalFileName()).build()
                : ContentDisposition.attachment().filename(file.originalFileName()).build();

        return ResponseEntity.ok()
                .contentType(mediaType)
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .header(HttpHeaders.CACHE_CONTROL, "private, no-store")
                .header("X-Content-Type-Options", "nosniff")
                .body(file.resource());
    }

    // Employee and Admin: view own profile
    @GetMapping("/me")
    public ResponseEntity<?> getMyProfile(Authentication authentication) {
        try {
            return ResponseEntity.ok(
                profileService.getMyProfile(authentication)
            );
        } catch (RuntimeException ex) {
            return ResponseEntity.badRequest()
                .body(Map.of("message", ex.getMessage()));
        }
    }

    // Employee and Admin: update own profile
    @PutMapping("/me")
    public ResponseEntity<?> updateMyProfile(
            Authentication authentication,
            @RequestBody ProfileUpdateRequest request) {
        try {
            return ResponseEntity.ok(
                profileService.updateMyProfile(authentication, request)
            );
        } catch (RuntimeException ex) {
            return ResponseEntity.badRequest()
                .body(Map.of("message", ex.getMessage()));
        }
    }

    // Employee and Admin: change own password
    @PutMapping("/change-password")
    public ResponseEntity<?> changeMyPassword(
            Authentication authentication,
            @RequestBody PasswordChangeRequest request) {
        try {
            profileService.changeMyPassword(authentication, request);

            return ResponseEntity.ok(
                Map.of("message", "Password changed successfully. Please log in again.")
            );
        } catch (RuntimeException ex) {
            return ResponseEntity.badRequest()
                .body(Map.of("message", ex.getMessage()));
        }
    }
}
