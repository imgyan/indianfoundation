package com.attendance.service;

import static org.junit.jupiter.api.Assertions.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import com.attendance.entity.Employee;
import com.attendance.entity.SalaryRevision;
import com.attendance.entity.SalaryStructure;
import com.attendance.repository.EmployeeRepository;
import com.attendance.repository.SalaryRevisionRepository;
import com.attendance.repository.SalaryStructureRepository;
import com.attendance.repository.NotificationRepository;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class SalaryManagementServiceTest {

    @Autowired
    private SalaryManagementService salaryManagementService;

    @Autowired
    private EmployeeRepository employeeRepository;

    @Autowired
    private SalaryStructureRepository structureRepository;

    @Autowired
    private SalaryRevisionRepository revisionRepository;

    @Autowired
    private NotificationRepository notificationRepository;

    private Employee createEmployee() {
        String suffix = UUID.randomUUID().toString().replace("-", "");

        Employee employee = new Employee();
        employee.setEmployeeId("SALARY-" + suffix);
        employee.setUsername("salary-" + suffix);
        employee.setPassword("test-password");
        employee.setName("Salary Test Employee");
        employee.setDepartment("Testing");
        employee.setDesignation("Tester");
        employee.setRole("EMPLOYEE");
        employee.setActive(true);

        return employeeRepository.saveAndFlush(employee);
    }

    private Authentication adminAuthentication() {
        return UsernamePasswordAuthenticationToken.authenticated(
                "salary-admin",
                "test-password",
                List.of(new SimpleGrantedAuthority("ROLE_ADMIN")));
    }

    private SalaryStructure requestedSalary(String basic) {
        SalaryStructure structure = new SalaryStructure();
        structure.setBasicSalary(new BigDecimal(basic));
        structure.setHra(new BigDecimal("5000.00"));
        structure.setConveyance(new BigDecimal("1000.00"));
        return structure;
    }

    private SalaryStructure createInitialSalary(Employee employee, LocalDate effectiveFrom) {
        return salaryManagementService.createStructure(
                adminAuthentication(),
                employee.getEmployeeId(),
                requestedSalary("30000.00"),
                effectiveFrom,
                "Initial salary");
    }

    @Test
    void createsInitialSalaryAsActiveWhenEffectiveToday() {
        Employee employee = createEmployee();

        SalaryStructure saved = createInitialSalary(employee, LocalDate.now(
                java.time.ZoneId.of("Asia/Kolkata")));

        assertTrue(saved.isActive());
        assertFalse(saved.isScheduled());
        assertEquals(employee.getEmployeeId(), saved.getEmployeeIdSnapshot());
        assertEquals(employee.getName(), saved.getEmployeeNameSnapshot());
        assertEquals(new BigDecimal("30000.00"), saved.getBasicSalary());
    }

    @Test
    void schedulesInitialSalaryWhenEffectiveDateIsInFuture() {
        Employee employee = createEmployee();

        SalaryStructure saved = createInitialSalary(
                employee,
                LocalDate.now(java.time.ZoneId.of("Asia/Kolkata")).plusDays(5));

        assertFalse(saved.isActive());
        assertTrue(saved.isScheduled());
    }

    @Test
    void immediateRevisionActivatesNewStructureAndPreservesHistory() {
        Employee employee = createEmployee();
        LocalDate today = LocalDate.now(java.time.ZoneId.of("Asia/Kolkata"));

        SalaryStructure old = createInitialSalary(employee, today.minusDays(1));

        SalaryStructure revised = salaryManagementService.reviseStructure(
                adminAuthentication(),
                employee.getEmployeeId(),
                requestedSalary("40000.00"),
                today,
                "Annual salary increase");

        SalaryStructure savedOld = structureRepository.findById(old.getId()).orElseThrow();

        assertFalse(savedOld.isActive());
        assertTrue(revised.isActive());
        assertFalse(revised.isScheduled());

        List<SalaryRevision> revisions =
                revisionRepository.findByEmployeeIdSnapshotOrderByEffectiveFromDesc(
                        employee.getEmployeeId());

        assertEquals(1, revisions.size());
        assertEquals(new BigDecimal("30000.00"),
                revisions.get(0).getPreviousBasicSalary());
        assertEquals(new BigDecimal("40000.00"),
                revisions.get(0).getRevisedBasicSalary());
    }

    @Test
    void futureRevisionLeavesCurrentSalaryActiveUntilActivation() {
        Employee employee = createEmployee();
        LocalDate today = LocalDate.now(java.time.ZoneId.of("Asia/Kolkata"));

        SalaryStructure old = createInitialSalary(employee, today.minusDays(1));

        SalaryStructure scheduled = salaryManagementService.reviseStructure(
                adminAuthentication(),
                employee.getEmployeeId(),
                requestedSalary("45000.00"),
                today.plusDays(5),
                "Future salary revision");

        SalaryStructure savedOld = structureRepository.findById(old.getId()).orElseThrow();

        assertTrue(savedOld.isActive());
        assertFalse(scheduled.isActive());
        assertTrue(scheduled.isScheduled());
    }

    @Test
    void schedulerActivatesDueRevisionAndNotifiesEmployee() {
        Employee employee = createEmployee();
        LocalDate today = LocalDate.now(java.time.ZoneId.of("Asia/Kolkata"));

        SalaryStructure old = createInitialSalary(employee, today.minusDays(1));

        SalaryStructure scheduled = salaryManagementService.reviseStructure(
                adminAuthentication(),
                employee.getEmployeeId(),
                requestedSalary("50000.00"),
                today.plusDays(5),
                "Scheduled revision");

        SalaryStructure due = structureRepository.findById(scheduled.getId()).orElseThrow();
        due.setEffectiveFrom(today);
        structureRepository.saveAndFlush(due);

        List<SalaryRevision> revisions =
                revisionRepository.findBySalaryStructureIdSnapshotOrderByEffectiveFromDesc(
                        old.getId());

        assertEquals(1, revisions.size());
        SalaryRevision revision = revisions.get(0);
        revision.setEffectiveFrom(today);
        revisionRepository.saveAndFlush(revision);

        int activated = salaryManagementService.activateDueScheduledStructures();

        SalaryStructure savedOld = structureRepository.findById(old.getId()).orElseThrow();
        SalaryStructure savedDue = structureRepository.findById(due.getId()).orElseThrow();

        assertEquals(1, activated);
        assertFalse(savedOld.isActive());
        assertTrue(savedDue.isActive());
        assertFalse(savedDue.isScheduled());
        assertTrue(notificationRepository.existsByDedupeKey(
                "salary-revision-effective:" + revision.getId()));
    }

    @Test
    void rejectsSecondScheduledRevisionForSameEmployee() {
        Employee employee = createEmployee();
        LocalDate today = LocalDate.now(java.time.ZoneId.of("Asia/Kolkata"));

        createInitialSalary(employee, today.minusDays(1));

        salaryManagementService.reviseStructure(
                adminAuthentication(),
                employee.getEmployeeId(),
                requestedSalary("42000.00"),
                today.plusDays(5),
                "First scheduled revision");

        assertThrows(IllegalArgumentException.class, () ->
                salaryManagementService.reviseStructure(
                        adminAuthentication(),
                        employee.getEmployeeId(),
                        requestedSalary("45000.00"),
                        today.plusDays(10),
                        "Second scheduled revision"));
    }

    @Test
    void schedulerNotifiesEmployeeWhenInitialScheduledSalaryBecomesEffective() {
        Employee employee = createEmployee();
        LocalDate today = LocalDate.now(java.time.ZoneId.of("Asia/Kolkata"));

        SalaryStructure scheduled = createInitialSalary(
                employee, today.plusDays(5));

        scheduled.setEffectiveFrom(today);
        structureRepository.saveAndFlush(scheduled);

        int activated = salaryManagementService.activateDueScheduledStructures();

        SalaryStructure saved = structureRepository.findById(scheduled.getId()).orElseThrow();

        assertEquals(1, activated);
        assertTrue(saved.isActive());
        assertFalse(saved.isScheduled());
        assertTrue(notificationRepository.existsByDedupeKey(
                "salary-structure-effective:" + saved.getId()));
    }
}
