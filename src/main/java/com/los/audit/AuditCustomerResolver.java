package com.los.audit;

import com.los.kycRepository.KycCaseRepository;
import com.los.loanApplication.LoanApplication;
import com.los.loanApplication.LoanApplicationRepository;
import org.springframework.stereotype.Component;

/** Resolve customer IDs from persisted parent records, never from untrusted request payloads. */
@Component
public class AuditCustomerResolver {
    private final KycCaseRepository kycCases;
    private final LoanApplicationRepository applications;

    public AuditCustomerResolver(KycCaseRepository kycCases, LoanApplicationRepository applications) {
        this.kycCases = kycCases;
        this.applications = applications;
    }

    public String resolve(String path) {
        String[] segments = path.split("/");
        if (segments.length >= 5 && "api".equals(segments[1]) && "kyc".equals(segments[2]) && "cases".equals(segments[3]))
            return kycCases.findCustomerIdByCaseId(segments[4]).orElse(null);
        if (segments.length >= 4 && "api".equals(segments[1]) && "loan-applications".equals(segments[2]))
            return applications.findById(segments[3]).map(LoanApplication::getCustomerId).orElse(null);
        return null;
    }
}
