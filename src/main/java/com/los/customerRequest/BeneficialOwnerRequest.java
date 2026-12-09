package com.los.customerRequest;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Past;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Ownership and control details are specific to the organisation, even for a linked customer. */
public record BeneficialOwnerRequest(
        @NotBlank @Size(max = 200) String name,
        @Size(max = 50) String panOrId,
        @PositiveOrZero @DecimalMax("100.00") @Digits(integer = 3, fraction = 2) BigDecimal sharePercentage,
        @Pattern(regexp = "(?:[0-9]{12}|XXXX-XXXX-[0-9]{4})", message = "owner Aadhaar must be 12 digits or a masked reference") String aadhaar,
        @Past LocalDate dob,
        @Pattern(regexp = "Male|Female|Other|Prefer not to say") String gender,
        @Size(max = 100) String nationality,
        @Size(max = 500) String address,
        @Pattern(regexp = "[0-9]{10}") String mobile,
        @Email @Size(max = 254) String email,
        @PositiveOrZero @DecimalMax("100.00") @Digits(integer = 3, fraction = 2) BigDecimal controlPercentage,
        @Pattern(regexp = "Direct|Indirect|Through Nominee") String natureOfControl,
        @Size(max = 100) String cersaiRegistrationNo,
        @Size(max = 30) String existingCustomerId,
        Boolean isPEP
) implements BeneficialOwnerFields {
}
