package com.attendance.controller;

import com.attendance.dto.SalaryStructureResponse;
import com.attendance.service.SalaryStructureService;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/employee/salaries")
public class SalaryEmployeeController {

    private final SalaryStructureService salaryService;

    public SalaryEmployeeController(SalaryStructureService salaryService) {
        this.salaryService = salaryService;
    }

    @GetMapping("/me")
    public ResponseEntity<?> getMySalary(Authentication authentication) {
        SalaryStructureResponse response =
                salaryService.getMySalaryStructureResponse(authentication);

        if (response == null) {
            return ResponseEntity.notFound().build();
        }

        return ResponseEntity.ok(response);
    }
}
