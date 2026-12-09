package com.los.kycRepository;

import com.los.kycEntity.KycFaceTransaction;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface KycFaceTransactionRepository extends JpaRepository<KycFaceTransaction, String> {
	java.util.List<KycFaceTransaction> findByKycCase_IdAndSubject_Id(String caseId, String subjectId);
	boolean existsByKycCase_IdAndSubject_IdAndStatus(String caseId, String subjectId, String status);

	Optional<KycFaceTransaction> findFirstByKycCase_IdAndSubject_IdOrderByCreatedAtDesc(
			String caseId,
			String subjectId
	);
}
