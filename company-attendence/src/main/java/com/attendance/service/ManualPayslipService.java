package com.attendance.service;

import com.attendance.dto.ManualPayslipRequest;
import com.attendance.entity.Employee;
import com.attendance.entity.ManualPayslip;
import com.attendance.entity.SalaryStructure;
import com.attendance.repository.EmployeeRepository;
import com.attendance.repository.ManualPayslipRepository;
import com.attendance.repository.SalaryStructureRepository;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;

@Service
public class ManualPayslipService {

    private static final ZoneId INDIA = ZoneId.of("Asia/Kolkata");
    private static final BigDecimal MAX_AMOUNT =
            new BigDecimal("9999999999.99");

    private final ManualPayslipRepository payslipRepository;
    private final EmployeeRepository employeeRepository;
    private final SalaryStructureRepository structureRepository;
    private final NotificationService notificationService;
    private final ManualPayslipPdfService pdfService;

    public ManualPayslipService(
            ManualPayslipRepository payslipRepository,
            EmployeeRepository employeeRepository,
            SalaryStructureRepository structureRepository,
            NotificationService notificationService,
            ManualPayslipPdfService pdfService) {
        this.payslipRepository = payslipRepository;
        this.employeeRepository = employeeRepository;
        this.structureRepository = structureRepository;
        this.notificationService = notificationService;
        this.pdfService = pdfService;
    }

    private String requireAdmin(Authentication authentication) {
        if (authentication == null || !authentication.isAuthenticated()
                || authentication.getAuthorities().stream()
                .noneMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()))) {
            throw new org.springframework.security.access.AccessDeniedException(
                    "Administrator access required.");
        }
        return authentication.getName();
    }

    private Employee requireEmployee(String employeeId) {
        if (employeeId == null || employeeId.isBlank()) {
            throw new IllegalArgumentException("Employee ID is required.");
        }

        Employee employee = employeeRepository.findByEmployeeId(employeeId.trim())
                .filter(Employee::isActive)
                .orElseThrow(() -> new IllegalArgumentException(
                        "Active employee not found."));

        return employeeRepository.findByIdForUpdate(employee.getId())
                .filter(Employee::isActive)
                .orElseThrow(() -> new IllegalArgumentException(
                        "Employee is no longer active."));
    }

    private void validateAmounts(ManualPayslipRequest request) {
        BigDecimal[] amounts = {
                request.basicSalary(), request.hra(), request.conveyance(),
                request.medicalAllowance(), request.specialAllowance(),
                request.otherEarnings(), request.providentFund(), request.esi(),
                request.professionalTax(), request.tds(), request.otherDeductions()
        };

        for (BigDecimal amount : amounts) {
            if (amount == null || amount.signum() < 0
                    || amount.compareTo(MAX_AMOUNT) > 0
                    || amount.scale() > 2) {
                throw new IllegalArgumentException(
                        "All salary amounts must be between 0 and 9999999999.99 with at most two decimal places.");
            }
        }
    }

    private BigDecimal total(BigDecimal... amounts) {
        BigDecimal result = BigDecimal.ZERO;
        for (BigDecimal amount : amounts) {
            result = result.add(amount);
        }
        if (result.compareTo(MAX_AMOUNT) > 0) {
            throw new IllegalArgumentException(
                    "A calculated salary total exceeds the permitted maximum.");
        }
        return result.setScale(2, java.math.RoundingMode.HALF_UP);
    }

    private void applyRequest(ManualPayslip payslip, ManualPayslipRequest request) {
        validateAmounts(request);

        payslip.setSalaryMonth(request.salaryMonth());
        payslip.setSalaryYear(request.salaryYear());

        payslip.setBasicSalary(request.basicSalary());
        payslip.setHra(request.hra());
        payslip.setConveyance(request.conveyance());
        payslip.setMedicalAllowance(request.medicalAllowance());
        payslip.setSpecialAllowance(request.specialAllowance());
        payslip.setOtherEarnings(request.otherEarnings());

        payslip.setProvidentFund(request.providentFund());
        payslip.setEsi(request.esi());
        payslip.setProfessionalTax(request.professionalTax());
        payslip.setTds(request.tds());
        payslip.setOtherDeductions(request.otherDeductions());

        BigDecimal gross = total(
                request.basicSalary(), request.hra(), request.conveyance(),
                request.medicalAllowance(), request.specialAllowance(),
                request.otherEarnings());

        BigDecimal deductions = total(
                request.providentFund(), request.esi(),
                request.professionalTax(), request.tds(),
                request.otherDeductions());

        payslip.setGrossSalary(gross);
        payslip.setTotalDeductions(deductions);
        payslip.setNetSalary(gross.subtract(deductions).setScale(
                2, java.math.RoundingMode.HALF_UP));

        payslip.setAdminRemarks(request.adminRemarks());
    }

    private void snapshotEmployee(Employee employee, ManualPayslip payslip) {
        payslip.setEmployeeDatabaseIdSnapshot(employee.getId());
        payslip.setEmployeeIdSnapshot(employee.getEmployeeId());
        payslip.setEmployeeNameSnapshot(employee.getName());
        payslip.setEmployeeDepartmentSnapshot(employee.getDepartment());
        payslip.setEmployeeDesignationSnapshot(employee.getDesignation());

        if (employee.getJoiningDate() != null) {
            payslip.setJoiningDateSnapshot(employee.getJoiningDate().toLocalDate());
        }
    }

    private void validateStructureReference(
            String employeeId, Long structureId) {
        if (structureId == null) {
            return;
        }

        SalaryStructure structure = structureRepository.findById(structureId)
                .orElseThrow(() -> new IllegalArgumentException(
                        "Referenced salary structure not found."));

        if (!employeeId.equals(structure.getEmployeeIdSnapshot())) {
            throw new IllegalArgumentException(
                    "Salary structure does not belong to this employee.");
        }
    }

    private ManualPayslip newDraft(
            Employee employee,
            ManualPayslipRequest request,
            String admin,
            ManualPayslip original) {

        validateStructureReference(employee.getEmployeeId(), request.salaryStructureId());

        ManualPayslip payslip = new ManualPayslip();
        snapshotEmployee(employee, payslip);

        payslip.setSalaryStructureIdSnapshot(request.salaryStructureId());
        payslip.setStatus("DRAFT");
        payslip.setCreatedBy(admin);
        payslip.setUpdatedBy(admin);

        if (original != null) {
            payslip.setCorrectsPayslipIdSnapshot(original.getId());
            payslip.setVersion(original.getVersion() + 1);
        } else {
            payslip.setVersion(1);
        }

        applyRequest(payslip, request);
        payslip.setPayslipNumber("PS-" + UUID.randomUUID()
                .toString().replace("-", "").substring(0, 16).toUpperCase());

        return payslip;
    }

    @Transactional
    public ManualPayslip createDraft(
            Authentication authentication,
            String employeeId,
            ManualPayslipRequest request) {

        String admin = requireAdmin(authentication);
        Employee employee = requireEmployee(employeeId);

        boolean duplicate = payslipRepository
                .existsByEmployeeIdSnapshotAndSalaryYearAndSalaryMonthAndStatusNot(
                        employeeId, request.salaryYear(), request.salaryMonth(), "VOID");

        if (duplicate) {
            throw new IllegalArgumentException(
                    "A payslip already exists for this employee and month. Use the correction process if needed.");
        }

        ManualPayslip draft = newDraft(employee, request, admin, null);

        int nextVersion = payslipRepository
                .findTopByEmployeeIdSnapshotAndSalaryYearAndSalaryMonthOrderByVersionDesc(
                        employeeId, request.salaryYear(), request.salaryMonth())
                .map(existing -> existing.getVersion() + 1)
                .orElse(1);

        draft.setVersion(nextVersion);
        return payslipRepository.save(draft);
    }

    @Transactional
    public ManualPayslip updateDraft(
            Authentication authentication,
            Long payslipId,
            ManualPayslipRequest request) {

        String admin = requireAdmin(authentication);
        ManualPayslip payslip = payslipRepository.findById(payslipId)
                .orElseThrow(() -> new IllegalArgumentException("Payslip not found."));

        if (!"DRAFT".equals(payslip.getStatus())) {
            throw new IllegalArgumentException(
                    "Only draft payslips can be edited.");
        }

        validateStructureReference(
                payslip.getEmployeeIdSnapshot(), request.salaryStructureId());

        if (payslip.getCorrectsPayslipIdSnapshot() != null) {
            ManualPayslip original = payslipRepository
                    .findById(payslip.getCorrectsPayslipIdSnapshot())
                    .orElseThrow(() -> new IllegalArgumentException(
                            "Original payslip for correction was not found."));

            if (!original.getSalaryYear().equals(request.salaryYear())
                    || !original.getSalaryMonth().equals(request.salaryMonth())) {
                throw new IllegalArgumentException(
                        "A correction must retain the original salary month and year.");
            }
        }

        boolean periodChanged =
                !payslip.getSalaryYear().equals(request.salaryYear())
                || !payslip.getSalaryMonth().equals(request.salaryMonth());

        if (periodChanged) {
            boolean duplicate = payslipRepository
                    .existsByEmployeeIdSnapshotAndSalaryYearAndSalaryMonthAndStatusNotAndIdNot(
                            payslip.getEmployeeIdSnapshot(),
                            request.salaryYear(), request.salaryMonth(),
                            "VOID", payslipId);

            if (duplicate) {
                throw new IllegalArgumentException(
                        "Another non-void payslip already exists for this employee and month.");
            }
        }

        applyRequest(payslip, request);
        payslip.setSalaryStructureIdSnapshot(request.salaryStructureId());
        payslip.setUpdatedBy(admin);

        return payslipRepository.save(payslip);
    }

    @Transactional
    public ManualPayslip createCorrectionDraft(
            Authentication authentication,
            Long originalPayslipId,
            ManualPayslipRequest request) {

        String admin = requireAdmin(authentication);

        ManualPayslip initial = payslipRepository.findById(originalPayslipId)
                .orElseThrow(() -> new IllegalArgumentException(
                        "Original payslip not found."));

        // Serialize correction creation for this employee.
        Employee employee = requireEmployee(initial.getEmployeeIdSnapshot());

        // Reload after acquiring the employee lock.
        ManualPayslip original = payslipRepository.findById(originalPayslipId)
                .orElseThrow(() -> new IllegalArgumentException(
                        "Original payslip not found."));

        if (!"ISSUED".equals(original.getStatus())) {
            throw new IllegalArgumentException(
                    "Only an issued payslip can be corrected.");
        }

        if (!original.getSalaryMonth().equals(request.salaryMonth())
                || !original.getSalaryYear().equals(request.salaryYear())) {
            throw new IllegalArgumentException(
                    "A correction must retain the original salary month and year.");
        }

        if (original.getCorrectedByPayslipIdSnapshot() != null) {
            throw new IllegalArgumentException(
                    "This payslip has already been corrected.");
        }

        boolean pendingCorrection = payslipRepository
                .findByCorrectsPayslipIdSnapshotOrderByVersionDesc(originalPayslipId)
                .stream()
                .anyMatch(p -> "DRAFT".equals(p.getStatus()));

        if (pendingCorrection) {
            throw new IllegalArgumentException(
                    "A correction draft already exists for this payslip.");
        }

        ManualPayslip correction = newDraft(employee, request, admin, original);
        int nextVersion = payslipRepository
                .findTopByEmployeeIdSnapshotAndSalaryYearAndSalaryMonthOrderByVersionDesc(
                        original.getEmployeeIdSnapshot(),
                        original.getSalaryYear(), original.getSalaryMonth())
                .map(existing -> existing.getVersion() + 1)
                .orElse(original.getVersion() + 1);

        correction.setVersion(nextVersion);
        return payslipRepository.save(correction);
    }

    @Transactional
    public ManualPayslip issue(
            Authentication authentication, Long payslipId) {

        String admin = requireAdmin(authentication);
        ManualPayslip payslip = payslipRepository.findByIdForUpdate(payslipId)
                .orElseThrow(() -> new IllegalArgumentException("Payslip not found."));

        if (!"DRAFT".equals(payslip.getStatus())) {
            throw new IllegalArgumentException(
                    "Only a draft payslip can be issued.");
        }

        // Validate a correction's original before generating any PDF.
        ManualPayslip original = null;
        Long originalId = payslip.getCorrectsPayslipIdSnapshot();

        if (originalId != null) {
            original = payslipRepository.findByIdForUpdate(originalId)
                    .orElseThrow(() -> new IllegalArgumentException(
                            "Original payslip for correction was not found."));

            if (!"ISSUED".equals(original.getStatus())
                    || original.getCorrectedByPayslipIdSnapshot() != null) {
                throw new IllegalArgumentException(
                        "Original payslip is no longer eligible for correction.");
            }
        }

        payslip.setStatus("ISSUED");
        payslip.setIssueDate(LocalDate.now(INDIA));
        payslip.setIssuedAt(LocalDateTime.now(INDIA));
        payslip.setIssuedBy(admin);
        payslip.setUpdatedBy(admin);

        try {
            String pdfFilename = pdfService.generate(payslip);
            pdfService.deleteIfTransactionRollsBack(pdfFilename);
            payslip.setPdfFileName(pdfFilename);
            payslip.setPdfGeneratedAt(LocalDateTime.now(INDIA));
        } catch (IOException ex) {
            throw new IllegalStateException(
                    "Payslip PDF could not be generated. The payslip was not issued.", ex);
        }

        ManualPayslip saved = payslipRepository.save(payslip);

        if (original != null) {
            original.setStatus("VOID");
            original.setVoidReason(
                    "Replaced by corrected payslip " + saved.getPayslipNumber());
            original.setVoidedAt(LocalDateTime.now(INDIA));
            original.setVoidedBy(admin);
            original.setCorrectedByPayslipIdSnapshot(saved.getId());
            original.setUpdatedBy(admin);
            payslipRepository.save(original);

            notificationService.notifyPayslipVoided(
                    original.getEmployeeIdSnapshot(), original.getId());
            notificationService.notifyPayslipIssued(
                    saved.getEmployeeIdSnapshot(), saved.getId(), true);
        } else {
            notificationService.notifyPayslipIssued(
                    saved.getEmployeeIdSnapshot(), saved.getId(), false);
        }

        return saved;
    }

    @Transactional
    public ManualPayslip voidPayslip(
            Authentication authentication,
            Long payslipId,
            String reason) {

        String admin = requireAdmin(authentication);

        if (reason == null || reason.isBlank() || reason.trim().length() > 1000) {
            throw new IllegalArgumentException(
                    "A void reason is required and must not exceed 1000 characters.");
        }

        ManualPayslip payslip = payslipRepository.findByIdForUpdate(payslipId)
                .orElseThrow(() -> new IllegalArgumentException("Payslip not found."));

        if (!"ISSUED".equals(payslip.getStatus())) {
            throw new IllegalArgumentException(
                    "Only an issued payslip can be voided.");
        }

        if (payslip.getCorrectedByPayslipIdSnapshot() != null) {
            throw new IllegalArgumentException(
                    "This payslip has already been replaced by a correction.");
        }

        payslip.setStatus("VOID");
        payslip.setVoidReason(reason.trim());
        payslip.setVoidedAt(LocalDateTime.now(INDIA));
        payslip.setVoidedBy(admin);
        payslip.setUpdatedBy(admin);

        ManualPayslip saved = payslipRepository.save(payslip);
        notificationService.notifyPayslipVoided(
                saved.getEmployeeIdSnapshot(), saved.getId());

        return saved;
    }

    @Transactional(readOnly = true)
    public List<ManualPayslip> getEmployeePayslips(String employeeId) {
        return payslipRepository
                .findByEmployeeIdSnapshotAndStatusOrderBySalaryYearDescSalaryMonthDesc(
                        employeeId, "ISSUED");
    }

    @Transactional(readOnly = true)
    public List<ManualPayslip> getEmployeePayslipHistory(String employeeId) {
        return payslipRepository
                .findByEmployeeIdSnapshotOrderBySalaryYearDescSalaryMonthDescVersionDesc(
                        employeeId);
    }

    @Transactional(readOnly = true)
    public List<ManualPayslip> getMonthlyPayslips(Integer year, Integer month) {
        return payslipRepository
                .findBySalaryYearAndSalaryMonthOrderByEmployeeNameSnapshotAsc(year, month);
    }

    @Transactional(readOnly = true)
    public ManualPayslip getPayslip(Long payslipId) {
        return payslipRepository.findById(payslipId)
                .orElseThrow(() -> new IllegalArgumentException("Payslip not found."));
    }
}
