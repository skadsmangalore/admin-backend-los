package com.los.kycRepository;

import com.los.kycEntity.KycCkycRecord;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface KycCkycRepository extends JpaRepository<KycCkycRecord, String> {
	java.util.List<KycCkycRecord> findByKycCase_IdAndSubject_Id(String caseId, String subjectId);
	boolean existsByKycCase_IdAndSubject_IdAndMatchStatus(
			String caseId,
			String subjectId,
			String matchStatus
	);

	Optional<KycCkycRecord> findByIdAndKycCase_IdAndSubject_Id(
			String recordId,
			String caseId,
			String subjectId
	);

	Optional<KycCkycRecord> findFirstByKycCase_IdAndSubject_IdAndCkycNumberIsNotNullOrderByCreatedAtDesc(
			String caseId,
			String subjectId
	);

	Optional<KycCkycRecord> findFirstByKycCase_IdAndSubject_IdOrderByCreatedAtDesc(
			String caseId,
			String subjectId
	);
}
