package com.los.loanApplication;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class DailyOutstandingInterestTest {
    private DailyOutstandingInterest.DailyBalance balance(String date, String amount) {
        return new DailyOutstandingInterest.DailyBalance(LocalDate.parse(date), new BigDecimal(amount));
    }

    @Test void calculatesFromEachDaysActualBalance() {
        var days = List.of(balance("2026-01-01", "100000"), balance("2026-01-02", "50000"));
        var interest = DailyOutstandingInterest.accrue(days, new BigDecimal("12"), "Actual/365");
        assertEquals(new BigDecimal("49.32"), interest.setScale(2, RoundingMode.HALF_UP));
    }

    @Test void appliesExplicit366BasisAcrossLeapDay() {
        var days = List.of(balance("2028-02-28", "100000"), balance("2028-02-29", "100000"));
        var interest = DailyOutstandingInterest.accrue(days, new BigDecimal("12"), "Actual/366");
        assertEquals(new BigDecimal("65.57"), interest.setScale(2, RoundingMode.HALF_UP));
    }

    @Test void rejectsUnconfirmedBasisAndIncompleteOrInvalidBalances() {
        var first = balance("2026-01-01", "100000");
        assertThrows(IllegalArgumentException.class, () -> DailyOutstandingInterest.accrue(List.of(first), BigDecimal.TEN, "30/360"));
        assertThrows(IllegalArgumentException.class, () -> DailyOutstandingInterest.accrue(List.of(first), BigDecimal.TEN, null));
        assertThrows(IllegalArgumentException.class, () -> DailyOutstandingInterest.accrue(List.of(first, balance("2026-01-03", "50000")), BigDecimal.TEN, "Actual/365"));
        assertThrows(IllegalArgumentException.class, () -> DailyOutstandingInterest.accrue(List.of(balance("2026-01-01", "-1")), BigDecimal.TEN, "Actual/365"));
    }

    @Test void constantBalanceEstimateUsesSelectedBasisAndRoundsFinalTotal() {
        var start = LocalDate.of(2026, 1, 1);
        var end = LocalDate.of(2026, 2, 1);
        assertEquals(new BigDecimal("1019.18"), DailyOutstandingInterest.estimateConstantBalance(
            new BigDecimal("100000"), new BigDecimal("12"), start, end, "Actual/365"));
        assertEquals(new BigDecimal("1000.00"), DailyOutstandingInterest.estimateConstantBalance(
            new BigDecimal("100000"), new BigDecimal("12"), start, end, "30/360"));
        assertThrows(IllegalArgumentException.class, () -> DailyOutstandingInterest.estimateConstantBalance(
            BigDecimal.TEN, BigDecimal.TEN, start, end, "N/A"));
    }

    @Test void usThirty360HandlesMonthEnds() {
        assertEquals(new BigDecimal("1033.33"), DailyOutstandingInterest.estimateConstantBalance(
            new BigDecimal("100000"), new BigDecimal("12"), LocalDate.of(2026, 1, 31), LocalDate.of(2026, 3, 1), "30/360"));
    }

    @Test void usThirty360HandlesFebruaryEnd() {
        assertEquals(new BigDecimal("1000.00"), DailyOutstandingInterest.estimateConstantBalance(
            new BigDecimal("100000"), new BigDecimal("12"), LocalDate.of(2026, 2, 28), LocalDate.of(2026, 3, 31), "30/360"));
        assertEquals(new BigDecimal("12000.00"), DailyOutstandingInterest.estimateConstantBalance(
            new BigDecimal("100000"), new BigDecimal("12"), LocalDate.of(2028, 2, 29), LocalDate.of(2029, 2, 28), "30/360"));
    }

    @Test void roundsHalfPaiseUpOnlyAfterTheFullPeriod() {
        assertEquals(new BigDecimal("1.01"), DailyOutstandingInterest.estimateConstantBalance(
            new BigDecimal("100.50"), BigDecimal.ONE, LocalDate.of(2026, 1, 1), LocalDate.of(2027, 1, 1), "Actual/365"));
    }
}
