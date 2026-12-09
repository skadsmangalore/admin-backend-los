package com.los.customerRequest;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonAlias;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Past;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;

/** All fields are optional to support PATCH. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record CustomerUpdateRequest(
        @Pattern(regexp = "Individual|Organisation", message = "type must be Individual or Organisation")
        String type,

        @Pattern(regexp = "Active|Inactive", message = "status must be Active or Inactive")
        String status,

        @Size(max = 500)
        String statusReason,

        @Pattern(
                regexp = "Consumer App|Web Portal|Branch|Agent/DSA|Employee",
                message = "source is invalid"
        )
        String source,

        @Size(max = 100)
        String consumerAppCustomerId,

        @Size(max = 100)
        String registeredBranch,

        @Pattern(regexp = ".*\\S.*", message = "firstName must not be blank")
        @Size(max = 100)
        String firstName,

        @Size(max = 100)
        String middleName,

        @Size(max = 100)
        String lastName,

        @Past(message = "dob must be in the past")
        LocalDate dob,

        @Pattern(regexp = "Male|Female|Other|Prefer not to say", message = "gender is invalid")
        String gender,

        @Pattern(
                regexp = "[A-Za-z]{5}[0-9]{4}[A-Za-z]",
                message = "pan format is invalid"
        )
        String pan,

        @Pattern(
                regexp = "(?:[0-9]{12}|N/A)",
                message = "aadhaar must contain 12 digits or N/A for an organisation"
        )
        String aadhaar,

        @Pattern(regexp = "[0-9]{10}", message = "mobile must contain exactly 10 digits")
        String mobile,

        @Email
        @Size(max = 254)
        String email,

        @Pattern(regexp = "[0-9]{10}", message = "alternateMobile must contain exactly 10 digits")
        String alternateMobile,

        @Size(max = 100)
        String memberId,

        @Size(max = 100)
        String membershipNumber,

        @Pattern(
                regexp = "Single|Married|Divorced|Widowed|Separated|Other",
                message = "maritalStatus is invalid"
        )
        String maritalStatus,

        @JsonAlias({"fatherSpouseName", "fatherName", "spouseName"})
        @Size(max = 200)
        String fatherOrSpouseName,

        @Size(max = 100)
        String nationality,

        @Size(max = 50)
        String residentialStatus,

        @Min(value = 0, message = "numberOfDependents cannot be negative")
        @Max(value = 99, message = "numberOfDependents cannot exceed 99")
        Integer numberOfDependents,

        @Valid AddressUpdateRequest address,

        // STEP 4 ADDED
        @Valid AddressUpdateRequest currentAddress,

        // STEP 4 ADDED
        @Valid AddressUpdateRequest permanentAddress,

        @Valid EmploymentUpdateRequest employment,
        @Valid FinancialUpdateRequest financial,

        // STEP 4 ADDED
        @Pattern(
                regexp = CustomerValidationPatterns.OCCUPATION_TYPE,
                message = "occupationType is invalid"
        )
        String occupationType,

		@Valid
		OccupationDetailsRequest occupationDetails,

        // STEP 4 ADDED
        @Pattern(
                regexp = "Salary|Business Income|Rental Income|Investment Income|Pension|Agriculture|Other",
                message = "sourceOfIncome is invalid"
        )
        String sourceOfIncome,

        // STEP 4 ADDED
        @PositiveOrZero(message = "annualIncome cannot be negative")
        @Digits(integer = 17, fraction = 2)
        BigDecimal annualIncome,

        // STEP 4 ADDED
        @Valid OrganisationUpdateRequest organisation,

        // STEP 4 ADDED
        @Valid AccountDetailsUpdateRequest accountDetails,

        // STEP 4 ADDED
        @Valid NomineeUpdateRequest nominee,

        // STEP 4 ADDED
        @Pattern(
                regexp = "Not Started|Signed",
                message = "eSignStatus must be Not Started or Signed"
        )
        String eSignStatus,

        // STEP 4 ADDED
        @Valid LocationVerificationUpdateRequest locationVerification,

        @Valid KycDetailsUpdateRequest kycDetails,

        @Email @Size(max = 254) String alternateEmail
) {

    /** Convenience constructor for partial updates that omit personal-detail fields. */
    public CustomerUpdateRequest(
            String type,
            String status,
            String statusReason,
            String source,
            String consumerAppCustomerId,
            String registeredBranch,
            LocalDate dob,
            String gender,
            String aadhaar,
            String mobile,
            String email,
            AddressUpdateRequest address,
            AddressUpdateRequest currentAddress,
            AddressUpdateRequest permanentAddress,
            EmploymentUpdateRequest employment,
            FinancialUpdateRequest financial,
            String occupationType,
            String sourceOfIncome,
            BigDecimal annualIncome,
            OrganisationUpdateRequest organisation,
            AccountDetailsUpdateRequest accountDetails,
            NomineeUpdateRequest nominee,
            String eSignStatus,
            LocationVerificationUpdateRequest locationVerification,
            KycDetailsUpdateRequest kycDetails
    ) {
        this(
                type, status, statusReason, source, consumerAppCustomerId, registeredBranch,
                null, null, null, dob, gender, null, aadhaar, mobile, email,
                null, null, null, null, null, null, null, null,
                address, currentAddress, permanentAddress, employment, financial,
                occupationType, null, sourceOfIncome, annualIncome, organisation, accountDetails,
                nominee, eSignStatus, locationVerification, kycDetails, null
        );
    }
}
