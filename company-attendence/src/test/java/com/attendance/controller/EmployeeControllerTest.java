package com.attendance.controller;

import com.attendance.entity.Employee;
import com.attendance.repository.EmployeeRepository;
import com.attendance.repository.AttendanceSessionRepository;
import com.attendance.repository.ExpenseRepository;
import com.attendance.repository.LeaveRequestRepository;
import com.attendance.repository.PayrollRecordRepository;
import com.attendance.entity.PayrollRecord;
import com.attendance.entity.AttendanceSession;
import com.attendance.entity.Expense;
import com.attendance.entity.LeaveRequest;
import com.attendance.service.NotificationService;
import com.attendance.service.EmployeeFileService;
import com.attendance.service.TaskService;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.LocalDate;
import java.util.Optional;
import java.util.List;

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
                mock(PayrollRecordRepository.class),
                mock(NotificationService.class),
                mock(EmployeeFileService.class),
                mock(TaskService.class));
    }

    @Test
    void permanentDeleteDetachesPayrollRecordsAndPreservesSnapshots() {
        Employee employee = new Employee();
        employee.setRole("EMPLOYEE");
        employee.setEmployeeId("EMP-OLD-1");
        employee.setName("Former Employee");
        employee.setDepartment("Operations");

        PayrollRecord payrollRecord = new PayrollRecord();
        payrollRecord.setEmployee(employee);
        payrollRecord.setEmployeeIdSnapshot("EMP-OLD-1");
        payrollRecord.setEmployeeNameSnapshot("Former Employee");
        payrollRecord.setEmployeeDepartmentSnapshot("Operations");

        var attendanceRepository = mock(AttendanceSessionRepository.class);
        var expenseRepository = mock(ExpenseRepository.class);
        var leaveRepository = mock(LeaveRequestRepository.class);
        var payrollRepository = mock(PayrollRecordRepository.class);

        var testController = new EmployeeController(
                employeeRepository,
                passwordEncoder,
                attendanceRepository,
                expenseRepository,
                leaveRepository,
                payrollRepository,
                mock(NotificationService.class),
                mock(EmployeeFileService.class),
                mock(TaskService.class));

        when(employeeRepository.findById(12L)).thenReturn(Optional.of(employee));
        when(attendanceRepository.findByEmployeeIdOrderByCheckInDesc(12L))
                .thenReturn(List.<AttendanceSession>of());
        when(expenseRepository.findByEmployeeIdOrderBySubmittedAtDesc(12L))
                .thenReturn(List.<Expense>of());
        when(leaveRepository.findByEmployeeIdOrderByAppliedAtDesc(12L))
                .thenReturn(List.<LeaveRequest>of());
        when(payrollRepository.findByEmployee_Id(12L))
                .thenReturn(List.of(payrollRecord));

        var response = testController.permanentlyDeleteEmployee(12L);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertNull(payrollRecord.getEmployee());
        assertEquals("EMP-OLD-1", payrollRecord.getEmployeeIdSnapshot());
        assertEquals("Former Employee", payrollRecord.getEmployeeNameSnapshot());
        assertEquals("Operations", payrollRecord.getEmployeeDepartmentSnapshot());

        verify(payrollRepository).saveAll(List.of(payrollRecord));
        verify(payrollRepository).flush();
        verify(employeeRepository).delete(employee);
    }

    @Test
    void createEmployeeRequiresJoiningDate() {
        var request = new EmployeeController.EmployeeRequest(
                "EMP-TEST-1", "testuser", "password123", "Test Employee",
                null, null, null, null, null, null);

        var response = controller.addEmployee(request);

        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
        verifyNoInteractions(employeeRepository);
    }

    @Test
    void createEmployeeRejectsLastWorkingDateBeforeJoiningDate() {
        when(passwordEncoder.encode("password123")).thenReturn("encoded");

        var request = new EmployeeController.EmployeeRequest(
                "EMP-TEST-2", "testuser2", "password123", "Test Employee",
                null, null, null, null,
                LocalDate.of(2026, 5, 10),
                LocalDate.of(2026, 5, 9));

        var response = controller.addEmployee(request);

        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
        verify(employeeRepository, never()).save(any(Employee.class));
    }

    @Test
    void updatePreservesExistingJoiningDateWhenRequestOmitsIt() {
        Employee employee = new Employee();
        employee.setRole("EMPLOYEE");
        employee.setName("Old Name");
        employee.setUsername("olduser");
        employee.setJoiningDate(LocalDate.of(2020, 4, 15).atStartOfDay());

        when(employeeRepository.findById(7L))
                .thenReturn(Optional.of(employee));

        var request = new EmployeeController.EmployeeUpdateRequest(
                "newuser", "Updated Name", null, null, null, "Officer",
                null, null);

        var response = controller.updateEmployee(7L, request);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertEquals(LocalDate.of(2020, 4, 15),
                employee.getJoiningDate().toLocalDate());
        assertEquals("Officer", employee.getDesignation());
        verify(employeeRepository).save(employee);
    }

    @Test
    void updateSavesJoiningDateLastWorkingDateAndDesignation() {
        Employee employee = new Employee();
        employee.setRole("EMPLOYEE");
        employee.setName("Old Name");
        employee.setUsername("olduser");

        when(employeeRepository.findById(8L))
                .thenReturn(Optional.of(employee));

        var request = new EmployeeController.EmployeeUpdateRequest(
                "newuser", "Updated Name", null, null, null, "Manager",
                LocalDate.of(2021, 2, 1),
                LocalDate.of(2026, 5, 31));

        var response = controller.updateEmployee(8L, request);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertEquals(LocalDate.of(2021, 2, 1),
                employee.getJoiningDate().toLocalDate());
        assertEquals(LocalDate.of(2026, 5, 31),
                employee.getLastWorkingDate());
        assertEquals("Manager", employee.getDesignation());
        verify(employeeRepository).save(employee);
    }
}
