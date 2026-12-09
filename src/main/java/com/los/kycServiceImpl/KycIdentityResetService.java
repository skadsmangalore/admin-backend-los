package com.los.kycServiceImpl;

import com.los.customerEntity.Customer;
import com.los.customerRepository.CustomerDocumentRepository;
import com.los.kycRepository.*;
import com.los.kycEntity.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.Set;
import java.util.UUID;
import java.time.LocalDateTime;

@Service
@Transactional
@RequiredArgsConstructor
public class KycIdentityResetService {
    private final KycCaseRepository cases;
    private final KycSubjectRepository subjects;
    private final KycAadhaarTransactionRepository aadhaar;
    private final KycFaceTransactionRepository faces;
    private final KycCkycRepository ckyc;
    private final KycConsentRepository consents;
    private final CustomerDocumentRepository documents;
    private final KycAuditRepository audits;

    public void reset(Customer customer, Set<String> sourceIds, String actor) {
        if (sourceIds.isEmpty()) return;
        cases.findFirstByCustomer_IdAndActiveTrueOrderByCreatedAtDesc(customer.getId())
            .or(() -> cases.findFirstByCustomer_IdOrderByCreatedAtDesc(customer.getId()))
            .ifPresent(kycCase -> {
            LocalDateTime now = LocalDateTime.now();
            String oldStatus = kycCase.getStatus().name();
            for (KycSubject subject : subjects.findByKycCase_IdOrderByCreatedAtAsc(kycCase.getId())) {
                if (!sourceIds.contains(subject.getSourceEntityId())) continue;
                subject.setStatus(KycSubjectStatus.PENDING);
                subject.setUpdatedAt(now);
                subjects.save(subject);
                aadhaar.findByKycCase_IdAndSubject_Id(kycCase.getId(), subject.getId()).forEach(value -> {
                    value.setStatus("EXPIRED");
                    value.setExpiresAt(now);
                    value.setUpdatedAt(now);
                    aadhaar.save(value);
                });
                faces.findByKycCase_IdAndSubject_Id(kycCase.getId(), subject.getId()).forEach(value -> {
                    value.setStatus("EXPIRED");
                    value.setUpdatedAt(now);
                    faces.save(value);
                });
                ckyc.findByKycCase_IdAndSubject_Id(kycCase.getId(), subject.getId()).forEach(value -> {
                    value.setMatchStatus("NOT_CHECKED");
                    value.setUpdatedAt(now);
                    ckyc.save(value);
                });
                consents.findByKycCase_IdAndSubject_Id(kycCase.getId(), subject.getId()).forEach(value -> {
                    value.setRevokedAt(now);
                    consents.save(value);
                });
                documents.findByKycCase_IdAndKycSubject_IdOrderByUploadedAtDesc(kycCase.getId(), subject.getId())
                    .forEach(value -> {
                        value.setStatus("LIVE_PHOTO".equalsIgnoreCase(value.getType()) ? "Rejected" : "Pending");
                        value.setVerifiedAt(null);
                        value.setVerifiedBy(null);
                        value.setRemarks("Identity details changed; fresh verification required.");
                        documents.save(value);
                    });
                KycAudit audit = new KycAudit();
                audit.setId("AUD-" + UUID.randomUUID().toString().replace("-", ""));
                audit.setKycCase(kycCase);
                audit.setSubject(subject);
                audit.setEventType("IDENTITY_CHANGED");
                audit.setOldStatus(oldStatus);
                audit.setNewStatus("PENDING");
                audit.setActorId(actor);
                audit.setEventAt(now);
                audits.save(audit);
            }
            kycCase.setStatus(KycCaseStatus.PENDING);
            kycCase.setActive(true);
            kycCase.setCurrentStage("DOCUMENTS");
            kycCase.setVerifiedAt(null);
            kycCase.setVerifiedBy(null);
            kycCase.setRejectedAt(null);
            kycCase.setRejectedBy(null);
            kycCase.setRejectionCode(null);
            kycCase.setRejectionReason(null);
            kycCase.setSubmittedAt(null);
            kycCase.setSubmittedBy(null);
            kycCase.setUpdatedAt(now);
            kycCase.setUpdatedBy(actor);
            cases.save(kycCase);
        });
    }
}
