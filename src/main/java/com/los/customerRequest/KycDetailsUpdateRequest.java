package com.los.customerRequest;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.validation.constraints.Size;

/** Optional KYC detail fields used only by customer PATCH requests. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record KycDetailsUpdateRequest(
        @Size(max = 100) String verificationSource,
        @Size(max = 1000) String remarks
) {
}
