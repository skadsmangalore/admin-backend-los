package com.los.branchRequest;

import jakarta.validation.constraints.*;
import java.time.LocalDate;

public record BranchCreateRequest(
		@NotBlank @Pattern(regexp = "Head Office|Sub Branch", message = "type must be Head Office or Sub Branch") String type,
		@NotBlank @Size(max = 50) String branchId, @NotBlank @Size(max = 200) String bankName,
		@Size(max = 200) String branchName,
		@NotBlank
		@Size(min = 11, max = 11, message = "ifscCode must contain exactly 11 characters")
		@Pattern(
				regexp = "^[A-Z]{4}0[A-Z0-9]{6}$",
				message = "ifscCode must contain 4 letters, 0, and 6 alphanumeric characters"
		)
		String ifscCode,
		@NotBlank @Size(max = 300) String location,
		@NotBlank @Pattern(regexp = "[0-9]{10}", message = "branchContact must be a 10-digit number") String branchContact,
		@NotBlank @Email @Size(max = 254) String branchEmail, @NotBlank @Size(max = 200) String managerName,
		@NotBlank @Email @Size(max = 254) String managerEmail,
		@NotBlank @Size(min = 8, max = 72) String managerPassword,
		@NotBlank @Pattern(regexp = "[0-9]{10}", message = "contactNumber must be a 10-digit number") String contactNumber,
		@NotBlank @Size(max = 100) String operatingHours, @NotNull LocalDate dateOpened,

		@NotBlank @Size(max = 500) String fullAddress,

		@NotBlank @Size(max = 100) String city,

		@NotBlank @Size(max = 100) String state,

		@NotBlank @Pattern(regexp = "[0-9]{6}", message = "Pincode must be a 6-digit number") String pincode,

		@NotBlank @Size(max = 100) String country) {
}
