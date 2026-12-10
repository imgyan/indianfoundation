package com.attendance.service;

import java.math.BigDecimal;
import java.math.RoundingMode;

import org.springframework.stereotype.Component;

import com.attendance.entity.SalaryCalculationMethod;

@Component
public class PayrollAmountCalculator {

    private static final BigDecimal ZERO = BigDecimal.ZERO;
    private static final BigDecimal ONE = BigDecimal.ONE;
    private static final int MONEY_SCALE = 2;

    public record SegmentInput(
            SalaryCalculationMethod method,
            BigDecimal basic,
            BigDecimal earnings,
            BigDecimal deductions,
            BigDecimal scheduledDaysInMonth,
            BigDecimal employmentScheduledDays,
            BigDecimal payableDays,
            BigDecimal unpaidLeaveDays) {
    }

    public record SegmentResult(
            BigDecimal basic,
            BigDecimal earnings,
            BigDecimal gross,
            BigDecimal deductions,
            BigDecimal unpaidLeaveDeduction,
            BigDecimal net) {
    }

    public SegmentResult calculate(SegmentInput input) {
        validate(input);

        BigDecimal basic = money(input.basic());
        BigDecimal earnings = money(input.earnings());
        BigDecimal deductions = money(input.deductions());

        BigDecimal gross = basic.add(earnings);
        BigDecimal basicResult;
        BigDecimal earningsResult;
        BigDecimal grossResult;
        BigDecimal deductionResult;
        BigDecimal unpaidLeaveDeduction = ZERO;

        switch (input.method()) {
            case FIXED_MONTHLY -> {
                BigDecimal employmentRatio = ratio(
                        input.employmentScheduledDays(),
                        input.scheduledDaysInMonth());

                basicResult = basic.multiply(employmentRatio);
                earningsResult = earnings.multiply(employmentRatio);
                grossResult = gross.multiply(employmentRatio);
                deductionResult = deductions.multiply(employmentRatio);

                unpaidLeaveDeduction = gross
                        .multiply(input.unpaidLeaveDays())
                        .divide(input.scheduledDaysInMonth(), 8,
                                RoundingMode.HALF_UP);
            }

            case MONTHLY_PRORATION, ATTENDANCE_BASED -> {
                BigDecimal payableRatio = ratio(
                        input.payableDays(),
                        input.scheduledDaysInMonth());

                basicResult = basic.multiply(payableRatio);
                earningsResult = earnings.multiply(payableRatio);
                grossResult = gross.multiply(payableRatio);
                deductionResult = deductions.multiply(payableRatio);
            }

            case DAILY_WAGE -> {
                basicResult = basic.multiply(input.payableDays());
                earningsResult = earnings.multiply(input.payableDays());
                grossResult = gross.multiply(input.payableDays());
                deductionResult = deductions.multiply(input.payableDays());
            }

            default -> throw new IllegalArgumentException(
                    "Unsupported salary calculation method.");
        }

        basicResult = money(basicResult);
        earningsResult = money(earningsResult);
        grossResult = money(grossResult);
        deductionResult = money(deductionResult);
        unpaidLeaveDeduction = money(unpaidLeaveDeduction);

        BigDecimal net = money(
                grossResult.subtract(deductionResult)
                        .subtract(unpaidLeaveDeduction));

        return new SegmentResult(
                basicResult,
                earningsResult,
                grossResult,
                deductionResult,
                unpaidLeaveDeduction,
                net);
    }

    private void validate(SegmentInput input) {
        if (input == null || input.method() == null) {
            throw new IllegalArgumentException(
                    "Salary calculation details are required.");
        }

        requireNonNegative(input.basic(), "Basic salary");
        requireNonNegative(input.earnings(), "Earnings");
        requireNonNegative(input.deductions(), "Deductions");
        requireNonNegative(input.scheduledDaysInMonth(),
                "Scheduled working days");
        requireNonNegative(input.employmentScheduledDays(),
                "Employment working days");
        requireNonNegative(input.payableDays(), "Payable days");
        requireNonNegative(input.unpaidLeaveDays(), "Unpaid leave days");

        if (input.scheduledDaysInMonth().compareTo(ZERO) <= 0) {
            throw new IllegalArgumentException(
                    "The month must contain scheduled payable working days.");
        }

        if (input.employmentScheduledDays()
                .compareTo(input.scheduledDaysInMonth()) > 0) {
            throw new IllegalArgumentException(
                    "Employment working days cannot exceed monthly scheduled days.");
        }

        if (input.payableDays()
                .compareTo(input.employmentScheduledDays()) > 0) {
            throw new IllegalArgumentException(
                    "Payable days cannot exceed employment working days.");
        }

        if (input.unpaidLeaveDays()
                .compareTo(input.employmentScheduledDays()) > 0) {
            throw new IllegalArgumentException(
                    "Unpaid leave days cannot exceed employment working days.");
        }
    }

    private void requireNonNegative(BigDecimal value, String field) {
        if (value == null || value.compareTo(ZERO) < 0) {
            throw new IllegalArgumentException(
                    field + " must be zero or greater.");
        }
    }

    private BigDecimal ratio(BigDecimal numerator, BigDecimal denominator) {
        return numerator.divide(denominator, 8, RoundingMode.HALF_UP);
    }

    private BigDecimal money(BigDecimal value) {
        return value.setScale(MONEY_SCALE, RoundingMode.HALF_UP);
    }
}
