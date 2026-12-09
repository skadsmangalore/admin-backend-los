package com.los.customerRequest;

import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Optional address fields used only by customer PATCH requests. */
public record AddressUpdateRequest(
        @Pattern(regexp = "Permanent|Current|Office", message = "address type is invalid")
        String type,
        @Pattern(regexp = ".*\\S.*", message = "address line1 must not be blank")
        @Size(max = 300) String line1,
        @Size(max = 300) String line2,
        @Pattern(regexp = ".*\\S.*", message = "city must not be blank")
        @Size(max = 100) String city,
        @Size(max = 100) String district,
        @Pattern(regexp = ".*\\S.*", message = "state must not be blank")
        @Size(max = 100) String state,
        @Pattern(regexp = ".*\\S.*", message = "country must not be blank")
        @Size(max = 100) String country,
        @Pattern(regexp = "[0-9]{6}", message = "pincode must contain exactly 6 digits")
        String pincode
) {
}
