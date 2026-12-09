package com.los.branchResponse;

import java.time.LocalDate;

public record BranchResponse(
		Long id,
		String type,
		String branchId,
		String bankName,

		String branchName,

		String ifscCode,
		String location,
		String branchContact,
		String branchEmail,
		String managerName,
		String managerEmail,
		String contactNumber,
		String operatingHours,
		LocalDate dateOpened,
		String status,
		String fullAddress,
		String city,
		String state,
		String pincode,
		String country
) {
}
