package com.attendance.repository;

import com.attendance.entity.SalaryRevision;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;

public interface SalaryRevisionRepository
        extends JpaRepository<SalaryRevision, Long> {

    List<SalaryRevision> findBySalaryStructure_IdOrderByEffectiveFromDesc(
            Long salaryStructureId
    );

    boolean existsBySalaryStructure_IdAndRevisionNumber(
            Long salaryStructureId,
            Integer revisionNumber
    );

    @Query("""
        SELECT r
        FROM SalaryRevision r
        WHERE r.salaryStructure.id = :structureId
          AND r.effectiveFrom <= :effectiveDate
          AND (r.effectiveTo IS NULL OR r.effectiveTo >= :effectiveDate)
        ORDER BY r.effectiveFrom DESC
        """)
    List<SalaryRevision> findEffectiveRevisions(
            @Param("structureId") Long structureId,
            @Param("effectiveDate") LocalDate effectiveDate
    );
}
