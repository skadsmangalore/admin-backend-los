package com.los.customerPortalResponse;

import java.time.LocalDateTime;

public final class CustomerPortalResponses {
	private CustomerPortalResponses() {
	}

	public record OnboardingStarted(
			String customerId,
			String cbsCustomerId,
			String maskedAccountNumber,
			String maskedEmail,
			String status,
			LocalDateTime linkExpiresAt,
			String message
	) {
	}

	public record OnboardingStatus(
			String customerId,
			String accountStatus,
			String emailStatus,
			LocalDateTime linkExpiresAt,
			LocalDateTime emailAttemptedAt,
			LocalDateTime emailSentAt
	) {
	}

	public record PasswordSetupValidation(
			boolean valid,
			String customerId,
			String customerName,
			String maskedEmail,
			LocalDateTime expiresAt
	) {
	}

	public record PasswordSetupCompleted(String message) {
	}
}
