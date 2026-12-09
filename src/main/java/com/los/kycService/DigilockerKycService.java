package com.los.kycService;

import com.los.kycEntity.CustomerAuthSignatory;
import com.los.kycEntity.KycAudit;
import com.los.kycEntity.KycCase;
import com.los.kycEntity.KycCaseStatus;
import com.los.kycEntity.KycDigilockerSession;
import com.los.kycEntity.KycSubject;
import com.los.kycEntity.KycSubjectType;
import com.los.kycException.KycCaseNotFoundException;
import com.los.kycException.KycSubjectNotFoundException;
import com.los.kycException.KycWorkflowException;
import com.los.kycProvider.DigilockerProvider;
import com.los.kycRepository.CustomerAuthSignatoryRepository;
import com.los.kycRepository.KycAuditRepository;
import com.los.kycRepository.KycCaseRepository;
import com.los.kycRepository.KycDigilockerSessionRepository;
import com.los.kycRepository.KycSubjectRepository;
import com.los.kycResponse.KycDigilockerResponse;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.util.HexFormat;
import java.util.UUID;

@Service
@Transactional
public class DigilockerKycService {
    private final KycCaseRepository cases;
    private final KycSubjectRepository subjects;
    private final KycDigilockerSessionRepository sessions;
    private final CustomerAuthSignatoryRepository signatories;
    private final KycAuditRepository audits;
    private final DigilockerProvider provider;

    public DigilockerKycService(KycCaseRepository cases, KycSubjectRepository subjects,
                                KycDigilockerSessionRepository sessions,
                                CustomerAuthSignatoryRepository signatories,
                                KycAuditRepository audits, DigilockerProvider provider) {
        this.cases = cases;
        this.subjects = subjects;
        this.sessions = sessions;
        this.signatories = signatories;
        this.audits = audits;
        this.provider = provider;
    }

    public KycDigilockerResponse start(String caseId, String subjectId, String actor) {
        KycCase kycCase = caseForEdit(caseId);
        KycSubject subject = subject(caseId, subjectId);
        if (!supported(subject.getSubjectType())) {
            throw new KycWorkflowException("Select an individual, key person, or authorised signatory");
        }
        var previous = sessions.findFirstByKycCase_IdAndSubject_IdOrderByCreatedAtDesc(caseId, subjectId);
        if (previous.isPresent() && "VERIFIED".equals(previous.get().getStatus())) {
            throw new KycWorkflowException("DigiLocker Aadhaar is already verified for this person");
        }
        DigilockerProvider.Session result = provider.initiate();
        if (previous.isPresent() && "CREATED".equals(previous.get().getStatus())) {
            KycDigilockerSession replaced = previous.get();
            replaced.setStatus("EXPIRED");
            replaced.setUpdatedAt(LocalDateTime.now());
            sessions.save(replaced);
            audit(kycCase, subject, "DIGILOCKER_REPLACED", "CREATED", "EXPIRED", actor,
                replaced.getProviderSessionId());
        }
        KycDigilockerSession session = new KycDigilockerSession();
        session.setId("DIG-" + UUID.randomUUID().toString().replace("-", ""));
        session.setKycCase(kycCase);
        session.setSubject(subject);
        session.setProviderSessionId(result.id());
        session.setStatus("CREATED");
        session.setCreatedAt(LocalDateTime.now());
        session.setCreatedBy(actor);
        sessions.save(session);
        audit(kycCase, subject, "DIGILOCKER_STARTED", null, "CREATED", actor, result.id());
        return response(session, result.authorizationUrl());
    }

    @Transactional(readOnly = true)
    public KycDigilockerResponse current(String caseId, String subjectId) {
        subject(caseId, subjectId);
        return sessions.findFirstByKycCase_IdAndSubject_IdOrderByCreatedAtDesc(caseId, subjectId)
            .map(session -> response(session, null))
            .orElse(new KycDigilockerResponse(null, subjectId, "NOT_STARTED", null));
    }

    public KycDigilockerResponse refresh(String caseId, String subjectId, String actor) {
        KycCase kycCase = caseForEdit(caseId);
        KycSubject subject = subject(caseId, subjectId);
        KycDigilockerSession session = sessions.findFirstByKycCase_IdAndSubject_IdOrderByCreatedAtDesc(caseId, subjectId)
            .orElseThrow(() -> new KycWorkflowException("Start DigiLocker verification first"));
        String previousStatus = session.getStatus();
        if (!"CREATED".equals(previousStatus) && !"REVIEW_REQUIRED".equals(previousStatus))
            return response(session, null);
        DigilockerProvider.Status status = provider.status(session.getProviderSessionId());
        switch (status.value()) {
            case "created" -> { return response(session, null); }
            case "failed", "expired" -> session.setStatus(status.value().toUpperCase());
            case "succeeded" -> {
                if (!status.aadhaarConsented()) {
                    session.setStatus("REVIEW_REQUIRED");
                    break;
                }
                DigilockerProvider.AadhaarDocument document = provider.aadhaarDocument(session.getProviderSessionId());
                byte[] xml = provider.downloadAadhaarXml(document.url());
                DigilockerIdentity identity;
                try { identity = DigilockerIdentity.fromUidaiXml(xml); }
                catch (KycWorkflowException exception) { identity = new DigilockerIdentity(""); }
                session.setIssuerId(document.issuerId());
                session.setDocumentSha256(sha256(xml));
                session.setAadhaarLast4(identity.aadhaarLast4());
                session.setStatus("in.gov.uidai".equals(document.issuerId())
                    && identity.matchesAvailableAadhaar(expectedAadhaar(kycCase, subject))
                    ? "VERIFIED" : "REVIEW_REQUIRED");
                if ("VERIFIED".equals(session.getStatus())) session.setVerifiedAt(LocalDateTime.now());
            }
            default -> throw new KycWorkflowException("Unexpected DigiLocker status");
        }
        session.setUpdatedAt(LocalDateTime.now());
        sessions.save(session);
        audit(kycCase, subject, "DIGILOCKER_STATUS", previousStatus, session.getStatus(), actor, session.getProviderSessionId());
        return response(session, null);
    }

    private KycCase caseForEdit(String caseId) {
        KycCase kycCase = cases.findById(caseId).orElseThrow(() -> new KycCaseNotFoundException(caseId));
        if (!Boolean.TRUE.equals(kycCase.getActive())
            || (kycCase.getStatus() != KycCaseStatus.PENDING && kycCase.getStatus() != KycCaseStatus.IN_REVIEW)) {
            throw new KycWorkflowException("KYC case is not editable in status " + kycCase.getStatus());
        }
        return kycCase;
    }

    private KycSubject subject(String caseId, String subjectId) {
        return subjects.findByIdAndKycCase_Id(subjectId, caseId)
            .orElseThrow(() -> new KycSubjectNotFoundException(subjectId));
    }

    private boolean supported(KycSubjectType type) {
        return type == KycSubjectType.CUSTOMER || type == KycSubjectType.KEY_PERSON
            || type == KycSubjectType.AUTHORISED_SIGNATORY;
    }

    private String expectedLast4(KycCase kycCase, KycSubject subject) {
        return switch (subject.getSubjectType()) {
            case CUSTOMER -> last4(kycCase.getCustomer().getAadhaar());
            case KEY_PERSON -> kycCase.getCustomer().getKeyPersons().stream()
                .filter(person -> person.getPersonId().equals(subject.getSourceEntityId()))
                .map(person -> person.getAadhaarLast4() != null ? person.getAadhaarLast4() : last4(person.getAadhaar()))
                .findFirst().orElse("");
            case AUTHORISED_SIGNATORY -> signatories.findById(subject.getSourceEntityId())
                .map(person -> person.getAadhaarLast4() != null ? person.getAadhaarLast4() : last4(person.getAadhaar()))
                .orElse("");
            default -> "";
        };
    }

    private String expectedAadhaar(KycCase kycCase, KycSubject subject) {
        return switch (subject.getSubjectType()) {
            case CUSTOMER -> kycCase.getCustomer().getAadhaar();
            case KEY_PERSON -> kycCase.getCustomer().getKeyPersons().stream()
                .filter(person -> person.getPersonId().equals(subject.getSourceEntityId()))
                .map(person -> person.getAadhaar()).findFirst().orElse("");
            case AUTHORISED_SIGNATORY -> signatories.findById(subject.getSourceEntityId())
                .map(person -> person.getAadhaar()).orElse("");
            default -> "";
        };
    }

    private static String last4(String value) {
        if (value == null) return "";
        String digits = value.replaceAll("[^0-9]", "");
        return digits.length() >= 4 ? digits.substring(digits.length() - 4) : "";
    }

    private static String sha256(byte[] bytes) {
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes)); }
        catch (NoSuchAlgorithmException exception) { throw new IllegalStateException(exception); }
    }

    private KycDigilockerResponse response(KycDigilockerSession session, String url) {
        String reviewReason = null;
        if ("REVIEW_REQUIRED".equals(session.getStatus())) {
            String returnedLast4 = session.getAadhaarLast4();
            String registeredLast4 = expectedLast4(session.getKycCase(), session.getSubject());
            if (returnedLast4 == null || returnedLast4.isBlank()) {
                reviewReason = "DOCUMENT_UNREADABLE";
            } else if (registeredLast4 == null || registeredLast4.isBlank()) {
                reviewReason = "REGISTERED_AADHAAR_MISSING";
            } else if (!returnedLast4.equals(registeredLast4)) {
                reviewReason = "AADHAAR_LAST4_MISMATCH";
            } else {
                reviewReason = "AADHAAR_FULL_UNCONFIRMED";
            }
        }
        return new KycDigilockerResponse(session.getId(), session.getSubject().getId(),
            session.getStatus(), url, reviewReason);
    }

    private void audit(KycCase kycCase, KycSubject subject, String event, String oldStatus,
                       String newStatus, String actor, String reference) {
        KycAudit audit = new KycAudit();
        audit.setId("AUD-" + UUID.randomUUID().toString().replace("-", ""));
        audit.setKycCase(kycCase);
        audit.setSubject(subject);
        audit.setEventType(event);
        audit.setOldStatus(oldStatus);
        audit.setNewStatus(newStatus);
        audit.setActorId(actor);
        audit.setEventAt(LocalDateTime.now());
        audit.setProviderReference(reference);
        audits.save(audit);
    }
}
