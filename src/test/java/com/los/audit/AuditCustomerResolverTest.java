package com.los.audit;

import com.los.kycRepository.KycCaseRepository;
import com.los.loanApplication.LoanApplication;
import com.los.loanApplication.LoanApplicationRepository;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class AuditCustomerResolverTest {
    private final KycCaseRepository kyc = mock(KycCaseRepository.class);
    private final LoanApplicationRepository loans = mock(LoanApplicationRepository.class);
    private final AuditCustomerResolver resolver = new AuditCustomerResolver(kyc, loans);

    @Test void mapsKycCaseAndLoanApplicationToCustomer() {
        when(kyc.findCustomerIdByCaseId("KYC-1")).thenReturn(Optional.of("C000007"));
        var loan = new LoanApplication(); loan.setCustomerId("C000008");
        when(loans.findById("APP-LP-1")).thenReturn(Optional.of(loan));
        assertEquals("C000007", resolver.resolve("/api/kyc/cases/KYC-1/approve"));
        assertEquals("C000008", resolver.resolve("/api/loan-applications/APP-LP-1"));
    }

    @Test void leavesUnrelatedPathsUnassigned() {
        assertNull(resolver.resolve("/api/branches/BRN-0001"));
        verifyNoInteractions(kyc, loans);
    }
}
