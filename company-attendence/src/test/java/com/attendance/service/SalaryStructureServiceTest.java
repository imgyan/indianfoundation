package com.attendance.service;

import com.attendance.dto.SalaryComponentRequest;
import com.attendance.dto.SalaryStructureRequest;
import com.attendance.entity.*;
import com.attendance.repository.*;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class SalaryStructureServiceTest {

    @Autowired
    private SalaryStructureService salaryStructureService;

    @Autowired
    private EmployeeRepository employeeRepository;

    @Autowired
    private EmployeeSalaryStructureRepository structureRepository;

    @Autowired
    private SalaryRevisionRepository revisionRepository;

    private Employee createEmployee(boolean active) {
        String suffix = UUID.randomUUID().toString().replace("-", "");

        Employee employee = new Employee();
        employee.setEmployeeId("SAL-" + suffix);
        employee.setUsername("sal-" + suffix);
        employee.setPassword("test-password");
        employee.setName("Salary Test Employee");
        employee.setRole("EMPLOYEE");
        employee.setActive(active);

        return employeeRepository.saveAndFlush(employee);
    }

    private SalaryStructureRequest request(Long employeeId, LocalDate date) {
        return new SalaryStructureRequest(
                employeeId,
                date,
                SalaryCalculationMethod.FIXED_MONTHLY,
                new BigDecimal("25000.00"),
                "Salary test",
                List.of(
                        new SalaryComponentRequest(
                                "Special Allowance",
                                SalaryComponentType.EARNING,
                                new BigDecimal("20000.00")
                        ),
                        new SalaryComponentRequest(
                                "HRA",
                                SalaryComponentType.EARNING,
                                new BigDecimal("5000.00")
                        )
                )
        );
    }

    @Test
    void createsSalaryStructureForActiveEmployee() {
        Employee employee = createEmployee(true);

        EmployeeSalaryStructure structure =
                salaryStructureService.createStructure(
                        request(employee.getId(), LocalDate.of(2026, 1, 1))
                );

        assertNotNull(structure.getId());
        assertEquals(employee.getId(), structure.getEmployee().getId());
        assertTrue(structure.isActive());

        List<SalaryRevision> revisions =
                revisionRepository.findBySalaryStructure_IdOrderByEffectiveFromDesc(
                        structure.getId()
                );

        assertEquals(1, revisions.size());
        assertEquals(1, revisions.get(0).getRevisionNumber());
        assertEquals(
                SalaryCalculationMethod.FIXED_MONTHLY,
                revisions.get(0).getCalculationMethod()
        );
    }

    @Test
    void rejectsInactiveEmployee() {
        Employee employee = createEmployee(false);

        assertThrows(
                IllegalArgumentException.class,
                () -> salaryStructureService.createStructure(
                        request(employee.getId(), LocalDate.of(2026, 1, 1))
                )
        );

        assertFalse(structureRepository.existsByEmployee_Id(employee.getId()));
    }

    @Test
    void rejectsUnknownEmployee() {
        assertThrows(
                IllegalArgumentException.class,
                () -> salaryStructureService.createStructure(
                        request(999999999L, LocalDate.of(2026, 1, 1))
                )
        );
    }

    @Test
    void rejectsDuplicateSalaryStructure() {
        Employee employee = createEmployee(true);
        SalaryStructureRequest request =
                request(employee.getId(), LocalDate.of(2026, 1, 1));

        salaryStructureService.createStructure(request);

        assertThrows(
                IllegalArgumentException.class,
                () -> salaryStructureService.createStructure(request)
        );
    }

    @Test
    void addsEffectiveDatedRevisionAndPreservesHistory() {
        Employee employee = createEmployee(true);

        EmployeeSalaryStructure structure =
                salaryStructureService.createStructure(
                        request(employee.getId(), LocalDate.of(2026, 1, 1))
                );

        SalaryStructureRequest nextRevision = request(
                employee.getId(),
                LocalDate.of(2026, 4, 1)
        );

        SalaryRevision created = salaryStructureService.addRevision(
                structure.getId(),
                nextRevision
        );

        assertEquals(2, created.getRevisionNumber());
        assertEquals(LocalDate.of(2026, 4, 1), created.getEffectiveFrom());

        List<SalaryRevision> history =
                salaryStructureService.getRevisionHistory(structure.getId());

        assertEquals(2, history.size());

        SalaryRevision previous = history.get(1);
        assertEquals(LocalDate.of(2026, 3, 31), previous.getEffectiveTo());
        assertEquals(LocalDate.of(2026, 1, 1), previous.getEffectiveFrom());
    }

    @Test
    void rejectsRevisionForAnotherEmployee() {
        Employee first = createEmployee(true);
        Employee second = createEmployee(true);

        EmployeeSalaryStructure structure =
                salaryStructureService.createStructure(
                        request(first.getId(), LocalDate.of(2026, 1, 1))
                );

        assertThrows(
                IllegalArgumentException.class,
                () -> salaryStructureService.addRevision(
                        structure.getId(),
                        request(second.getId(), LocalDate.of(2026, 4, 1))
                )
        );
    }

    @Test
    void rejectsRevisionWithNonIncreasingEffectiveDate() {
        Employee employee = createEmployee(true);

        EmployeeSalaryStructure structure =
                salaryStructureService.createStructure(
                        request(employee.getId(), LocalDate.of(2026, 4, 1))
                );

        assertThrows(
                IllegalArgumentException.class,
                () -> salaryStructureService.addRevision(
                        structure.getId(),
                        request(employee.getId(), LocalDate.of(2026, 4, 1))
                )
        );
    }

    @Test
    void rejectsDuplicateComponentNamesIgnoringCase() {
        Employee employee = createEmployee(true);

        SalaryStructureRequest invalidRequest = new SalaryStructureRequest(
                employee.getId(),
                LocalDate.of(2026, 1, 1),
                SalaryCalculationMethod.FIXED_MONTHLY,
                new BigDecimal("25000.00"),
                null,
                List.of(
                        new SalaryComponentRequest(
                                "Basic",
                                SalaryComponentType.EARNING,
                                new BigDecimal("15000.00")
                        ),
                        new SalaryComponentRequest(
                                " basic ",
                                SalaryComponentType.EARNING,
                                new BigDecimal("10000.00")
                        )
                )
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> salaryStructureService.createStructure(invalidRequest)
        );
    }

    @Test
    void rejectsBasicSalaryAsAnAdditionalComponentIgnoringCaseAndWhitespace() {
        Employee employee = createEmployee(true);

        SalaryStructureRequest invalidRequest = new SalaryStructureRequest(
                employee.getId(),
                LocalDate.of(2026, 1, 1),
                SalaryCalculationMethod.FIXED_MONTHLY,
                new BigDecimal("25000.00"),
                null,
                List.of(
                        new SalaryComponentRequest(
                                " basic salary ",
                                SalaryComponentType.EARNING,
                                new BigDecimal("15000.00")
                        )
                )
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> salaryStructureService.createStructure(invalidRequest)
        );
    }

    @Test
    void rejectsBaseAmountWithMoreThanTwoDecimalPlaces() {
        Employee employee = createEmployee(true);
        SalaryStructureRequest valid = request(
                employee.getId(), LocalDate.of(2026, 1, 1));

        SalaryStructureRequest invalid = new SalaryStructureRequest(
                valid.employeeId(), valid.effectiveFrom(),
                valid.calculationMethod(), new BigDecimal("25000.001"),
                valid.notes(), valid.components());

        assertThrows(IllegalArgumentException.class,
                () -> salaryStructureService.createStructure(invalid));
    }

    @Test
    void rejectsBaseAmountExceedingDatabasePrecision() {
        Employee employee = createEmployee(true);
        SalaryStructureRequest valid = request(
                employee.getId(), LocalDate.of(2026, 1, 1));

        SalaryStructureRequest invalid = new SalaryStructureRequest(
                valid.employeeId(), valid.effectiveFrom(),
                valid.calculationMethod(), new BigDecimal("10000000000.00"),
                valid.notes(), valid.components());

        assertThrows(IllegalArgumentException.class,
                () -> salaryStructureService.createStructure(invalid));
    }

    @Test
    void rejectsComponentAmountWithMoreThanTwoDecimalPlaces() {
        Employee employee = createEmployee(true);
        SalaryStructureRequest valid = request(
                employee.getId(), LocalDate.of(2026, 1, 1));

        List<SalaryComponentRequest> components = List.of(
                new SalaryComponentRequest(
                        "Basic", SalaryComponentType.EARNING,
                        new BigDecimal("20000.001")),
                new SalaryComponentRequest(
                        "HRA", SalaryComponentType.EARNING,
                        new BigDecimal("5000.00")));

        SalaryStructureRequest invalid = new SalaryStructureRequest(
                valid.employeeId(), valid.effectiveFrom(),
                valid.calculationMethod(), valid.baseAmount(),
                valid.notes(), components);

        assertThrows(IllegalArgumentException.class,
                () -> salaryStructureService.createStructure(invalid));
    }

    @Test
    void rejectsComponentAmountExceedingDatabasePrecision() {
        Employee employee = createEmployee(true);
        SalaryStructureRequest valid = request(
                employee.getId(), LocalDate.of(2026, 1, 1));

        List<SalaryComponentRequest> components = List.of(
                new SalaryComponentRequest(
                        "Basic", SalaryComponentType.EARNING,
                        new BigDecimal("10000000000.00")),
                new SalaryComponentRequest(
                        "HRA", SalaryComponentType.EARNING,
                        new BigDecimal("5000.00")));

        SalaryStructureRequest invalid = new SalaryStructureRequest(
                valid.employeeId(), valid.effectiveFrom(),
                valid.calculationMethod(), valid.baseAmount(),
                valid.notes(), components);

        assertThrows(IllegalArgumentException.class,
                () -> salaryStructureService.createStructure(invalid));
    }

}
