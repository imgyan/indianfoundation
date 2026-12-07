package com.attendance.service;

import com.attendance.entity.Employee;
import com.attendance.entity.TaskAssignment;
import com.attendance.entity.WorkTask;
import com.attendance.repository.EmployeeRepository;
import com.attendance.repository.TaskAssignmentRepository;
import com.attendance.repository.WorkTaskRepository;

import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
public class TaskService {

    private static final ZoneId INDIA = ZoneId.of("Asia/Kolkata");

    private final WorkTaskRepository taskRepository;
    private final TaskAssignmentRepository assignmentRepository;
    private final EmployeeRepository employeeRepository;
    private final NotificationService notificationService;

    public TaskService(
            WorkTaskRepository taskRepository,
            TaskAssignmentRepository assignmentRepository,
            EmployeeRepository employeeRepository,
            NotificationService notificationService) {
        this.taskRepository = taskRepository;
        this.assignmentRepository = assignmentRepository;
        this.employeeRepository = employeeRepository;
        this.notificationService = notificationService;
    }

    private Employee getLoggedInEmployee(Authentication authentication) {
        if (authentication == null || authentication.getName() == null) {
            throw new RuntimeException("Please sign in again.");
        }

        String loginId = authentication.getName();

        return employeeRepository.findByEmployeeIdOrUsername(loginId, loginId)
                .filter(Employee::isActive)
                .orElseThrow(() -> new RuntimeException("Employee account not found or inactive."));
    }

    private String normalizePriority(String priority) {
        String value = priority == null ? "MEDIUM" : priority.trim().toUpperCase();
        if (!List.of("LOW", "MEDIUM", "HIGH", "CRITICAL").contains(value)) {
            throw new RuntimeException("Priority must be Low, Medium, High or Critical.");
        }
        return value;
    }

    private List<Employee> validateAssignees(List<Long> employeeIds) {
        if (employeeIds == null || employeeIds.isEmpty()) {
            throw new RuntimeException("Please assign the task to at least one employee.");
        }

        Set<Long> uniqueIds = new LinkedHashSet<>(employeeIds);
        if (uniqueIds.contains(null)) {
            throw new RuntimeException("Invalid employee selection.");
        }

        List<Employee> employees = employeeRepository.findAllById(uniqueIds);

        if (employees.size() != uniqueIds.size()) {
            throw new RuntimeException("One or more selected employees do not exist.");
        }

        for (Employee employee : employees) {
            if (!employee.isActive() || !"EMPLOYEE".equalsIgnoreCase(employee.getRole())) {
                throw new RuntimeException("Tasks can only be assigned to active employee accounts.");
            }
        }

        return employees;
    }

    @Transactional
    public Map<String, Object> createTask(
            Authentication authentication,
            String title,
            String description,
            LocalDate deadline,
            String priority,
            List<Long> employeeIds) {

        Employee creator = getLoggedInEmployee(authentication);

        if (!"ADMIN".equalsIgnoreCase(creator.getRole())) {
            throw new org.springframework.security.access.AccessDeniedException("Admin access required.");
        }

        if (title == null || title.isBlank() || title.trim().length() > 180) {
            throw new RuntimeException("Task title is required and must not exceed 180 characters.");
        }

        if (description != null && description.length() > 3000) {
            throw new RuntimeException("Task description cannot exceed 3000 characters.");
        }

        if (deadline == null) {
            throw new RuntimeException("Please select a task deadline.");
        }

        List<Employee> assignees = validateAssignees(employeeIds);

        WorkTask task = new WorkTask();
        task.setTitle(title.trim());
        task.setDescription(description == null || description.isBlank() ? null : description.trim());
        task.setDeadline(deadline);
        task.setPriority(normalizePriority(priority));
        task.setStatus("ACTIVE");
        task.setCreatedByEmployeeId(creator.getEmployeeId());
        task.setCreatedByName(creator.getName());

        task = taskRepository.saveAndFlush(task);

        for (Employee employee : assignees) {
            TaskAssignment assignment = new TaskAssignment();
            assignment.setTask(task);
            assignment.setEmployee(employee);
            assignment.setEmployeeIdSnapshot(employee.getEmployeeId());
            assignment.setEmployeeNameSnapshot(employee.getName());
            assignment.setEmployeeDepartmentSnapshot(employee.getDepartment());
            assignment.setStatus("PENDING");

            assignment = assignmentRepository.save(assignment);
            notificationService.notifyTaskAssigned(employee, task.getId(), task.getTitle());
        }

        return toResponse(task);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> getAllTasks() {
        return taskRepository.findAllByOrderByCreatedAtDesc()
                .stream().map(this::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> getMyTasks(Authentication authentication) {
        Employee employee = getLoggedInEmployee(authentication);

        return assignmentRepository.findByEmployee_IdOrderByAssignedAtDesc(employee.getId())
                .stream()
                .map(this::toAssignmentResponse)
                .toList();
    }

    @Transactional
    public Map<String, Object> updateMyTaskStatus(
            Authentication authentication,
            Long assignmentId,
            String requestedStatus) {

        Employee employee = getLoggedInEmployee(authentication);

        TaskAssignment assignment = assignmentRepository
                .findByIdAndEmployee_Id(assignmentId, employee.getId())
                .orElseThrow(() -> new RuntimeException("Task assignment not found."));

        if (!"ACTIVE".equals(assignment.getTask().getStatus())) {
            throw new RuntimeException("This task is no longer active.");
        }

        String status = requestedStatus == null ? "" : requestedStatus.trim().toUpperCase();
        if (!List.of("PENDING", "IN_PROGRESS", "COMPLETED").contains(status)) {
            throw new RuntimeException("Status must be Pending, In Progress or Completed.");
        }

        assignment.setStatus(status);
        assignment.setCompletedAt(
                "COMPLETED".equals(status) ? LocalDateTime.now(INDIA) : null);

        assignmentRepository.save(assignment);
        return toAssignmentResponse(assignment);
    }

    @Transactional
    public Map<String, Object> cancelTask(Authentication authentication, Long taskId) {
        Employee requester = getLoggedInEmployee(authentication);

        if (!"ADMIN".equalsIgnoreCase(requester.getRole())) {
            throw new org.springframework.security.access.AccessDeniedException("Admin access required.");
        }

        WorkTask task = taskRepository.findById(taskId)
                .orElseThrow(() -> new RuntimeException("Task not found."));

        if ("CANCELLED".equals(task.getStatus())) {
            throw new RuntimeException("This task is already cancelled.");
        }

        task.setStatus("CANCELLED");
        taskRepository.save(task);
        return toResponse(task);
    }

    /**
     * Detach employee assignments before permanent account deletion.
     * Assignment snapshots preserve the employee's task history.
     */
    @Transactional
    public int detachEmployeeAssignments(Long employeeId) {
        List<TaskAssignment> assignments = assignmentRepository.findByEmployee_Id(employeeId);

        for (TaskAssignment assignment : assignments) {
            assignment.setEmployee(null);
        }

        assignmentRepository.saveAll(assignments);
        assignmentRepository.flush();
        return assignments.size();
    }

    private Map<String, Object> toResponse(WorkTask task) {
        List<TaskAssignment> assignments =
                assignmentRepository.findByTask_IdOrderByAssignedAtAsc(task.getId());

        long pending = assignments.stream().filter(a -> "PENDING".equals(a.getStatus())).count();
        long inProgress = assignments.stream().filter(a -> "IN_PROGRESS".equals(a.getStatus())).count();
        long completed = assignments.stream().filter(a -> "COMPLETED".equals(a.getStatus())).count();
        boolean overdue = isOverdue(task, assignments);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("id", task.getId());
        result.put("title", task.getTitle());
        result.put("description", task.getDescription());
        result.put("deadline", task.getDeadline());
        result.put("priority", task.getPriority());
        result.put("status", task.getStatus());
        result.put("overdue", overdue);
        result.put("createdByEmployeeId", task.getCreatedByEmployeeId());
        result.put("createdByName", task.getCreatedByName());
        result.put("createdAt", task.getCreatedAt());
        result.put("updatedAt", task.getUpdatedAt());
        result.put("totalAssignees", assignments.size());
        result.put("pendingCount", pending);
        result.put("inProgressCount", inProgress);
        result.put("completedCount", completed);
        result.put("assignments", assignments.stream().map(this::toAssignmentResponse).toList());
        return result;
    }

    private Map<String, Object> toAssignmentResponse(TaskAssignment assignment) {
        WorkTask task = assignment.getTask();

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("assignmentId", assignment.getId());
        result.put("taskId", task.getId());
        result.put("title", task.getTitle());
        result.put("description", task.getDescription());
        result.put("deadline", task.getDeadline());
        result.put("priority", task.getPriority());
        result.put("taskStatus", task.getStatus());
        result.put("status", assignment.getStatus());
        result.put("overdue", isOverdue(task, List.of(assignment)));
        result.put("employeeId", assignment.getEmployeeIdSnapshot());
        result.put("employeeName", assignment.getEmployeeNameSnapshot());
        result.put("department", assignment.getEmployeeDepartmentSnapshot());
        result.put("assignedAt", assignment.getAssignedAt());
        result.put("completedAt", assignment.getCompletedAt());
        return result;
    }

    private boolean isOverdue(WorkTask task, List<TaskAssignment> assignments) {
        return "ACTIVE".equals(task.getStatus())
                && task.getDeadline() != null
                && task.getDeadline().isBefore(LocalDate.now(INDIA))
                && assignments.stream().anyMatch(a -> !"COMPLETED".equals(a.getStatus()));
    }
}
