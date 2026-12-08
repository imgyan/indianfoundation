package com.attendance.repository;

import com.attendance.entity.EmployeePhotoSubmission;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface EmployeePhotoSubmissionRepository
        extends JpaRepository<EmployeePhotoSubmission, Long> {

    List<EmployeePhotoSubmission> findByEmployee_IdOrderByUploadedAtDesc(Long employeeId);

    List<EmployeePhotoSubmission> findByStatusOrderByUploadedAtAsc(String status);

    Optional<EmployeePhotoSubmission> findByIdAndEmployee_Id(Long id, Long employeeId);
}
