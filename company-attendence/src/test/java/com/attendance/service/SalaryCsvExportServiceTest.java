package com.attendance.service;

import com.attendance.entity.SalaryRevision;
import com.attendance.entity.SalaryStructure;
import com.attendance.repository.SalaryRevisionRepository;
import com.attendance.repository.SalaryStructureRepository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class SalaryCsvExportServiceTest {

    private SalaryStructureRepository structureRepository;
    private SalaryRevisionRepository revisionRepository;
    private SalaryCsvExportService service;

    @BeforeEach
    void setUp() {
        structureRepository = mock(SalaryStructureRepository.class);
        revisionRepository = mock(SalaryRevisionRepository.class);
        service = new SalaryCsvExportService(
                structureRepository, revisionRepository);
    }

    @Test
    void exportsSalaryStructuresWithSnapshotsAndSafeText() {
        SalaryStructure structure = mock(SalaryStructure.class);

        when(structure.getId()).thenReturn(10L);
        when(structure.getEmployeeIdSnapshot()).thenReturn("EMP001");
        when(structure.getEmployeeNameSnapshot()).thenReturn("=2+2");
        when(structure.getEmployeeDepartmentSnapshot())
                .thenReturn("Research, Development");
        when(structure.getBasicSalary()).thenReturn(new BigDecimal("25000.00"));
        when(structure.getAdminRemarks()).thenReturn("Approved");

        when(structureRepository.findAll()).thenReturn(List.of(structure));

        String csv = new String(
                service.exportStructures(), StandardCharsets.UTF_8);

        assertTrue(csv.startsWith("\uFEFF"));
        assertTrue(csv.contains("\"Structure ID\""));
        assertTrue(csv.contains("\"EMP001\""));
        assertTrue(csv.contains("\"'=2+2\""));
        assertTrue(csv.contains("\"Research, Development\""));
        assertTrue(csv.contains("\"25000.00\""));
        assertTrue(csv.contains("\"Approved\""));
    }

    @Test
    void exportsRevisionHistoryWithPreviousAndRevisedValues() {
        SalaryRevision revision = mock(SalaryRevision.class);

        when(revision.getId()).thenReturn(20L);
        when(revision.getEmployeeIdSnapshot()).thenReturn("EMP002");
        when(revision.getEmployeeNameSnapshot()).thenReturn("Employee Two");
        when(revision.getPreviousBasicSalary())
                .thenReturn(new BigDecimal("20000.00"));
        when(revision.getRevisedBasicSalary())
                .thenReturn(new BigDecimal("25000.00"));
        when(revision.getReason()).thenReturn("Annual, approved");
        when(revision.getChangedBy()).thenReturn("admin");

        when(revisionRepository.findAll()).thenReturn(List.of(revision));

        String csv = new String(
                service.exportRevisions(), StandardCharsets.UTF_8);

        assertTrue(csv.startsWith("\uFEFF"));
        assertTrue(csv.contains("\"Previous Basic Salary\""));
        assertTrue(csv.contains("\"Revised Basic Salary\""));
        assertTrue(csv.contains("\"20000.00\""));
        assertTrue(csv.contains("\"25000.00\""));
        assertTrue(csv.contains("\"Annual, approved\""));
        assertTrue(csv.contains("\"admin\""));
    }

    @Test
    void exportsHeadersWhenThereAreNoRecords() {
        when(structureRepository.findAll()).thenReturn(List.of());
        when(revisionRepository.findAll()).thenReturn(List.of());

        String structures = new String(
                service.exportStructures(), StandardCharsets.UTF_8);
        String revisions = new String(
                service.exportRevisions(), StandardCharsets.UTF_8);

        assertTrue(structures.contains("\"Basic Salary\""));
        assertTrue(revisions.contains("\"Previous Basic Salary\""));
        assertTrue(revisions.contains("\"Revised Basic Salary\""));
        assertFalse(structures.contains("\"EMP001\""));
        assertFalse(revisions.contains("\"EMP001\""));
    }
}
