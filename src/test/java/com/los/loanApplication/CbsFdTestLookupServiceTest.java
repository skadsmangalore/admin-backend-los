package com.los.loanApplication;

import com.los.origination.OriginationException;
import org.junit.jupiter.api.Test;
import java.math.BigDecimal;
import java.time.LocalDate;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class CbsFdTestLookupServiceTest {
    private final CbsFdTestSource source = mock(CbsFdTestSource.class);
    private final CbsFdTestLookupService service = new CbsFdTestLookupService(source, true);

    @Test void returnsTestFdWithoutCustomerLinkAndNeverClaimsLienVerification() {
        when(source.find("FD-0001")).thenReturn(new CbsFdTestSource.Facts("CBS-TEST-1", "Test Holder", new BigDecimal("500000"), new BigDecimal("7"), LocalDate.parse("2028-01-01"), "ACTIVE"));
        var result = service.lookup("LOS-1", "FD-0001");
        assertEquals(new BigDecimal("500000"), result.principalAmount());
        assertEquals("UNVERIFIED", result.ownershipStatus());
        assertEquals("UNKNOWN", result.lienStatus());
        assertFalse(result.verifiedForLending());
    }

    @Test void testLookupDoesNotTreatAnotherCbsCustomerAsVerifiedOwner() {
        when(source.find("FD-0001")).thenReturn(new CbsFdTestSource.Facts("CBS-TEST-2", "Test Holder", BigDecimal.ONE, BigDecimal.ONE, LocalDate.parse("2028-01-01"), "ACTIVE"));
        var result = service.lookup("LOS-1", "FD-0001");
        assertEquals("UNVERIFIED", result.ownershipStatus());
        assertEquals("UNKNOWN", result.lienStatus());
        assertFalse(result.verifiedForLending());
    }

    @Test void failsClosedForDisabledIntegration() {
        assertThrows(OriginationException.class, () -> new CbsFdTestLookupService(source, false).lookup("LOS-1", "FD-0001"));
        verifyNoInteractions(source);
    }

    @Test void rejectsInactiveFd() {
        when(source.find("FD-0001")).thenReturn(new CbsFdTestSource.Facts("CBS-TEST-1", "Test Holder", BigDecimal.ONE, BigDecimal.ONE, LocalDate.parse("2028-01-01"), "CLOSED"));
        assertThrows(OriginationException.class, () -> service.lookup("LOS-1", "FD-0001"));
    }
}
