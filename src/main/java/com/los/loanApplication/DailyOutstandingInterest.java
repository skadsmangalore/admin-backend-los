package com.los.loanApplication;

import java.math.BigDecimal;
import java.math.MathContext;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;

/** Pure calculation only: balances and their dates must be supplied by the caller. */
final class DailyOutstandingInterest {
    private static final MathContext PRECISION = MathContext.DECIMAL128;
    private static final BigDecimal ONE_HUNDRED = BigDecimal.valueOf(100);

    private DailyOutstandingInterest() {}

    record DailyBalance(LocalDate date, BigDecimal outstanding) {}

    /** Estimates a constant balance from the start date, inclusive, to the end date, exclusive. */
    static BigDecimal estimateConstantBalance(BigDecimal outstanding, BigDecimal annualRatePercent,
                                              LocalDate start, LocalDate end, String basis) {
        if (outstanding == null || outstanding.signum() < 0 || annualRatePercent == null || annualRatePercent.signum() < 0
            || start == null || end == null || !end.isAfter(start))
            throw new IllegalArgumentException("A valid amount, rate and estimate period are required");
        long days;
        int divisor;
        switch (basis == null ? "" : basis.trim()) {
            case "Actual/365" -> { days = ChronoUnit.DAYS.between(start, end); divisor = 365; }
            case "Actual/366" -> { days = ChronoUnit.DAYS.between(start, end); divisor = 366; }
            case "30/360" -> { days = days360Us(start, end); divisor = 360; }
            default -> throw new IllegalArgumentException("A supported interest basis is required");
        }
        return outstanding.multiply(annualRatePercent).multiply(BigDecimal.valueOf(days))
            .divide(ONE_HUNDRED.multiply(BigDecimal.valueOf(divisor)), 2, java.math.RoundingMode.HALF_UP);
    }

    // US 30/360 adjusts the last day of February as well as the 31st.
    private static long days360Us(LocalDate start, LocalDate end) {
        boolean startLastFebruary = start.getMonthValue() == 2 && start.getDayOfMonth() == start.lengthOfMonth();
        boolean endLastFebruary = end.getMonthValue() == 2 && end.getDayOfMonth() == end.lengthOfMonth();
        int startDay = startLastFebruary ? 30 : Math.min(start.getDayOfMonth(), 30);
        int endDay = (startLastFebruary && endLastFebruary) || (end.getDayOfMonth() == 31 && startDay >= 30)
            ? 30 : end.getDayOfMonth();
        return 360L * (end.getYear() - start.getYear())
            + 30L * (end.getMonthValue() - start.getMonthValue()) + endDay - startDay;
    }

    /**
     * Accrues simple interest for exactly the supplied consecutive calendar days.
     * No posting, currency rounding, transaction interpretation or CBS access is performed.
     */
    static BigDecimal accrue(List<DailyBalance> days, BigDecimal annualRatePercent, String basis) {
        if (days == null || days.isEmpty()) throw new IllegalArgumentException("Daily balances are required");
        if (annualRatePercent == null || annualRatePercent.signum() < 0)
            throw new IllegalArgumentException("A non-negative annual interest rate is required");
        int divisor = switch (basis == null ? "" : basis.trim()) {
            case "Actual/365" -> 365;
            case "Actual/366" -> 366;
            default -> throw new IllegalArgumentException("A supported, confirmed interest basis is required");
        };
        BigDecimal denominator = ONE_HUNDRED.multiply(BigDecimal.valueOf(divisor));
        BigDecimal dailyProducts = BigDecimal.ZERO;
        LocalDate previous = null;
        for (DailyBalance day : days) {
            if (day == null || day.date() == null || day.outstanding() == null || day.outstanding().signum() < 0)
                throw new IllegalArgumentException("Every day requires a date and non-negative outstanding balance");
            if (previous != null && !day.date().equals(previous.plusDays(1)))
                throw new IllegalArgumentException("Daily balances must have one entry per consecutive day");
            dailyProducts = dailyProducts.add(day.outstanding());
            previous = day.date();
        }
        return dailyProducts.multiply(annualRatePercent).divide(denominator, PRECISION);
    }
}
