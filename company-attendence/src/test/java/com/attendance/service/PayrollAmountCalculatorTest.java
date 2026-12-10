package com.attendance.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.attendance.entity.SalaryCalculationMethod;

class PayrollAmountCalculatorTest {

    private PayrollAmountCalculator calculator;

    @BeforeEach
    void setUp() {
        calculator = new PayrollAmountCalculator();
    }

    private BigDecimal amount(String value) {
        return new BigDecimal(value);
    }

    private PayrollAmountCalculator.SegmentInput input(
            SalaryCalculationMethod method,
            String basic,
            String earnings,
            String deductions,
            String scheduledDays,
            String employmentDays,
            String payableDays,
            String unpaidLeaveDays) {

        return new PayrollAmountCalculator.SegmentInput(
                method,
                amount(basic),
                amount(earnings),
                amount(deductions),
                amount(scheduledDays),
                amount(employmentDays),
                amount(payableDays),
                amount(unpaidLeaveDays));
    }

    @Test
    void fixedMonthlyIgnoresOrdinaryAbsencesButDeductsUnpaidLeave() {
        var result = calculator.calculate(input(
                SalaryCalculationMethod.FIXED_MONTHLY,
                "20000", "5000", "1800",
                "25", "25", "15", "2"));

        assertEquals(amount("20000.00"), result.basic());
        assertEquals(amount("5000.00"), result.earnings());
        assertEquals(amount("25000.00"), result.gross());
        assertEquals(amount("1800.00"), result.deductions());
        assertEquals(amount("2000.00"), result.unpaidLeaveDeduction());
        assertEquals(amount("21200.00"), result.net());
    }

    @Test
    void fixedMonthlyProratesForMidMonthJoiningAndLeaving() {
        var result = calculator.calculate(input(
                SalaryCalculationMethod.FIXED_MONTHLY,
                "20000", "5000", "1800",
                "25", "10", "5", "1"));

        assertEquals(amount("8000.00"), result.basic());
        assertEquals(amount("2000.00"), result.earnings());
        assertEquals(amount("10000.00"), result.gross());
        assertEquals(amount("720.00"), result.deductions());
        assertEquals(amount("1000.00"), result.unpaidLeaveDeduction());
        assertEquals(amount("8280.00"), result.net());
    }

    @Test
    void monthlyProrationProratesEarningsAndDeductionsByPayableDays() {
        var result = calculator.calculate(input(
                SalaryCalculationMethod.MONTHLY_PRORATION,
                "20000", "5000", "1800",
                "25", "25", "20", "2"));

        assertEquals(amount("16000.00"), result.basic());
        assertEquals(amount("4000.00"), result.earnings());
        assertEquals(amount("20000.00"), result.gross());
        assertEquals(amount("1440.00"), result.deductions());
        assertEquals(amount("0.00"), result.unpaidLeaveDeduction());
        assertEquals(amount("18560.00"), result.net());
    }

    @Test
    void attendanceBasedUsesAttendanceWeightedPayableDays() {
        var result = calculator.calculate(input(
                SalaryCalculationMethod.ATTENDANCE_BASED,
                "20000", "5000", "1800",
                "25", "25", "18.5", "0"));

        assertEquals(amount("14800.00"), result.basic());
        assertEquals(amount("3700.00"), result.earnings());
        assertEquals(amount("18500.00"), result.gross());
        assertEquals(amount("1332.00"), result.deductions());
        assertEquals(amount("17168.00"), result.net());
    }

    @Test
    void dailyWageMultipliesDailyAmountsByPayableDays() {
        var result = calculator.calculate(input(
                SalaryCalculationMethod.DAILY_WAGE,
                "800", "100", "50",
                "25", "25", "20", "5"));

        assertEquals(amount("16000.00"), result.basic());
        assertEquals(amount("2000.00"), result.earnings());
        assertEquals(amount("18000.00"), result.gross());
        assertEquals(amount("1000.00"), result.deductions());
        assertEquals(amount("0.00"), result.unpaidLeaveDeduction());
        assertEquals(amount("17000.00"), result.net());
    }

    @Test
    void rejectsPayableDaysGreaterThanEmploymentDays() {
        var invalid = input(
                SalaryCalculationMethod.MONTHLY_PRORATION,
                "20000", "5000", "1800",
                "25", "10", "11", "0");

        assertThrows(
                IllegalArgumentException.class,
                () -> calculator.calculate(invalid));
    }

    @Test
    void rejectsZeroScheduledWorkingDays() {
        var invalid = input(
                SalaryCalculationMethod.MONTHLY_PRORATION,
                "20000", "5000", "1800",
                "0", "0", "0", "0");

        assertThrows(
                IllegalArgumentException.class,
                () -> calculator.calculate(invalid));
    }
}
