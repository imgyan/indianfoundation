package com.attendance.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import com.attendance.entity.LeaveSalaryPolicy;

public interface LeaveSalaryPolicyRepository
        extends JpaRepository<LeaveSalaryPolicy, Long> {

    Optional<LeaveSalaryPolicy> findByLeaveType(String leaveType);

    List<LeaveSalaryPolicy> findAllByOrderByLeaveTypeAsc();
}
