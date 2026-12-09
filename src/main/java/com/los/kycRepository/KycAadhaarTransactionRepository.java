package com.los.kycRepository;

import com.los.kycEntity.KycAadhaarTransaction;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.Optional;

public interface KycAadhaarTransactionRepository extends JpaRepository<KycAadhaarTransaction, String> {
	java.util.List<KycAadhaarTransaction> findByKycCase_IdAndSubject_Id(String caseId, String subjectId);
	boolean existsByKycCase_IdAndSubject_IdAndStatus(String caseId, String subjectId, String status);

	Optional<KycAadhaarTransaction> findByIdAndKycCase_IdAndSubject_Id(
			String transactionId,
			String caseId,
			String subjectId
	);

	Optional<KycAadhaarTransaction> findFirstByKycCase_IdAndSubject_IdOrderByCreatedAtDesc(
			String caseId,
			String subjectId
	);

	long countByKycCase_IdAndSubject_IdAndRequestedAtAfter(
			String caseId,
			String subjectId,
			LocalDateTime requestedAt
	);
}
