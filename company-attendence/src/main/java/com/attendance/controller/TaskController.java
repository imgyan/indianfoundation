package com.attendance.controller;

import com.attendance.service.TaskService;

import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/tasks")
public class TaskController {

    private final TaskService taskService;

    public TaskController(TaskService taskService) {
        this.taskService = taskService;
    }

    private void requireAdmin(Authentication authentication) {
        boolean admin = authentication != null
                && authentication.getAuthorities().stream()
                .anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()));

        if (!admin) {
            throw new AccessDeniedException("Admin access required.");
        }
    }

    @PostMapping("/admin")
    public ResponseEntity<?> createTask(
            Authentication authentication,
            @RequestBody Map<String, Object> body) {

        requireAdmin(authentication);

        try {
            String title = body.get("title") == null
                    ? "" : String.valueOf(body.get("title"));

            String description = body.get("description") == null
                    ? null : String.valueOf(body.get("description"));

            LocalDate deadline = LocalDate.parse(
                    String.valueOf(body.get("deadline")));

            String priority = body.get("priority") == null
                    ? "MEDIUM" : String.valueOf(body.get("priority"));

            Object rawIds = body.get("employeeIds");
            if (!(rawIds instanceof List<?> values)) {
                throw new RuntimeException("Please select at least one employee.");
            }

            List<Long> employeeIds = new ArrayList<>();
            for (Object value : values) {
                employeeIds.add(Long.valueOf(String.valueOf(value)));
            }

            return ResponseEntity.ok(taskService.createTask(
                    authentication, title, description, deadline, priority, employeeIds));

        } catch (RuntimeException ex) {
            return ResponseEntity.badRequest().body(Map.of(
                    "message", ex.getMessage() == null
                            ? "Unable to create task." : ex.getMessage()));
        }
    }

    @GetMapping("/admin/all")
    public List<Map<String, Object>> getAllTasks(Authentication authentication) {
        requireAdmin(authentication);
        return taskService.getAllTasks();
    }

    @GetMapping("/my")
    public List<Map<String, Object>> getMyTasks(Authentication authentication) {
        return taskService.getMyTasks(authentication);
    }

    @PutMapping("/my/{assignmentId}/status")
    public ResponseEntity<?> updateMyTaskStatus(
            Authentication authentication,
            @PathVariable Long assignmentId,
            @RequestBody Map<String, String> body) {

        try {
            return ResponseEntity.ok(taskService.updateMyTaskStatus(
                    authentication, assignmentId, body.get("status")));

        } catch (RuntimeException ex) {
            return ResponseEntity.badRequest().body(Map.of(
                    "message", ex.getMessage() == null
                            ? "Unable to update task." : ex.getMessage()));
        }
    }

    @DeleteMapping("/admin/{id}")
    public ResponseEntity<?> cancelTask(
            Authentication authentication,
            @PathVariable Long id) {

        requireAdmin(authentication);

        try {
            return ResponseEntity.ok(taskService.cancelTask(authentication, id));
        } catch (RuntimeException ex) {
            return ResponseEntity.badRequest().body(Map.of(
                    "message", ex.getMessage() == null
                            ? "Unable to cancel task." : ex.getMessage()));
        }
    }
}
