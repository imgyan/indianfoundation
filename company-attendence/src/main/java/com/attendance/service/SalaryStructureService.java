package com.attendance.service;

import com.attendance.dto.SalaryComponentRequest;
import com.attendance.dto.SalaryStructureRequest;
import com.attendance.dto.SalaryComponentResponse;
import com.attendance.dto.SalaryRevisionResponse;
import com.attendance.dto.SalaryStructureResponse;
import com.attendance.entity.*;
import com.attendance.repository.*;

import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

@Service
public class SalaryStructureService {

    private final EmployeeRepository employeeRepository;
    private final EmployeeSalaryStructureRepository structureRepository;
    private final SalaryRevisionRepository revisionRepository;
    private final SalaryComponentRepository componentRepository;

    public SalaryStructureService(
            EmployeeRepository employeeRepository,
            EmployeeSalaryStructureRepository structureRepository,
            SalaryRevisionRepository revisionRepository,
            SalaryComponentRepository componentRepository) {
        this.employeeRepository = employeeRepository;
        this.structureRepository = structureRepository;
        this.revisionRepository = revisionRepository;
        this.componentRepository = componentRepository;
    }

    @Transactional
    public EmployeeSalaryStructure createStructure(SalaryStructureRequest request) {
        validateRequest(request);

        Employee employee = employeeRepository.findByIdForUpdate(request.employeeId())
                .orElseThrow(() -> new IllegalArgumentException(
                        "Employee was not found."
                ));

        if (!employee.isActive()) {
            throw new IllegalArgumentException(
                    "Salary cannot be assigned to an inactive employee."
            );
        }

        if (structureRepository.existsByEmployee_Id(employee.getId())) {
            throw new IllegalArgumentException(
                    "A salary structure already exists for this employee."
            );
        }

        EmployeeSalaryStructure structure = new EmployeeSalaryStructure();
        structure.setEmployee(employee);
        structure.setActive(true);
        structure = structureRepository.save(structure);

        createRevision(structure, 1, request);

        return structure;
    }

    @Transactional
    public SalaryRevision addRevision(
            Long structureId,
            SalaryStructureRequest request) {

        validateRequest(request);

        EmployeeSalaryStructure structure = structureRepository.findByIdForUpdate(structureId)
                .orElseThrow(() -> new IllegalArgumentException(
                        "Salary structure was not found."
                ));

        if (!structure.isActive()) {
            throw new IllegalArgumentException(
                    "Cannot revise an inactive salary structure."
            );
        }

        if (!structure.getEmployee().getId().equals(request.employeeId())) {
            throw new IllegalArgumentException(
                    "The employee does not own this salary structure."
            );
        }

        List<SalaryRevision> revisions =
                revisionRepository.findBySalaryStructure_IdOrderByEffectiveFromDesc(
                        structureId
                );

        if (revisions.isEmpty()) {
            throw new IllegalStateException(
                    "The salary structure has no existing revision."
            );
        }

        SalaryRevision latest = revisions.get(0);

        if (!request.effectiveFrom().isAfter(latest.getEffectiveFrom())) {
            throw new IllegalArgumentException(
                    "A new revision must start after the latest revision's effective date."
            );
        }

        latest.setEffectiveTo(request.effectiveFrom().minusDays(1));
        revisionRepository.save(latest);

        return createRevision(structure, latest.getRevisionNumber() + 1, request);
    }

    @Transactional(readOnly = true)
    public List<SalaryRevision> getRevisionHistory(Long structureId) {
        if (!structureRepository.existsById(structureId)) {
            throw new IllegalArgumentException(
                    "Salary structure was not found."
            );
        }

        return revisionRepository
                .findBySalaryStructure_IdOrderByEffectiveFromDesc(structureId);
    }

    @Transactional(readOnly = true)
    public SalaryStructureResponse getMySalaryStructureResponse(
            Authentication authentication) {

        if (authentication == null || authentication.getName() == null) {
            return null;
        }

        return employeeRepository
                .findByEmployeeIdOrUsername(
                        authentication.getName(),
                        authentication.getName()
                )
                .filter(Employee::isActive)
                .flatMap(employee ->
                        structureRepository.findByEmployee_Id(employee.getId()))
                .map(this::toStructureResponse)
                .orElse(null);
    }

    @Transactional(readOnly = true)
    public List<SalaryStructureResponse> getAllSalaryStructureResponses() {
        return structureRepository.findAll().stream()
                .map(this::toStructureResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public SalaryStructureResponse getSalaryStructureResponse(Long structureId) {
        return structureRepository.findById(structureId)
                .map(this::toStructureResponse)
                .orElse(null);
    }

    @Transactional
    public SalaryStructureResponse createStructureResponse(
            SalaryStructureRequest request) {
        return toStructureResponse(createStructure(request));
    }

    @Transactional
    public SalaryStructureResponse addRevisionResponse(
            Long structureId,
            SalaryStructureRequest request) {
        SalaryRevision revision = addRevision(structureId, request);
        return toStructureResponse(revision.getSalaryStructure());
    }

    private SalaryStructureResponse toStructureResponse(
            EmployeeSalaryStructure structure) {

        Employee employee = structure.getEmployee();

        List<SalaryRevisionResponse> revisions =
                revisionRepository
                        .findBySalaryStructure_IdOrderByEffectiveFromDesc(
                                structure.getId())
                        .stream()
                        .map(this::toRevisionResponse)
                        .toList();

        return new SalaryStructureResponse(
                structure.getId(),
                employee.getId(),
                employee.getEmployeeId(),
                employee.getName(),
                employee.getDepartment(),
                employee.getDesignation(),
                structure.isActive(),
                structure.getCreatedAt(),
                structure.getUpdatedAt(),
                revisions
        );
    }

    private SalaryRevisionResponse toRevisionResponse(
            SalaryRevision revision) {

        List<SalaryComponentResponse> components =
                componentRepository
                        .findBySalaryRevision_IdOrderByIdAsc(revision.getId())
                        .stream()
                        .map(component -> new SalaryComponentResponse(
                                component.getId(),
                                component.getName(),
                                component.getComponentType(),
                                component.getAmount()
                        ))
                        .toList();

        return new SalaryRevisionResponse(
                revision.getId(),
                revision.getRevisionNumber(),
                revision.getEffectiveFrom(),
                revision.getEffectiveTo(),
                revision.getCalculationMethod(),
                revision.getBaseAmount(),
                revision.getCurrency(),
                revision.getNotes(),
                components
        );
    }

    private SalaryRevision createRevision(
            EmployeeSalaryStructure structure,
            int revisionNumber,
            SalaryStructureRequest request) {

        SalaryRevision revision = new SalaryRevision();
        revision.setSalaryStructure(structure);
        revision.setRevisionNumber(revisionNumber);
        revision.setEffectiveFrom(request.effectiveFrom());
        revision.setCalculationMethod(request.calculationMethod());
        revision.setBaseAmount(request.baseAmount());
        revision.setCurrency("INR");
        revision.setNotes(request.notes());

        revision = revisionRepository.save(revision);
        final SalaryRevision savedRevision = revision;

        List<SalaryComponentRequest> components = request.components();

        if (components != null && !components.isEmpty()) {
            Set<String> componentNames = new HashSet<>();

            List<SalaryComponent> entities = components.stream()
                    .map(component -> {
                        String name = component.name().trim();
                        String normalizedName = name.toLowerCase(Locale.ROOT);

                        if (!componentNames.add(normalizedName)) {
                            throw new IllegalArgumentException(
                                    "Duplicate salary component: " + name
                            );
                        }

                        SalaryComponent entity = new SalaryComponent();
                        entity.setSalaryRevision(savedRevision);
                        entity.setName(name);
                        entity.setComponentType(component.componentType());
                        entity.setAmount(component.amount());
                        return entity;
                    })
                    .toList();

            componentRepository.saveAll(entities);
        }

        return revision;
    }

    private void validateRequest(SalaryStructureRequest request) {
        if (request == null) {
            throw new IllegalArgumentException(
                    "Salary details are required."
            );
        }

        if (request.employeeId() == null || request.employeeId() <= 0) {
            throw new IllegalArgumentException(
                    "A valid employee ID is required."
            );
        }

        if (request.effectiveFrom() == null) {
            throw new IllegalArgumentException(
                    "Salary effective date is required."
            );
        }

        if (request.calculationMethod() == null) {
            throw new IllegalArgumentException(
                    "Salary calculation method is required."
            );
        }

        if (!isValidMoney(request.baseAmount())) {
            throw new IllegalArgumentException(
                    "Base salary amount must be greater than zero."
            );
        }

        if (request.notes() != null && request.notes().length() > 1000) {
            throw new IllegalArgumentException(
                    "Salary notes cannot exceed 1000 characters."
            );
        }

        if (request.components() != null) {
            for (SalaryComponentRequest component : request.components()) {
                if (component == null
                        || component.name() == null
                        || component.name().isBlank()
                        || component.name().trim().length() > 100
                        || component.componentType() == null
                        || !isValidMoney(component.amount())) {
                    throw new IllegalArgumentException(
                            "Every salary component needs a name, type and positive amount."
                    );
                }

                if ("Basic Salary".equalsIgnoreCase(component.name().trim())) {
                    throw new IllegalArgumentException(
                            "Basic Salary is already entered separately and cannot be added as a component."
                    );
                }
            }
        }
    }

    private boolean isValidMoney(BigDecimal amount) {
        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            return false;
        }

        return amount.scale() <= 2
                && amount.precision() - amount.scale() <= 10;
    }
}
