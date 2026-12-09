package com.los.customerPortalRequest;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public final class CustomerPortalRequests {
	private CustomerPortalRequests() {
	}

	public record StartOnboarding(
			@NotBlank @Size(max = 100) String cbsCustomerId,
			@Size(max = 30) String accountNumber,
			@Email @Size(max = 254) String loginEmail
	) {
	}

	public record ValidatePasswordSetup(
			@NotBlank @Size(max = 200) String token,
			@NotBlank @Size(max = 100) String customerId
	) {
	}

	public record CompletePasswordSetup(
			@NotBlank @Size(max = 200) String token,
			@NotBlank @Size(max = 100) String customerId,
			@NotBlank
			@Size(min = 8, max = 72)
			@Pattern(
					regexp = "^(?=.*[A-Z])(?=.*[a-z])(?=.*[0-9])(?=.*[!@#$%^&*]).+$",
					message = "Password must include uppercase, lowercase, number and special character (!@#$%^&*)"
			)
			String newPassword,
			@NotBlank @Size(min = 8, max = 72) String confirmPassword
	) {
	}
}
