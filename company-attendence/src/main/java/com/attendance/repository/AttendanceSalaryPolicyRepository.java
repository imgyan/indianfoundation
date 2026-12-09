package com.attendance.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import com.attendance.entity.AttendanceSalaryPolicy;

public interface AttendanceSalaryPolicyRepository
        extends JpaRepository<AttendanceSalaryPolicy, Long> {
}
