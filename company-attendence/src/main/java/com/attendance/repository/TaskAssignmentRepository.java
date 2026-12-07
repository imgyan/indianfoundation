package com.attendance.repository;

import com.attendance.entity.TaskAssignment;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface TaskAssignmentRepository extends JpaRepository<TaskAssignment, Long> {
    List<TaskAssignment> findByTask_IdOrderByAssignedAtAsc(Long taskId);
    List<TaskAssignment> findByEmployee_IdOrderByAssignedAtDesc(Long employeeId);
    List<TaskAssignment> findByEmployee_Id(Long employeeId);
    Optional<TaskAssignment> findByIdAndEmployee_Id(Long assignmentId, Long employeeId);
}
