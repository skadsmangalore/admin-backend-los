package com.los.kycService;

import com.los.customerEntity.Customer;
import com.los.kycEntity.KycCase;
import com.los.kycEntity.KycCaseStatus;
import com.los.kycEntity.KycDigilockerSession;
import com.los.kycEntity.KycSubject;
import com.los.kycEntity.KycSubjectType;
import com.los.kycProvider.DigilockerProvider;
import com.los.kycRepository.CustomerAuthSignatoryRepository;
import com.los.kycRepository.KycAuditRepository;
import com.los.kycRepository.KycCaseRepository;
import com.los.kycRepository.KycDigilockerSessionRepository;
import com.los.kycRepository.KycSubjectRepository;
import com.los.kycResponse.KycDigilockerResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class DigilockerKycServiceTest {
    private final KycCaseRepository cases = mock(KycCaseRepository.class);
    private final KycSubjectRepository subjects = mock(KycSubjectRepository.class);
    private final KycDigilockerSessionRepository sessions = mock(KycDigilockerSessionRepository.class);
    private final CustomerAuthSignatoryRepository signatories = mock(CustomerAuthSignatoryRepository.class);
    private final KycAuditRepository audits = mock(KycAuditRepository.class);
    private final DigilockerProvider provider = mock(DigilockerProvider.class);
    private final DigilockerKycService service = new DigilockerKycService(cases, subjects, sessions,
        signatories, audits, provider);
    private final AtomicReference<KycDigilockerSession> stored = new AtomicReference<>();

    @BeforeEach
    void prepare() {
        Customer customer = new Customer();
        customer.setAadhaar("999988881234");
        customer.setDob(LocalDate.of(1990, 3, 12));
        KycCase kycCase = new KycCase();
        kycCase.setId("KYC-1");
        kycCase.setStatus(KycCaseStatus.PENDING);
        kycCase.setCustomer(customer);
        KycSubject subject = new KycSubject();
        subject.setId("SUB-1");
        subject.setKycCase(kycCase);
        subject.setSubjectType(KycSubjectType.CUSTOMER);
        subject.setDisplayName("Anita Rao");
        when(cases.findById("KYC-1")).thenReturn(Optional.of(kycCase));
        when(subjects.findByIdAndKycCase_Id("SUB-1", "KYC-1")).thenReturn(Optional.of(subject));
        when(sessions.findFirstByKycCase_IdAndSubject_IdOrderByCreatedAtDesc("KYC-1", "SUB-1"))
            .thenAnswer(invocation -> Optional.ofNullable(stored.get()));
        when(sessions.save(any())).thenAnswer(invocation -> {
            KycDigilockerSession session = invocation.getArgument(0);
            stored.set(session);
            return session;
        });
        when(provider.initiate()).thenReturn(new DigilockerProvider.Session("provider-1", "https://digilocker.meripehchaan.gov.in/start"));
        when(provider.status("provider-1")).thenReturn(new DigilockerProvider.Status("succeeded", true));
        when(provider.aadhaarDocument("provider-1")).thenReturn(new DigilockerProvider.AadhaarDocument(
            "in.gov.uidai", "application/xml", "https://example.invalid/doc.xml"));
    }

    @Test
    void fullAadhaarMatchCompletesSessionWithoutStoringXml() {
        byte[] xml = fullXml("999988881234", "Different Name", "01-01-2000");
        when(provider.downloadAadhaarXml("https://example.invalid/doc.xml")).thenReturn(xml);

        var started = service.start("KYC-1", "SUB-1", "reviewer");
        var result = service.refresh("KYC-1", "SUB-1", "reviewer");

        assertNotNull(started.authorizationUrl());
        assertEquals("VERIFIED", result.status());
        assertEquals("1234", stored.get().getAadhaarLast4());
        assertEquals(64, stored.get().getDocumentSha256().length());
        assertNotNull(stored.get().getVerifiedAt());
        verify(audits, org.mockito.Mockito.times(2)).save(any());
    }

    @Test
    void maskedAadhaarWithMatchingEndingVerifies() {
        when(provider.downloadAadhaarXml("https://example.invalid/doc.xml")).thenReturn(xml("1234"));

        service.start("KYC-1", "SUB-1", "reviewer");
        var result = service.refresh("KYC-1", "SUB-1", "reviewer");

        assertEquals("VERIFIED", result.status());
        assertNull(result.reviewReason());
        assertNotNull(stored.get().getVerifiedAt());
    }

    @Test
    void differentFullAadhaarWithSameEndingRequiresReview() {
        when(provider.downloadAadhaarXml("https://example.invalid/doc.xml"))
            .thenReturn(fullXml("111122221234", "Anita Rao", "12-03-1990"));

        service.start("KYC-1", "SUB-1", "reviewer");
        var result = service.refresh("KYC-1", "SUB-1", "reviewer");

        assertEquals("REVIEW_REQUIRED", result.status());
        assertEquals("AADHAAR_FULL_UNCONFIRMED", result.reviewReason());
        assertNull(stored.get().getVerifiedAt());
    }

    @Test
    void mismatchedAadhaarRequiresReview() {
        when(provider.downloadAadhaarXml("https://example.invalid/doc.xml")).thenReturn(xml("4321"));

        service.start("KYC-1", "SUB-1", "reviewer");
        var result = service.refresh("KYC-1", "SUB-1", "reviewer");

        assertEquals("REVIEW_REQUIRED", result.status());
        assertEquals("AADHAAR_LAST4_MISMATCH", result.reviewReason());
        assertNull(stored.get().getVerifiedAt());
    }

    @Test
    void matchingMaskedAadhaarWithDifferentNameVerifies() {
        byte[] xml = "<Certificate><CertificateData><UidData uid=\"xxxxxxxx1234\"><Poi name=\"Different Name\" dob=\"12-03-1990\"/></UidData></CertificateData></Certificate>"
            .getBytes(StandardCharsets.UTF_8);
        when(provider.downloadAadhaarXml("https://example.invalid/doc.xml")).thenReturn(xml);

        service.start("KYC-1", "SUB-1", "reviewer");
        var result = service.refresh("KYC-1", "SUB-1", "reviewer");

        assertEquals("VERIFIED", result.status());
        assertNull(result.reviewReason());
        assertEquals("VERIFIED", service.current("KYC-1", "SUB-1").status());
    }

    @Test
    void missingAadhaarConsentNeverVerifies() {
        when(provider.status("provider-1")).thenReturn(new DigilockerProvider.Status("succeeded", false));
        when(provider.downloadAadhaarXml("https://example.invalid/doc.xml")).thenReturn(xml("1234"));

        service.start("KYC-1", "SUB-1", "reviewer");
        var result = service.refresh("KYC-1", "SUB-1", "reviewer");

        assertEquals("REVIEW_REQUIRED", result.status());
        assertNull(stored.get().getVerifiedAt());
    }

    @Test
    void previousManualReviewCanBeCheckedAgainWithProviderEvidence() {
        when(provider.downloadAadhaarXml("https://example.invalid/doc.xml")).thenReturn(xml("1234"));
        service.start("KYC-1", "SUB-1", "reviewer");
        stored.get().setStatus("REVIEW_REQUIRED");

        var result = service.refresh("KYC-1", "SUB-1", "reviewer");

        assertEquals("VERIFIED", result.status());
        assertNotNull(stored.get().getVerifiedAt());
    }

    @Test
    void retryReplacesActiveSessionWithFreshAuthorizationUrl() {
        when(provider.initiate()).thenReturn(
            new DigilockerProvider.Session("provider-1", "https://digilocker.meripehchaan.gov.in/first"),
            new DigilockerProvider.Session("provider-2", "https://digilocker.meripehchaan.gov.in/second"));

        KycDigilockerResponse first = service.start("KYC-1", "SUB-1", "reviewer");
        KycDigilockerSession replaced = stored.get();
        KycDigilockerResponse second = service.start("KYC-1", "SUB-1", "reviewer");

        assertEquals("EXPIRED", replaced.getStatus());
        assertNotNull(replaced.getUpdatedAt());
        assertEquals("CREATED", second.status());
        assertEquals("https://digilocker.meripehchaan.gov.in/second", second.authorizationUrl());
        assertTrue(!first.sessionId().equals(second.sessionId()));
        verify(audits, org.mockito.Mockito.times(3)).save(any());
    }

    private static byte[] xml(String last4) {
        return ("<Certificate><CertificateData><UidData uid=\"xxxxxxxx" + last4
            + "\"><Poi name=\"Anita Rao\" dob=\"12-03-1990\"/></UidData></CertificateData></Certificate>")
            .getBytes(StandardCharsets.UTF_8);
    }

    private static byte[] fullXml(String aadhaar, String name, String dob) {
        return ("<Certificate><CertificateData><UidData uid=\"" + aadhaar
            + "\"><Poi name=\"" + name + "\" dob=\"" + dob
            + "\"/></UidData></CertificateData></Certificate>")
            .getBytes(StandardCharsets.UTF_8);
    }
}
