package com.attendance.repository;

import com.attendance.entity.EmployeeDocumentRequirement;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface EmployeeDocumentRequirementRepository
        extends JpaRepository<EmployeeDocumentRequirement, Long> {

    List<EmployeeDocumentRequirement> findByActiveTrueOrderByIdAsc();

    Optional<EmployeeDocumentRequirement> findByCategoryKey(String categoryKey);

    boolean existsByCategoryKey(String categoryKey);
}
