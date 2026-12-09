package com.los.kycProvider;

import java.time.LocalDateTime;
import java.math.BigDecimal;

public interface FaceVerificationProvider {
	SessionResult createSession(SessionCommand command);
	VerificationResult getVerificationResult(String providerTransactionId);

	record SessionCommand(
			String caseId,
			String subjectId,
			String consentId
	) {
	}

	record SessionResult(
			String providerTransactionId,
			String providerSessionToken,
			LocalDateTime expiresAt,
			String providerResponseCode
	) {
	}

	record VerificationResult(
			String providerTransactionId,
			String status,
			BigDecimal livenessScore,
			BigDecimal matchScore,
			String evidenceObjectId,
			String providerResponseCode,
			String errorCode,
			LocalDateTime capturedAt,
			LocalDateTime verifiedAt
	) {
	}
}
