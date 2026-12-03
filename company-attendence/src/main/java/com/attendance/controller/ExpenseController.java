
package com.attendance.controller;

import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import org.springframework.core.io.Resource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.attendance.entity.Expense;
import com.attendance.service.ExpenseService;

@RestController
@RequestMapping("/api/expenses")
public class ExpenseController {

    private final ExpenseService expenseService;

    public ExpenseController(ExpenseService expenseService) {
        this.expenseService = expenseService;
    }

    private boolean isAdmin(Authentication authentication) {
        return authentication.getAuthorities().stream()
            .anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()));
    }

    // Employee: submit a new expense claim
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<?> submitExpense(
            Authentication authentication,
            @RequestParam(name = "title") String title,
            @RequestParam(name = "category") String category,
            @RequestParam(name = "amount") BigDecimal amount,
            @RequestParam(name = "expenseDate") LocalDate expenseDate,
            @RequestParam(name = "description", required = false) String description,
            @RequestParam(name = "file") MultipartFile file) {

        try {
            return ResponseEntity.ok(
                expenseService.submitExpense(
                    authentication, title, category,
                    amount, expenseDate, description, file
                )
            );
        } catch (RuntimeException | IOException ex) {
            return ResponseEntity.badRequest()
                .body(Map.of("message",
                    ex.getMessage() == null
                        ? "Unable to submit expense."
                        : ex.getMessage()));
        }
    }

    // Employee: edit their own pending expense
    @PostMapping(
        value = "/{id}/edit",
        consumes = MediaType.MULTIPART_FORM_DATA_VALUE
    )
    public ResponseEntity<?> updateExpense(
            Authentication authentication,
            @PathVariable("id") Long id,
            @RequestParam(name = "title") String title,
            @RequestParam(name = "category") String category,
            @RequestParam(name = "amount") BigDecimal amount,
            @RequestParam(name = "expenseDate") LocalDate expenseDate,
            @RequestParam(name = "description", required = false) String description,
            @RequestParam(name = "file", required = false) MultipartFile file) {

        try {
            return ResponseEntity.ok(
                expenseService.updateExpense(
                    id,
                    authentication,
                    title,
                    category,
                    amount,
                    expenseDate,
                    description,
                    file
                )
            );
        } catch (RuntimeException | IOException ex) {
            return ResponseEntity.badRequest()
                .body(Map.of("message",
                    ex.getMessage() == null
                        ? "Unable to update expense."
                        : ex.getMessage()));
        }
    }

    // Employee: delete their own pending expense
    @DeleteMapping("/{id}")
    public ResponseEntity<?> deleteExpense(
            Authentication authentication,
            @PathVariable("id") Long id) {

        try {
            expenseService.deleteExpense(id, authentication);

            return ResponseEntity.ok(
                Map.of("message", "Expense claim deleted successfully.")
            );

        } catch (RuntimeException | IOException ex) {
            return ResponseEntity.badRequest()
                .body(Map.of("message",
                    ex.getMessage() == null
                        ? "Unable to delete expense."
                        : ex.getMessage()));
        }
    }

    // Employee: view their own claims
    @GetMapping("/my")
    public List<Map<String, Object>> getMyExpenses(
            Authentication authentication) {

        return expenseService.getMyExpenses(authentication);
    }

    // Admin: view all employee claims
    @GetMapping("/admin/all")
    public List<Map<String, Object>> getAllExpenses(
            Authentication authentication) {

        if (!isAdmin(authentication)) {
            throw new AccessDeniedException("Admin access required.");
        }

        return expenseService.getAllExpenses();
    }

    // Admin: approve or reject an expense
    @PutMapping("/admin/{id}/review")
    public ResponseEntity<?> reviewExpense(
            Authentication authentication,
            @PathVariable("id") Long id,
            @RequestBody Map<String, String> body) {

        if (!isAdmin(authentication)) {
            throw new AccessDeniedException("Admin access required.");
        }

        try {
            return ResponseEntity.ok(
                expenseService.reviewExpense(
                    id, body.get("decision"), body.get("remarks")
                )
            );

        } catch (RuntimeException ex) {
            return ResponseEntity.badRequest()
                .body(Map.of("message",
                    ex.getMessage() == null
                        ? "Unable to review expense."
                        : ex.getMessage()));
        }
    }

    // Employee can access their own attachment;
    // Admin can access all attachments
    @GetMapping("/{id}/attachment")
    public ResponseEntity<Resource> downloadAttachment(
            Authentication authentication,
            @PathVariable("id") Long id) throws IOException {

        boolean admin = isAdmin(authentication);

        Resource resource = expenseService.getExpenseFile(
            id, authentication, admin
        );

        Expense expense = expenseService.getExpense(id);

        String contentType = expense.getContentType();

        MediaType mediaType = MediaType.APPLICATION_OCTET_STREAM;

        if (contentType != null) {
            try {
                mediaType = MediaType.parseMediaType(contentType);
            } catch (Exception ignored) {
                // Keep safe default content type.
            }
        }

        return ResponseEntity.ok()
            .contentType(mediaType)
            .header(
                HttpHeaders.CONTENT_DISPOSITION,
                ContentDisposition.attachment()
                    .filename(expense.getOriginalFileName())
                    .build().toString()
            )
            .body(resource);
    }
}
