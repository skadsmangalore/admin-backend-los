package com.los.loanApplication;

import org.springframework.stereotype.Component;
import java.math.BigDecimal;
import java.time.LocalDate;

/** Explicitly fictional data for local testing; never checks a real FD or lien. */
@Component
class CbsFdMockSource implements CbsFdTestSource {
    @Override public Facts find(String fdAccountNo) {
        if (!"FD-TEST-001".equalsIgnoreCase(fdAccountNo)) return null;
        return new Facts("MOCK-CUSTOMER", "Test FD Holder", new BigDecimal("500000"),
                new BigDecimal("7"), LocalDate.of(2028, 12, 31), "ACTIVE");
    }
}
