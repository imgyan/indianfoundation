package com.attendance.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.attendance.entity.LeaveRequest;

public interface LeaveRequestRepository
        extends JpaRepository<LeaveRequest, Long> {

    @Query("select l from LeaveRequest l where l.employee.id = :employeeId order by l.appliedAt desc")
    List<LeaveRequest> findByEmployeeIdOrderByAppliedAtDesc(@Param("employeeId") Long employeeId);

    List<LeaveRequest> findAllByOrderByAppliedAtDesc();

    List<LeaveRequest> findByStatusOrderByAppliedAtDesc(
        String status
    );

    @Query("select case when count(l) > 0 then true else false end from LeaveRequest l where l.employee.id = :employeeId and l.status = :status and l.startDate <= :endDate and l.endDate >= :startDate")
    boolean existsByEmployeeIdAndStatusAndStartDateLessThanEqualAndEndDateGreaterThanEqual(
        @Param("employeeId") Long employeeId,
        @Param("status") String status,
        @Param("endDate") java.time.LocalDate endDate,
        @Param("startDate") java.time.LocalDate startDate
    );

    @Query("""
        select l from LeaveRequest l
        where l.employee.id = :employeeId
          and upper(l.status) = 'APPROVED'
          and l.startDate <= :endDate
          and l.endDate >= :startDate
        order by l.startDate asc
        """)
    List<LeaveRequest> findApprovedOverlappingPeriod(
        @Param("employeeId") Long employeeId,
        @Param("startDate") java.time.LocalDate startDate,
        @Param("endDate") java.time.LocalDate endDate
    );
}
