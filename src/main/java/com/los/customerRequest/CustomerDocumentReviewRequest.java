package com.los.customerRequest;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record CustomerDocumentReviewRequest(
		@NotBlank
		@Pattern(
				regexp = "Verified|Rejected",
				message = "status must be Verified or Rejected"
		)
		String status,

		@Size(max = 1000)
		String remarks
) {
}
