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

/** An individual and their role in an organisation. Identity is resolved from the linked customer when supplied. */
public record KeyPersonRequest(
        @Size(max = 60) String personId,
        @Size(max = 30) String existingCustomerId,
        @NotBlank @Size(max = 200) String name,
        @NotBlank @Size(max = 100) String role,
        @Size(max = 100) String designation,
        @Pattern(regexp = "[A-Za-z]{5}[0-9]{4}[A-Za-z]", message = "key person PAN format is invalid") String pan,
        @Pattern(regexp = "(?:[0-9]{12}|XXXX-XXXX-[0-9]{4})", message = "key person Aadhaar must be 12 digits or a masked reference") String aadhaar,
        @Past LocalDate dob,
        @Pattern(regexp = "Male|Female|Other|Prefer not to say") String gender,
        @Size(max = 100) String nationality,
        @Size(max = 500) String address,
        @Pattern(regexp = "[0-9]{10}") String mobile,
        @Email @Size(max = 254) String email,
        @Size(max = 30) String din,
        @PositiveOrZero @DecimalMax("100.00") @Digits(integer = 3, fraction = 2) BigDecimal ownershipPercentage,
        LocalDate dateOfAppointment
) {
}
