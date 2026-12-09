package com.los.kycProvider;

import com.los.kycException.KycProviderUnavailableException;

public class UnconfiguredAadhaarEkycProvider implements AadhaarEkycProvider {
	@Override
	public OtpRequestResult requestOtp(OtpRequestCommand command) {
		throw new KycProviderUnavailableException("Aadhaar eKYC");
	}

	@Override
	public OtpVerifyResult verifyOtp(OtpVerifyCommand command) {
		throw new KycProviderUnavailableException("Aadhaar eKYC");
	}
}
