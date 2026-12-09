package com.los.loanApplication;

import org.junit.jupiter.api.Test;
import java.math.BigDecimal;
import java.time.LocalDate;
import static org.junit.jupiter.api.Assertions.*;

class CbsFdMockSourceTest {
    @Test void returnsOnlyKnownDummyFd() {
        var source = new CbsFdMockSource();
        var fd = source.find("FD-TEST-001");
        assertNotNull(fd);
        assertEquals("Test FD Holder", fd.holderName());
        assertEquals(new BigDecimal("500000"), fd.principalAmount());
        assertEquals(new BigDecimal("7"), fd.interestRate());
        assertEquals(LocalDate.of(2028, 12, 31), fd.maturityDate());
        assertEquals("ACTIVE", fd.status());
        assertNull(source.find("FD-0001"));
        assertNull(source.find("UNKNOWN"));
    }
}
