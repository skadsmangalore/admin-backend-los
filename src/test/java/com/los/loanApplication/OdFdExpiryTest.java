package com.los.loanApplication;

import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class OdFdExpiryTest {
    @Test void calculatesCalendarMonthsAndDaysFromBufferedMaturity() {
        var result = OdFdExpiry.calculate(LocalDate.parse("2027-09-07"), LocalDate.parse("2028-11-24"), 7);
        assertEquals(LocalDate.parse("2028-11-17"), result.expiry());
        assertEquals(14, result.months());
        assertEquals(10, result.days());
    }

    @Test void handlesLeapAndEndOfMonthAndRequiresFutureExpiry() {
        var result = OdFdExpiry.calculate(LocalDate.parse("2028-01-31"), LocalDate.parse("2028-03-01"), 1);
        assertEquals(LocalDate.parse("2028-02-29"), result.expiry());
        assertEquals(1, result.months());
        assertEquals(0, result.days());
        assertThrows(IllegalArgumentException.class, () -> OdFdExpiry.calculate(LocalDate.parse("2028-02-29"), LocalDate.parse("2028-03-01"), 1));
        assertThrows(IllegalArgumentException.class, () -> OdFdExpiry.calculate(LocalDate.parse("2028-01-01"), LocalDate.parse("2028-03-01"), -1));
    }
}
