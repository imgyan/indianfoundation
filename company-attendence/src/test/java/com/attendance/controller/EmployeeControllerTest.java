package com.attendance.controller;

import com.attendance.entity.Employee;
import com.attendance.repository.EmployeeRepository;
import com.attendance.repository.AttendanceSessionRepository;
import com.attendance.repository.ExpenseRepository;
import com.attendance.repository.LeaveRequestRepository;
import com.attendance.service.NotificationService;
import com.attendance.service.EmployeeFileService;
import com.attendance.service.TaskService;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.LocalDate;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class EmployeeControllerTest {

    private EmployeeRepository employeeRepository;
    private PasswordEncoder passwordEncoder;
    private EmployeeController controller;

    @BeforeEach
    void setUp() {
        employeeRepository = mock(EmployeeRepository.class);
        passwordEncoder = mock(PasswordEncoder.class);

        controller = new EmployeeController(
                employeeRepository,
                passwordEncoder,
                mock(AttendanceSessionRepository.class),
                mock(ExpenseRepository.class),
                mock(LeaveRequestRepository.class),
                mock(NotificationService.class),
                mock(EmployeeFileService.class),
                mock(TaskService.class));
    }

    @Test
    void createEmployeeRequiresJoiningDate() {
        var request = new EmployeeController.EmployeeRequest(
                "EMP-TEST-1", "testuser", "password123", "Test Employee",
                null, null, null, null, null);

        var response = controller.addEmployee(request);

        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
        verifyNoInteractions(employeeRepository);
    }

    @Test
    void updatePreservesExistingJoiningDateWhenRequestOmitsIt() {
        Employee employee = new Employee();
        employee.setId(7L);
        employee.setRole("EMPLOYEE");
        employee.setName("Old Name");
        employee.setUsername("olduser");
        employee.setJoiningDate(LocalDate.of(2020, 4, 15).atStartOfDay());

        when(employeeRepository.findById(7L)).thenReturn(Optional.of(employee));

        var request = new EmployeeController.EmployeeUpdateRequest(
                "newuser", "Updated Name", null, null, null, "Officer", null);

        var response = controller.updateEmployee(7L, request);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertEquals(LocalDate.of(2020, 4, 15), employee.getJoiningDate().toLocalDate());
        assertEquals("Officer", employee.getDesignation());
        verify(employeeRepository).save(employee);
    }

    @Test
    void updateSavesNewJoiningDateAndDesignation() {
        Employee employee = new Employee();
        employee.setId(8L);
        employee.setRole("EMPLOYEE");
        employee.setName("Old Name");
        employee.setUsername("olduser");

        when(employeeRepository.findById(8L)).thenReturn(Optional.of(employee));

        var request = new EmployeeController.EmployeeUpdateRequest(
                "newuser", "Updated Name", null, null, null, "Manager",
                LocalDate.of(2021, 2, 1));

        var response = controller.updateEmployee(8L, request);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertEquals(LocalDate.of(2021, 2, 1), employee.getJoiningDate().toLocalDate());
        assertEquals("Manager", employee.getDesignation());
        verify(employeeRepository).save(employee);
    }
}
