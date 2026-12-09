package com.los.kycProvider;

import java.time.LocalDateTime;

public interface AadhaarEkycProvider {
	OtpRequestResult requestOtp(OtpRequestCommand command);
	OtpVerifyResult verifyOtp(OtpVerifyCommand command);

	record OtpRequestCommand(
			String caseId,
			String subjectId,
			String aadhaarReference,
			String consentId
	) {
	}

	record OtpRequestResult(
			String providerTransactionId,
			String maskedMobile,
			LocalDateTime expiresAt,
			String providerResponseCode
	) {
	}

	record OtpVerifyCommand(
			String providerTransactionId,
			String otp
	) {
	}

	record OtpVerifyResult(
			boolean verified,
			String uidReference,
			String providerResponseCode
	) {
	}
}
