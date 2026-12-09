package com.los.kycResponse;

import java.time.LocalDateTime;

public record KycProviderResponse(
		String operation,
		String status,
		String transactionId,
		String providerReference,
		String maskedValue,
		LocalDateTime expiresAt
) {
}
