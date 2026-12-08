package com.attendance.repository;

import com.attendance.entity.EmployeeFilePermissionRequest;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface EmployeeFilePermissionRequestRepository
        extends JpaRepository<EmployeeFilePermissionRequest, Long> {

    List<EmployeeFilePermissionRequest> findByEmployee_IdOrderByRequestedAtDesc(Long employeeId);

    Optional<EmployeeFilePermissionRequest>
        findFirstByEmployee_IdAndFileTypeAndDocumentCategoryOrderByRequestedAtDesc(
                Long employeeId, String fileType, String documentCategory);

    List<EmployeeFilePermissionRequest> findByStatusOrderByRequestedAtAsc(String status);

    Optional<EmployeeFilePermissionRequest> findByIdAndEmployee_Id(Long id, Long employeeId);
}
