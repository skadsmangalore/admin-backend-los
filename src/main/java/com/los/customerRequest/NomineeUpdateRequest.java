package com.los.customerRequest;

import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Optional nominee fields used only by customer PATCH requests. */
public record NomineeUpdateRequest(
		@Pattern(regexp = ".*\\S.*", message = "nominee name must not be blank")
		@Size(max = 200)
		String name,

		@Pattern(
				regexp = "Spouse|Father|Mother|Son|Daughter|Brother|Sister|Other",
				message = "nominee relationship is invalid"
		)
		String relationship
) {
}
