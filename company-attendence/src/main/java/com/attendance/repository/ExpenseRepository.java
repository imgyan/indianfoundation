package com.attendance.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.attendance.entity.Expense;

public interface ExpenseRepository extends JpaRepository<Expense, Long> {

    @Query("select e from Expense e where e.employee.id = :employeeId order by e.submittedAt desc")
    List<Expense> findByEmployeeIdOrderBySubmittedAtDesc(@Param("employeeId") Long employeeId);

    List<Expense> findAllByOrderBySubmittedAtDesc();

    List<Expense> findByStatusOrderBySubmittedAtDesc(String status);
    
   
    @Query("select e from Expense e where e.id = :id and e.employee.id = :employeeId")
    Optional<Expense> findByIdAndEmployeeId(@Param("id") Long id, @Param("employeeId") Long employeeId);

    @Query("select case when count(e) > 0 then true else false end from Expense e where e.id = :id and e.employee.id = :employeeId")
    boolean existsByIdAndEmployeeId(@Param("id") Long id, @Param("employeeId") Long employeeId);
    
    
    
}

