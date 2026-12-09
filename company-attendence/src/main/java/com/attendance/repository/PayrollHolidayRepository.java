package com.attendance.repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import com.attendance.entity.PayrollHoliday;

public interface PayrollHolidayRepository
        extends JpaRepository<PayrollHoliday, Long> {

    List<PayrollHoliday> findByHolidayDateBetweenAndActiveTrueOrderByHolidayDateAsc(
            LocalDate from, LocalDate to);

    List<PayrollHoliday> findAllByOrderByHolidayDateAsc();

    Optional<PayrollHoliday> findByHolidayDate(LocalDate date);

    boolean existsByHolidayDate(LocalDate date);
}
