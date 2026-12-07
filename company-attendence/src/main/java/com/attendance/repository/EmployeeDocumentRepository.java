package com.attendance.repository;

import com.attendance.entity.EmployeeDocument;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface EmployeeDocumentRepository
        extends JpaRepository<EmployeeDocument, Long> {

    List<EmployeeDocument> findByEmployee_IdOrderByUploadedAtDesc(Long employeeId);

    Optional<EmployeeDocument> findByIdAndEmployee_Id(Long id, Long employeeId);

    List<EmployeeDocument> findAllByOrderByUploadedAtDesc();
}
