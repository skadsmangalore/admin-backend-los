package com.los.kycProvider;

import com.los.kycException.KycProviderUnavailableException;

public class UnconfiguredFaceVerificationProvider implements FaceVerificationProvider {
	@Override
	public SessionResult createSession(SessionCommand command) {
		throw new KycProviderUnavailableException("Face verification");
	}

	@Override
	public VerificationResult getVerificationResult(String providerTransactionId) {
		throw new KycProviderUnavailableException("Face verification");
	}
}
