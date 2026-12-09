package com.los.loanApplication;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

/** Calendar period for an indicative FD-backed OD facility. */
final class OdFdExpiry {
    record Result(LocalDate expiry, long months, long days) {}

    static Result calculate(LocalDate start, LocalDate maturity, int bufferDays) {
        if (start == null || maturity == null || start.getYear() < 100 || maturity.getYear() < 100 || bufferDays < 0 || bufferDays > 99999)
            throw new IllegalArgumentException("FD maturity and a valid buffer are required");
        LocalDate expiry = maturity.minusDays(bufferDays);
        if (expiry.getYear() < 100 || !expiry.isAfter(start))
            throw new IllegalArgumentException("FD maturity less buffer days must be after the application date");
        long months = (expiry.getYear() - start.getYear()) * 12L + expiry.getMonthValue() - start.getMonthValue();
        if (start.plusMonths(months).isAfter(expiry)) months--;
        return new Result(expiry, months, ChronoUnit.DAYS.between(start.plusMonths(months), expiry));
    }
}
