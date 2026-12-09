package com.los.customerRequest;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import jakarta.validation.constraints.NotBlank;

import java.time.LocalDate;

/** Customer registration fields for an organisation authorised signatory. */
public record AuthorizedSignatoryRequest(
        @Size(max = 40) String personId,
        @Size(max = 30) String existingCustomerId,
        @NotBlank @Size(max = 200) String name,
        @Size(max = 100) String designation,
        @Pattern(regexp = "[A-Za-z]{5}[0-9]{4}[A-Za-z]") String pan,
        @Pattern(regexp = "(?:[0-9]{12}|XXXX-XXXX-[0-9]{4})") String aadhaar,
        @Pattern(regexp = "[0-9]{10}") String mobile,
        @Email @Size(max = 254) String email,
        @Size(max = 100) String authorityType,
        @Size(max = 100) String signingAuthority,
        @Size(max = 500) String scopeOfAuthority,
        @Size(max = 200) String boardResolutionRef,
        LocalDate effectiveDate,
        LocalDate expiryDate
) {
}
