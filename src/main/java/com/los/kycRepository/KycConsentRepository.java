package com.los.kycRepository;

import com.los.kycEntity.KycConsent;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface KycConsentRepository extends JpaRepository<KycConsent, String> {
	java.util.List<KycConsent> findByKycCase_IdAndSubject_Id(String caseId, String subjectId);
	Optional<KycConsent> findByIdAndKycCase_IdAndSubject_Id(String consentId, String caseId, String subjectId);
}
