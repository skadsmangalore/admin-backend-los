package com.los.kycException;

public class KycProviderUnavailableException extends RuntimeException {
	private final String provider;

	public KycProviderUnavailableException(String provider) {
		super(provider + " provider is not configured");
		this.provider = provider;
	}

	public String getProvider() {
		return provider;
	}
}
