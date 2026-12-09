package com.attendance.controller;

import com.attendance.dto.SalaryStructureRequest;
import com.attendance.dto.SalaryStructureResponse;
import com.attendance.service.SalaryStructureService;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/admin/salaries")
public class SalaryAdminController {

    private final SalaryStructureService salaryService;

    public SalaryAdminController(SalaryStructureService salaryService) {
        this.salaryService = salaryService;
    }

    @GetMapping
    public List<SalaryStructureResponse> getAllSalaryStructures() {
        return salaryService.getAllSalaryStructureResponses();
    }

    @GetMapping("/{id}")
    public ResponseEntity<?> getSalaryStructure(@PathVariable Long id) {
        SalaryStructureResponse response =
                salaryService.getSalaryStructureResponse(id);

        if (response == null) {
            return ResponseEntity.notFound().build();
        }

        return ResponseEntity.ok(response);
    }

    @PostMapping
    public ResponseEntity<?> createSalaryStructure(
            @Valid @RequestBody SalaryStructureRequest request) {
        try {
            SalaryStructureResponse response =
                    salaryService.createStructureResponse(request);

            return ResponseEntity.status(HttpStatus.CREATED).body(response);

        } catch (IllegalArgumentException ex) {
            return ResponseEntity.badRequest()
                    .body(Map.of("message", safeMessage(ex)));
        }
    }

    @PostMapping("/{id}/revisions")
    public ResponseEntity<?> addSalaryRevision(
            @PathVariable Long id,
            @Valid @RequestBody SalaryStructureRequest request) {
        try {
            SalaryStructureResponse response =
                    salaryService.addRevisionResponse(id, request);

            return ResponseEntity.ok(response);

        } catch (IllegalArgumentException ex) {
            return ResponseEntity.badRequest()
                    .body(Map.of("message", safeMessage(ex)));
        }
    }

    private String safeMessage(Exception ex) {
        return ex.getMessage() == null
                ? "Unable to process the salary request."
                : ex.getMessage();
    }
}
