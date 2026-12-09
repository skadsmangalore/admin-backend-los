package com.los.kycResponse;

import java.time.LocalDateTime;
import java.util.List;

public record KycCaseResponse(
		String caseId,
		String customerId,
		String customerType,
		String status,
		String verificationMode,
		String completedVia,
		String currentStage,
		Boolean active,
		String reviewerNotes,
		LocalDateTime submittedAt,
		String submittedBy,
		LocalDateTime verifiedAt,
		String verifiedBy,
		LocalDateTime rejectedAt,
		String rejectedBy,
		String rejectionCode,
		String rejectionReason,
		Long version,
		List<KycSubjectResponse> subjects,
		List<String> missingRequirements
) {
	public record KycSubjectResponse(
			String subjectId,
			String subjectType,
			String sourceEntityId,
			String displayName,
			String designation,
			String status,
			Long version,
			Boolean manualDocumentsComplete,
			String ckycStatus,
			String maskedCkycNumber,
			String aadhaarStatus,
			String faceStatus
	) {
	}
}
