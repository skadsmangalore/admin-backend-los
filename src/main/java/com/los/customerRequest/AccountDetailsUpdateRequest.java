package com.los.customerRequest;

import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Optional account fields used only by customer PATCH requests. */
public record AccountDetailsUpdateRequest(
		@Pattern(regexp = ".*\\S.*", message = "account branchName must not be blank")
		@Size(max = 100)
		String branchName,

		@Pattern(regexp = ".*\\S.*", message = "account branchId must not be blank")
		@Size(max = 50)
		String branchId,

		@Pattern(
				regexp = "^[A-Z]{4}0[A-Z0-9]{6}$",
				message = "IFSC code must contain 4 letters, 0, and 6 alphanumeric characters"
		)
		@Size(min = 11, max = 11)
		String ifscCode,

		@Pattern(
				regexp = "Savings|Current|Overdraft|Cash Credit",
				message = "accountType is invalid"
		)
		String accountType,

		@Pattern(
				regexp = "Single|Joint",
				message = "holdingType must be Single or Joint"
		)
		String holdingType
) {
}
