package com.attendance.service;

import com.attendance.entity.Employee;
import com.attendance.entity.SalaryRevision;
import com.attendance.entity.SalaryStructure;
import com.attendance.repository.EmployeeRepository;
import com.attendance.repository.SalaryRevisionRepository;
import com.attendance.repository.SalaryStructureRepository;

import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

@Service
public class SalaryManagementService {

    private static final ZoneId INDIA = ZoneId.of("Asia/Kolkata");
    private static final BigDecimal MAX_AMOUNT =
            new BigDecimal("9999999999.99");

    private final SalaryStructureRepository structureRepository;
    private final SalaryRevisionRepository revisionRepository;
    private final EmployeeRepository employeeRepository;
    private final NotificationService notificationService;

    public SalaryManagementService(
            SalaryStructureRepository structureRepository,
            SalaryRevisionRepository revisionRepository,
            EmployeeRepository employeeRepository,
            NotificationService notificationService) {
        this.structureRepository = structureRepository;
        this.revisionRepository = revisionRepository;
        this.employeeRepository = employeeRepository;
        this.notificationService = notificationService;
    }

    private Employee requireEmployee(String employeeId) {
        if (employeeId == null || employeeId.isBlank()) {
            throw new IllegalArgumentException("Employee ID is required.");
        }

        Employee candidate = employeeRepository
                .findByEmployeeId(employeeId.trim())
                .filter(Employee::isActive)
                .orElseThrow(() ->
                        new IllegalArgumentException("Active employee not found."));

        return employeeRepository.findByIdForUpdate(candidate.getId())
                .filter(Employee::isActive)
                .orElseThrow(() ->
                        new IllegalArgumentException("Active employee not found."));
    }

    private void validateAmounts(SalaryStructure s) {
        List<BigDecimal> amounts = List.of(
                safe(s.getBasicSalary()), safe(s.getHra()),
                safe(s.getConveyance()), safe(s.getMedicalAllowance()),
                safe(s.getSpecialAllowance()), safe(s.getOtherEarnings()),
                safe(s.getProvidentFund()), safe(s.getEsi()),
                safe(s.getProfessionalTax()), safe(s.getTds()),
                safe(s.getOtherDeductions())
        );

        for (BigDecimal amount : amounts) {
            if (amount.compareTo(BigDecimal.ZERO) < 0
                    || amount.compareTo(MAX_AMOUNT) > 0
                    || amount.scale() > 2) {
                throw new IllegalArgumentException(
                        "Salary amounts must be non-negative, within the allowed limit, and have at most two decimal places.");
            }
        }
    }

    private BigDecimal safe(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }

    private void copyAmounts(SalaryStructure source, SalaryStructure target) {
        target.setBasicSalary(safe(source.getBasicSalary()));
        target.setHra(safe(source.getHra()));
        target.setConveyance(safe(source.getConveyance()));
        target.setMedicalAllowance(safe(source.getMedicalAllowance()));
        target.setSpecialAllowance(safe(source.getSpecialAllowance()));
        target.setOtherEarnings(safe(source.getOtherEarnings()));
        target.setProvidentFund(safe(source.getProvidentFund()));
        target.setEsi(safe(source.getEsi()));
        target.setProfessionalTax(safe(source.getProfessionalTax()));
        target.setTds(safe(source.getTds()));
        target.setOtherDeductions(safe(source.getOtherDeductions()));
    }

    private void copyEmployeeSnapshot(Employee employee, SalaryStructure structure) {
        structure.setEmployeeDatabaseIdSnapshot(employee.getId());
        structure.setEmployeeIdSnapshot(employee.getEmployeeId());
        structure.setEmployeeNameSnapshot(employee.getName());
        structure.setEmployeeDepartmentSnapshot(employee.getDepartment());
        structure.setEmployeeDesignationSnapshot(employee.getDesignation());
    }

    private SalaryRevision recordRevision(
            SalaryStructure old,
            SalaryStructure revised,
            LocalDate effectiveFrom,
            String reason,
            String changedBy) {

        SalaryRevision r = new SalaryRevision();
        r.setSalaryStructureIdSnapshot(old.getId());
        r.setEmployeeDatabaseIdSnapshot(old.getEmployeeDatabaseIdSnapshot());
        r.setEmployeeIdSnapshot(old.getEmployeeIdSnapshot());
        r.setEmployeeNameSnapshot(old.getEmployeeNameSnapshot());
        r.setEmployeeDepartmentSnapshot(old.getEmployeeDepartmentSnapshot());

        r.setPreviousBasicSalary(safe(old.getBasicSalary()));
        r.setPreviousHra(safe(old.getHra()));
        r.setPreviousConveyance(safe(old.getConveyance()));
        r.setPreviousMedicalAllowance(safe(old.getMedicalAllowance()));
        r.setPreviousSpecialAllowance(safe(old.getSpecialAllowance()));
        r.setPreviousOtherEarnings(safe(old.getOtherEarnings()));
        r.setPreviousProvidentFund(safe(old.getProvidentFund()));
        r.setPreviousEsi(safe(old.getEsi()));
        r.setPreviousProfessionalTax(safe(old.getProfessionalTax()));
        r.setPreviousTds(safe(old.getTds()));
        r.setPreviousOtherDeductions(safe(old.getOtherDeductions()));

        r.setRevisedBasicSalary(safe(revised.getBasicSalary()));
        r.setRevisedHra(safe(revised.getHra()));
        r.setRevisedConveyance(safe(revised.getConveyance()));
        r.setRevisedMedicalAllowance(safe(revised.getMedicalAllowance()));
        r.setRevisedSpecialAllowance(safe(revised.getSpecialAllowance()));
        r.setRevisedOtherEarnings(safe(revised.getOtherEarnings()));
        r.setRevisedProvidentFund(safe(revised.getProvidentFund()));
        r.setRevisedEsi(safe(revised.getEsi()));
        r.setRevisedProfessionalTax(safe(revised.getProfessionalTax()));
        r.setRevisedTds(safe(revised.getTds()));
        r.setRevisedOtherDeductions(safe(revised.getOtherDeductions()));

        r.setEffectiveFrom(effectiveFrom);
        r.setReason(reason.trim());
        r.setChangedBy(changedBy);
        return revisionRepository.save(r);
    }

    private void validateRequest(
            SalaryStructure structure, LocalDate effectiveFrom) {
        if (structure == null) {
            throw new IllegalArgumentException("Salary details are required.");
        }
        if (effectiveFrom == null) {
            throw new IllegalArgumentException("Effective date is required.");
        }
        validateAmounts(structure);
    }

    private String admin(Authentication authentication) {
        if (authentication == null || !authentication.isAuthenticated()
                || authentication.getName() == null
                || authentication.getName().isBlank()
                || authentication.getAuthorities().stream()
                    .noneMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()))) {
            throw new SecurityException("Administrator access required.");
        }
        return authentication.getName();
    }

    @Transactional
    public SalaryStructure createStructure(
            Authentication authentication,
            String employeeId,
            SalaryStructure requested,
            LocalDate effectiveFrom,
            String remarks) {

        String changedBy = admin(authentication);
        validateRequest(requested, effectiveFrom);

        Employee employee = requireEmployee(employeeId);
        String employeeSnapshotId = employee.getEmployeeId();

        if (structureRepository
                .findFirstByEmployeeIdSnapshotAndActiveTrueOrderByEffectiveFromDesc(
                        employeeSnapshotId).isPresent()) {
            throw new IllegalArgumentException(
                    "An active salary structure already exists. Use the revision operation.");
        }

        if (structureRepository.existsByEmployeeIdSnapshotAndEffectiveFrom(
                employeeSnapshotId, effectiveFrom)) {
            throw new IllegalArgumentException(
                    "A salary structure already exists for this effective date.");
        }

        if (structureRepository.existsByEmployeeIdSnapshotAndScheduledTrue(
                employeeSnapshotId)) {
            throw new IllegalArgumentException(
                    "A future salary structure is already scheduled for this employee.");
        }

        boolean futureDated = effectiveFrom.isAfter(LocalDate.now(INDIA));

        SalaryStructure structure = new SalaryStructure();
        copyEmployeeSnapshot(employee, structure);
        copyAmounts(requested, structure);
        structure.setEffectiveFrom(effectiveFrom);
        structure.setAdminRemarks(remarks);
        structure.setCreatedBy(changedBy);
        structure.setUpdatedBy(changedBy);
        structure.setActive(!futureDated);
        structure.setScheduled(futureDated);

        SalaryStructure saved = structureRepository.save(structure);
        notificationService.notifySalaryStructureCreated(
                employeeSnapshotId, saved.getId());
        return saved;
    }

    @Transactional
    public SalaryStructure reviseStructure(
            Authentication authentication,
            String employeeId,
            SalaryStructure requested,
            LocalDate effectiveFrom,
            String reason) {

        String changedBy = admin(authentication);
        validateRequest(requested, effectiveFrom);

        if (reason == null || reason.isBlank() || reason.trim().length() > 1000) {
            throw new IllegalArgumentException(
                    "A revision reason is required (maximum 1000 characters).");
        }

        Employee employee = requireEmployee(employeeId);
        String employeeSnapshotId = employee.getEmployeeId();

        SalaryStructure old = structureRepository
                .findFirstByEmployeeIdSnapshotAndActiveTrueOrderByEffectiveFromDesc(
                        employeeSnapshotId)
                .orElseThrow(() ->
                        new IllegalArgumentException("No active salary structure exists."));

        if (!effectiveFrom.isAfter(old.getEffectiveFrom())) {
            throw new IllegalArgumentException(
                    "Revision effective date must be after the current structure's effective date.");
        }

        if (structureRepository.existsByEmployeeIdSnapshotAndEffectiveFrom(
                employeeSnapshotId, effectiveFrom)) {
            throw new IllegalArgumentException(
                    "A salary structure already exists for this effective date.");
        }

        if (structureRepository.existsByEmployeeIdSnapshotAndScheduledTrue(
                employeeSnapshotId)) {
            throw new IllegalArgumentException(
                    "A future salary revision is already scheduled for this employee.");
        }

        boolean futureDated = effectiveFrom.isAfter(LocalDate.now(INDIA));

        SalaryStructure revised = new SalaryStructure();
        copyEmployeeSnapshot(employee, revised);
        copyAmounts(requested, revised);
        revised.setEffectiveFrom(effectiveFrom);
        revised.setAdminRemarks(reason.trim());
        revised.setCreatedBy(changedBy);
        revised.setUpdatedBy(changedBy);
        revised.setActive(!futureDated);
        revised.setScheduled(futureDated);

        SalaryStructure saved = structureRepository.save(revised);
        SalaryRevision revision = recordRevision(
                old, saved, effectiveFrom, reason, changedBy);

        if (!futureDated) {
            old.setActive(false);
            old.setUpdatedBy(changedBy);
            structureRepository.save(old);

            notificationService.notifySalaryRevised(
                    employeeSnapshotId, revision.getId());
        } else {
            notificationService.notifySalaryRevisionScheduled(
                    employeeSnapshotId, revision.getId(), effectiveFrom);
        }

        return saved;
    }

    @Transactional
    public int activateDueScheduledStructures() {
        LocalDate today = LocalDate.now(INDIA);

        List<SalaryStructure> dueStructures =
                structureRepository
                        .findByScheduledTrueAndEffectiveFromLessThanEqualOrderByEffectiveFromAsc(
                                today);

        int activated = 0;

        for (SalaryStructure due : dueStructures) {
            Employee employee = employeeRepository
                    .findByEmployeeId(due.getEmployeeIdSnapshot())
                    .filter(Employee::isActive)
                    .orElse(null);

            if (employee == null) {
                continue;
            }

            Employee lockedEmployee = employeeRepository
                    .findByIdForUpdate(employee.getId())
                    .filter(Employee::isActive)
                    .orElse(null);

            if (lockedEmployee == null) {
                continue;
            }

            SalaryStructure current = structureRepository
                    .findFirstByEmployeeIdSnapshotAndActiveTrueOrderByEffectiveFromDesc(
                            due.getEmployeeIdSnapshot())
                    .orElse(null);

            if (current != null) {
                current.setActive(false);
                current.setUpdatedBy("SYSTEM_SCHEDULER");
                structureRepository.save(current);
            }

            due.setActive(true);
            due.setScheduled(false);
            due.setUpdatedBy("SYSTEM_SCHEDULER");
            structureRepository.save(due);

            if (current != null) {
                SalaryRevision revision = revisionRepository
                        .findBySalaryStructureIdSnapshotOrderByEffectiveFromDesc(
                                current.getId())
                        .stream()
                        .filter(r -> due.getEffectiveFrom().equals(r.getEffectiveFrom()))
                        .findFirst()
                        .orElse(null);

                if (revision != null) {
                    notificationService.notifySalaryRevisionEffective(
                            due.getEmployeeIdSnapshot(), revision.getId());
                }
            } else {
                notificationService.notifySalaryStructureEffective(
                        due.getEmployeeIdSnapshot(), due.getId());
            }

            activated++;
        }

        return activated;
    }

    @Transactional(readOnly = true)
    public List<SalaryStructure> getEmployeeStructures(String employeeId) {
        return structureRepository
                .findByEmployeeIdSnapshotOrderByEffectiveFromDesc(employeeId);
    }

    @Transactional(readOnly = true)
    public List<SalaryRevision> getEmployeeRevisions(String employeeId) {
        return revisionRepository
                .findByEmployeeIdSnapshotOrderByEffectiveFromDesc(employeeId);
    }
}
