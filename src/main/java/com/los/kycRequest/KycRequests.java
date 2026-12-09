package com.los.kycRequest;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.LocalDateTime;

public final class KycRequests {
	private KycRequests() {
	}

	public record CreateCase(
			@Pattern(
					regexp = "HYBRID",
					message = "verificationMode must be HYBRID"
			)
			String verificationMode
	) {
	}

	public record Notes(
			@Size(max = 2000) String notes,
			Long expectedVersion
	) {
	}

	public record Approve(
			Long expectedVersion
	) {
	}

	public record Reject(
			@NotBlank @Size(max = 50) String reasonCode,
			@NotBlank @Size(max = 1000) String reason,
			Long expectedVersion
	) {
	}

	public record Reopen(
			@Size(max = 1000) String remarks,
			Long expectedVersion
	) {
	}

	public record Consent(
			@NotBlank String subjectId,
			@NotBlank
			@Pattern(
					regexp = "CKYC_SEARCH|CKYC_DOWNLOAD|CKYC_UPLOAD|AADHAAR_OTP|FACE_CAPTURE|FACE_MATCH",
					message = "consentType is invalid"
			)
			String consentType,
			@NotBlank @Size(max = 20) String consentTextVersion,
			@Size(max = 128) String consentEvidenceHash,
			@NotNull @AssertTrue(message = "consent must be granted") Boolean granted,
			LocalDateTime expiresAt
	) {
	}

	public record DigilockerStart(@NotBlank String subjectId) {
	}

	public record AddSignatory(
			@NotBlank @Size(max = 200) String fullName,
			@Size(max = 100) String designation,
			@Pattern(regexp = "[A-Za-z]{5}[0-9]{4}[A-Za-z]", message = "pan format is invalid") String pan,
			@Pattern(regexp = "[0-9]{4}", message = "aadhaarLast4 must contain four digits") String aadhaarLast4,
			@Size(max = 100) String aadhaarReference,
			@Pattern(regexp = "[0-9]{10}", message = "mobile must contain ten digits") String mobile,
			@Email @Size(max = 254) String email
	) {
	}

	public record RegisterExistingSignatory(@NotBlank @Size(max = 60) String personId) {
	}

	public record CkycSearch(
			@NotBlank String subjectId,
			@NotBlank String consentId,
			@NotBlank
			@Pattern(regexp = "PAN|CKYC", message = "idType must be PAN or CKYC")
			String idType
	) {
	}

	public record CkycDownload(
			@NotBlank String subjectId,
			@NotBlank String consentId,
			@NotBlank String ckycRecordId
	) {
	}

	public record CkycUpload(
			@NotBlank String subjectId,
			@NotBlank String consentId
	) {
	}

	public record AadhaarOtpRequest(
			@NotBlank String subjectId,
			@NotBlank String consentId
	) {
	}

	public record AadhaarOtpVerify(
			@NotBlank String subjectId,
			@NotBlank String transactionId,
			@NotBlank
			@Pattern(regexp = "[0-9]{6}", message = "otp must contain six digits")
			String otp
	) {
	}

	public record FaceSession(
			@NotBlank String subjectId,
			@NotBlank String consentId
	) {
	}
}
