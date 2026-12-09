package com.los.loanApplication;

import com.los.origination.OriginationException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import java.math.BigDecimal;
import java.time.LocalDate;

@Service
class CbsFdTestLookupService {
    record Result(String holderName, BigDecimal principalAmount, BigDecimal interestRate,
                  LocalDate maturityDate, String status, String ownershipStatus, String lienStatus, boolean verifiedForLending) {}
    private final CbsFdTestSource source;
    private final boolean enabled;

    CbsFdTestLookupService(CbsFdTestSource source,
            @Value("${los.cbs.fd-test-lookup-enabled:false}") boolean enabled) {
        this.source = source; this.enabled = enabled;
    }

    Result lookup(String customerId, String fdAccountNo) {
        if (!enabled) throw new OriginationException(HttpStatus.SERVICE_UNAVAILABLE, "CBS test FD lookup is not enabled.");
        if (customerId == null || customerId.isBlank() || fdAccountNo == null || !fdAccountNo.matches("[A-Za-z0-9-]{1,50}"))
            throw new OriginationException(HttpStatus.BAD_REQUEST, "Select a customer and enter a valid FD number.");
        var fd = source.find(fdAccountNo);
        if (fd == null) throw new OriginationException(HttpStatus.NOT_FOUND, "Test FD not found.");
        if (!"ACTIVE".equalsIgnoreCase(fd.status()))
            throw new OriginationException(HttpStatus.CONFLICT, "This test FD is not active.");
        return new Result(fd.holderName(), fd.principalAmount(), fd.interestRate(), fd.maturityDate(), fd.status(), "UNVERIFIED", "UNKNOWN", false);
    }
}
