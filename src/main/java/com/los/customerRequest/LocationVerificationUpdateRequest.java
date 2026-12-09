package com.los.customerRequest;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

/** Optional location-verification fields used only by customer PATCH requests. */
public record LocationVerificationUpdateRequest(
		Boolean verified,

		@DecimalMin(value = "-90.0", message = "latitude cannot be less than -90")
		@DecimalMax(value = "90.0", message = "latitude cannot be greater than 90")
		BigDecimal latitude,

		@DecimalMin(value = "-180.0", message = "longitude cannot be less than -180")
		@DecimalMax(value = "180.0", message = "longitude cannot be greater than 180")
		BigDecimal longitude,

		OffsetDateTime checkedAt,

		@Size(max = 1000)
		String note
) {
}
