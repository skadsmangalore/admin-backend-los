package com.los.customerPortalServiceImpl;

public record CustomerPasswordSetupMailEvent(
		String tokenId,
		String email,
		String customerName,
		String cbsCustomerId,
		String rawToken
) {
}
