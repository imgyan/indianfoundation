package com.attendance.service;

import static org.junit.jupiter.api.Assertions.*;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.attendance.entity.Employee;
import com.attendance.entity.TaskAssignment;
import com.attendance.entity.WorkTask;
import com.attendance.repository.EmployeeRepository;
import com.attendance.repository.TaskAssignmentRepository;
import com.attendance.repository.WorkTaskRepository;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class TaskServiceTest {

    @Autowired
    private TaskService taskService;

    @Autowired
    private EmployeeRepository employeeRepository;

    @Autowired
    private WorkTaskRepository taskRepository;

    @Autowired
    private TaskAssignmentRepository assignmentRepository;

    private Employee createEmployee(String role) {
        String suffix = UUID.randomUUID().toString().replace("-", "");

        Employee employee = new Employee();
        employee.setEmployeeId("TASK-" + suffix);
        employee.setUsername("task-" + suffix);
        employee.setPassword("test-password");
        employee.setName("Task Test " + role);
        employee.setDepartment("Testing");
        employee.setRole(role);
        employee.setActive(true);

        return employeeRepository.saveAndFlush(employee);
    }

    private Authentication authentication(Employee employee) {
        return new UsernamePasswordAuthenticationToken(
                employee.getEmployeeId(), "test-password");
    }

    private Map<String, Object> createTask(
            Employee admin, List<Employee> employees, LocalDate deadline) {

        return taskService.createTask(
                authentication(admin),
                "Test task",
                "Task description",
                deadline,
                "HIGH",
                employees.stream().map(Employee::getId).toList());
    }

    private Long assignmentId(Map<String, Object> task, int index) {
        List<?> assignments = (List<?>) task.get("assignments");
        Map<?, ?> assignment = (Map<?, ?>) assignments.get(index);
        return ((Number) assignment.get("assignmentId")).longValue();
    }

    @Test
    void adminCanCreateTaskForMultipleEmployees() {
        Employee admin = createEmployee("ADMIN");
        Employee first = createEmployee("EMPLOYEE");
        Employee second = createEmployee("EMPLOYEE");

        Map<String, Object> result = createTask(
                admin, List.of(first, second), LocalDate.now().plusDays(3));

        assertEquals("Test task", result.get("title"));
        assertEquals("HIGH", result.get("priority"));
        assertEquals(2, result.get("totalAssignees"));
        assertEquals(2L, result.get("pendingCount"));
        assertEquals("ACTIVE", result.get("status"));
    }

    @Test
    void nonAdminCannotCreateTask() {
        Employee employee = createEmployee("EMPLOYEE");
        Employee assignee = createEmployee("EMPLOYEE");

        assertThrows(AccessDeniedException.class, () ->
                createTask(employee, List.of(assignee), LocalDate.now().plusDays(1)));

        assertTrue(taskRepository.findAll().isEmpty());
    }

    @Test
    void employeesHaveIndependentAssignmentStatuses() {
        Employee admin = createEmployee("ADMIN");
        Employee first = createEmployee("EMPLOYEE");
        Employee second = createEmployee("EMPLOYEE");

        Map<String, Object> task = createTask(
                admin, List.of(first, second), LocalDate.now().plusDays(2));

        Long firstAssignmentId = assignmentId(task, 0);
        Long secondAssignmentId = assignmentId(task, 1);

        Map<String, Object> updated = taskService.updateMyTaskStatus(
                authentication(first), firstAssignmentId, "COMPLETED");

        assertEquals("COMPLETED", updated.get("status"));
        assertNotNull(updated.get("completedAt"));

        TaskAssignment firstAssignment =
                assignmentRepository.findById(firstAssignmentId).orElseThrow();
        TaskAssignment secondAssignment =
                assignmentRepository.findById(secondAssignmentId).orElseThrow();

        assertEquals("COMPLETED", firstAssignment.getStatus());
        assertEquals("PENDING", secondAssignment.getStatus());
        assertNull(secondAssignment.getCompletedAt());
    }

    @Test
    void employeeCannotUpdateAnotherEmployeesAssignment() {
        Employee admin = createEmployee("ADMIN");
        Employee first = createEmployee("EMPLOYEE");
        Employee second = createEmployee("EMPLOYEE");

        Map<String, Object> task = createTask(
                admin, List.of(first), LocalDate.now().plusDays(2));

        Long assignmentId = assignmentId(task, 0);

        assertThrows(RuntimeException.class, () ->
                taskService.updateMyTaskStatus(
                        authentication(second), assignmentId, "COMPLETED"));

        assertEquals("PENDING",
                assignmentRepository.findById(assignmentId).orElseThrow().getStatus());
    }

    @Test
    void overdueIsCalculatedForPastDeadlineAndPendingAssignment() {
        Employee admin = createEmployee("ADMIN");
        Employee employee = createEmployee("EMPLOYEE");

        Map<String, Object> task = createTask(
                admin, List.of(employee), LocalDate.now().minusDays(1));

        assertEquals(Boolean.TRUE, task.get("overdue"));
    }

    @Test
    void cancellingTaskChangesTaskStatus() {
        Employee admin = createEmployee("ADMIN");
        Employee employee = createEmployee("EMPLOYEE");

        Map<String, Object> task = createTask(
                admin, List.of(employee), LocalDate.now().plusDays(2));

        Long taskId = ((Number) task.get("id")).longValue();

        Map<String, Object> cancelled = taskService.cancelTask(authentication(admin), taskId);

        assertEquals("CANCELLED", cancelled.get("status"));
        assertFalse((Boolean) cancelled.get("overdue"));
    }

    @Test
    void employeeCannotCancelTask() {
        Employee admin = createEmployee("ADMIN");
        Employee employee = createEmployee("EMPLOYEE");

        Map<String, Object> task = createTask(
                admin, List.of(employee), LocalDate.now().plusDays(2));

        Long taskId = ((Number) task.get("id")).longValue();

        assertThrows(
                AccessDeniedException.class,
                () -> taskService.cancelTask(authentication(employee), taskId));

        assertEquals("ACTIVE", taskRepository.findById(taskId).orElseThrow().getStatus());
    }

    @Test
    void detachingEmployeePreservesAssignmentSnapshots() {
        Employee admin = createEmployee("ADMIN");
        Employee employee = createEmployee("EMPLOYEE");

        Map<String, Object> task = createTask(
                admin, List.of(employee), LocalDate.now().plusDays(2));

        Long assignmentId = assignmentId(task, 0);
        String employeeId = employee.getEmployeeId();
        String employeeName = employee.getName();

        int detached = taskService.detachEmployeeAssignments(employee.getId());

        TaskAssignment assignment =
                assignmentRepository.findById(assignmentId).orElseThrow();

        assertEquals(1, detached);
        assertNull(assignment.getEmployee());
        assertEquals(employeeId, assignment.getEmployeeIdSnapshot());
        assertEquals(employeeName, assignment.getEmployeeNameSnapshot());
        assertEquals("PENDING", assignment.getStatus());
    }
}
