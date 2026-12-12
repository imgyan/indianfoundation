package com.attendance.service;

import com.attendance.entity.SalaryRevision;
import com.attendance.entity.SalaryStructure;
import com.attendance.repository.SalaryRevisionRepository;
import com.attendance.repository.SalaryStructureRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

@Service
public class SalaryCsvExportService {

    private final SalaryStructureRepository structureRepository;
    private final SalaryRevisionRepository revisionRepository;

    public SalaryCsvExportService(
            SalaryStructureRepository structureRepository,
            SalaryRevisionRepository revisionRepository) {
        this.structureRepository = structureRepository;
        this.revisionRepository = revisionRepository;
    }

    @Transactional(readOnly = true)
    public byte[] exportStructures() {
        List<String> headers = List.of(
                "Structure ID", "Employee Database ID Snapshot",
                "Employee ID", "Employee Name", "Department", "Designation",
                "Basic Salary", "HRA", "Conveyance", "Medical Allowance",
                "Special Allowance", "Other Earnings", "Provident Fund",
                "ESI", "Professional Tax", "TDS", "Other Deductions",
                "Effective From", "Active", "Scheduled", "Admin Remarks",
                "Created By", "Updated By", "Created At", "Updated At"
        );

        List<List<Object>> rows = new ArrayList<>();

        for (SalaryStructure s : structureRepository.findAll()) {
            rows.add(List.of(
                    value(s.getId()), value(s.getEmployeeDatabaseIdSnapshot()),
                    value(s.getEmployeeIdSnapshot()), value(s.getEmployeeNameSnapshot()),
                    value(s.getEmployeeDepartmentSnapshot()),
                    value(s.getEmployeeDesignationSnapshot()),
                    value(s.getBasicSalary()), value(s.getHra()),
                    value(s.getConveyance()), value(s.getMedicalAllowance()),
                    value(s.getSpecialAllowance()), value(s.getOtherEarnings()),
                    value(s.getProvidentFund()), value(s.getEsi()),
                    value(s.getProfessionalTax()), value(s.getTds()),
                    value(s.getOtherDeductions()), value(s.getEffectiveFrom()),
                    s.isActive(), s.isScheduled(), value(s.getAdminRemarks()),
                    value(s.getCreatedBy()), value(s.getUpdatedBy()),
                    value(s.getCreatedAt()), value(s.getUpdatedAt())
            ));
        }

        return csv(headers, rows);
    }

    @Transactional(readOnly = true)
    public byte[] exportRevisions() {
        List<String> headers = new ArrayList<>(List.of(
                "Revision ID", "Salary Structure ID Snapshot",
                "Employee Database ID Snapshot", "Employee ID",
                "Employee Name", "Department"
        ));

        List<String> components = List.of(
                "Basic Salary", "HRA", "Conveyance", "Medical Allowance",
                "Special Allowance", "Other Earnings", "Provident Fund",
                "ESI", "Professional Tax", "TDS", "Other Deductions"
        );

        for (String component : components) {
            headers.add("Previous " + component);
        }
        for (String component : components) {
            headers.add("Revised " + component);
        }

        headers.addAll(List.of(
                "Effective From", "Reason", "Changed By", "Created At"
        ));

        List<List<Object>> rows = new ArrayList<>();

        for (SalaryRevision r : revisionRepository.findAll()) {
            rows.add(List.of(
                    value(r.getId()), value(r.getSalaryStructureIdSnapshot()),
                    value(r.getEmployeeDatabaseIdSnapshot()),
                    value(r.getEmployeeIdSnapshot()),
                    value(r.getEmployeeNameSnapshot()),
                    value(r.getEmployeeDepartmentSnapshot()),

                    value(r.getPreviousBasicSalary()), value(r.getPreviousHra()),
                    value(r.getPreviousConveyance()),
                    value(r.getPreviousMedicalAllowance()),
                    value(r.getPreviousSpecialAllowance()),
                    value(r.getPreviousOtherEarnings()),
                    value(r.getPreviousProvidentFund()), value(r.getPreviousEsi()),
                    value(r.getPreviousProfessionalTax()), value(r.getPreviousTds()),
                    value(r.getPreviousOtherDeductions()),

                    value(r.getRevisedBasicSalary()), value(r.getRevisedHra()),
                    value(r.getRevisedConveyance()),
                    value(r.getRevisedMedicalAllowance()),
                    value(r.getRevisedSpecialAllowance()),
                    value(r.getRevisedOtherEarnings()),
                    value(r.getRevisedProvidentFund()), value(r.getRevisedEsi()),
                    value(r.getRevisedProfessionalTax()), value(r.getRevisedTds()),
                    value(r.getRevisedOtherDeductions()),

                    value(r.getEffectiveFrom()), value(r.getReason()),
                    value(r.getChangedBy()), value(r.getCreatedAt())
            ));
        }

        return csv(headers, rows);
    }

    private Object value(Object value) {
        return value == null ? "" : value;
    }

    private byte[] csv(List<String> headers, List<List<Object>> rows) {
        StringBuilder output = new StringBuilder();

        appendRow(output, headers);
        for (List<Object> row : rows) {
            appendRow(output, row);
        }

        // UTF-8 BOM improves compatibility with spreadsheet applications.
        return ("\uFEFF" + output).getBytes(StandardCharsets.UTF_8);
    }

    private void appendRow(StringBuilder output, List<?> values) {
        for (int i = 0; i < values.size(); i++) {
            if (i > 0) {
                output.append(',');
            }

            Object value = values.get(i);
            String text = value == null ? "" : value.toString();

            // Prevent spreadsheet formula execution in textual fields.
            if (value instanceof String
                    && !text.isEmpty()
                    && "=+-@\t\r".indexOf(text.charAt(0)) >= 0) {
                text = "'" + text;
            }

            output.append('"')
                    .append(text.replace("\"", "\"\""))
                    .append('"');
        }

        output.append("\r\n");
    }
}
