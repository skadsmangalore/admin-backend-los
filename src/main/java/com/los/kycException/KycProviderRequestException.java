package com.los.kycException;

/** Safe public error; never retain provider response bodies or credentials. */
public class KycProviderRequestException extends RuntimeException {
	public enum FailureReason {
		GENERIC,
		SOURCE_UNAVAILABLE,
		OTP_VERIFICATION_UNAVAILABLE,
		AUTHENTICATION_UNAVAILABLE,
		MISSING_REFERENCE
	}

	public KycProviderRequestException() {
		super("KYC provider request could not be completed. Please try again or contact support.");
	}

	public KycProviderRequestException(String providerName) {
		this(providerName, FailureReason.GENERIC);
	}

	public KycProviderRequestException(String providerName, FailureReason reason) {
		super(switch (reason) {
			case SOURCE_UNAVAILABLE -> providerName + " service is unavailable. OTP delivery could not be confirmed. Please try later or contact support.";
			case OTP_VERIFICATION_UNAVAILABLE -> providerName + " verification is unavailable (provider HTTP 503). No successful verification was recorded. Please try later or contact support.";
			case AUTHENTICATION_UNAVAILABLE -> providerName + " authentication service is unavailable (provider HTTP 503). The OTP operation could not be completed. Please try later or contact support.";
			case MISSING_REFERENCE -> providerName + " did not return a verification reference. This OTP attempt cannot be verified; contact support before retrying.";
			case GENERIC -> providerName + " provider request could not be completed. Please try again or contact support.";
		});
	}
}
