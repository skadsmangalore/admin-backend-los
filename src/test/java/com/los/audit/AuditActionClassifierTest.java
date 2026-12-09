package com.los.audit;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class AuditActionClassifierTest {
    private final AuditActionClassifier classifier = new AuditActionClassifier();

    @Test void classifiesEverySupportedWriteModule() {
        assertEquals("Customer Management", classifier.classify("PATCH", "/api/customers/C000007").moduleName());
        assertEquals("KYC & eKYC", classifier.classify("POST", "/api/kyc/cases/KYC-1/approve").moduleName());
        assertEquals("Branch Management", classifier.classify("POST", "/api/branches").moduleName());
        assertEquals("Staff Management", classifier.classify("PUT", "/api/staff/STAFF-1").moduleName());
        assertEquals("Loan Product Master", classifier.classify("POST", "/api/loan-products/LP-1/approve").moduleName());
        assertEquals("Document Master", classifier.classify("PATCH", "/api/document-master/DOC-1/status").moduleName());
        assertEquals("Loan Application", classifier.classify("POST", "/api/loan-applications").moduleName());
        assertEquals("Underwriting Assessment Recorded", classifier.classify("POST", "/api/underwriting/applications/APP-1/assessments").actionName());
        assertEquals("Eligibility Assessment Saved", classifier.classify("POST", "/api/loan-applications/APP-1/eligibility-assessment").actionName());
    }

    @Test void ignoresReadsAuditEndpointsAndUnknownPaths() {
        assertNull(classifier.classify("GET", "/api/customers/C000007"));
        assertNull(classifier.classify("POST", "/api/audit-logs"));
        assertNull(classifier.classify("POST", "/api/unknown"));
    }

    @Test void handlesAuthWithoutExposingSubmittedIdentity() {
        var action = classifier.classify("POST", "/api/auth/admin/signin");
        assertEquals("Authentication", action.moduleName());
        assertEquals("Admin Login", action.actionName());
        assertEquals("Portal", action.recordType());
    }

    @Test void onlyTakesEntityFromSafePathSegment() {
        assertEquals("C000007", classifier.classify("PATCH", "/api/customers/C000007").entityId());
        assertNull(classifier.classify("POST", "/api/customers").entityId());
        assertNull(classifier.classify("POST", "/api/kyc/cases/KYC-1/approve").entityId());
    }

    @Test void distinguishesKycVerificationFromCaseApproval() {
        assertEquals("Aadhaar OTP Verification Requested", classifier.classify("POST", "/api/kyc/cases/KYC-1/aadhaar/otp/verify").actionName());
        assertEquals("KYC Case Approved", classifier.classify("POST", "/api/kyc/cases/KYC-1/approve").actionName());
        assertEquals("Benchmark Updated", classifier.classify("PUT", "/api/loan-products/benchmarks/REPO_RATE").actionName());
    }

    @Test void namesOtherCustomerAndKycWritesPrecisely() {
        assertEquals("Customer Import", classifier.classify("POST", "/api/customers/import").actionName());
        assertEquals("Customer Activity Added", classifier.classify("POST", "/api/customers/C000007/activity").actionName());
        assertEquals("Customer Portal Invitation", classifier.classify("POST", "/api/customers/C000007/portal-onboarding").actionName());
        assertEquals("KYC Case Created", classifier.classify("POST", "/api/customers/C000007/kyc/cases").actionName());
    }
}
