package com.attendance.repository;

import com.attendance.entity.WorkTask;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface WorkTaskRepository extends JpaRepository<WorkTask, Long> {
    List<WorkTask> findAllByOrderByCreatedAtDesc();
}
