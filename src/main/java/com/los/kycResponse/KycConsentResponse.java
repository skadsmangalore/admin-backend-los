package com.los.kycResponse;

import java.time.LocalDateTime;

public record KycConsentResponse(
		String consentId,
		String caseId,
		String subjectId,
		String consentType,
		String consentTextVersion,
		Boolean granted,
		LocalDateTime grantedAt,
		LocalDateTime expiresAt
) {
}
