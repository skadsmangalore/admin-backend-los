package com.los.customerRequest;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonAlias;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Past;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

@JsonIgnoreProperties(ignoreUnknown = true)
public record CustomerCreateRequest(

		@NotBlank
		@Pattern(
				regexp = "Individual|Organisation",
				message = "type must be Individual or Organisation"
		)
		String type,

		@NotBlank
		@Pattern(
				regexp = "Active|Inactive",
				message = "status must be Active or Inactive"
		)
		String status,

		@Size(max = 500)
		String statusReason,

		@NotBlank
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

		@NotNull
		@Past(message = "dob must be in the past")
		LocalDate dob,

		@Pattern(
				regexp = "Male|Female|Other|Prefer not to say",
				message = "gender is invalid"
		)
		String gender,

		@NotBlank
		@Pattern(
				regexp = "[A-Za-z]{5}[0-9]{4}[A-Za-z]",
				message = "pan format is invalid"
		)
		String pan,

		// STEP 2 CHANGED: Organisation creation sends N/A instead of Aadhaar.
		@NotBlank
		@Pattern(
				regexp = "(?:[0-9]{12}|N/A)",
				message = "aadhaar must contain 12 digits or N/A for an organisation"
		)
		String aadhaar,

		@NotBlank
		@Pattern(
				regexp = "[0-9]{10}",
				message = "mobile must contain exactly 10 digits"
		)
		String mobile,

		@NotBlank
		@Email
		@Size(max = 254)
		String email,

		@Pattern(
				regexp = "[0-9]{10}",
				message = "alternateMobile must contain exactly 10 digits"
		)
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

		// Legacy alias. Older clients may send "address" instead of
		// "currentAddress". At least one of them is enforced by the service.
		@Valid
		AddressRequest address,

		// Preferred field for the customer's current address.
		@Valid
		AddressRequest currentAddress,

		// STEP 2 ADDED
		@Valid
		@NotNull
		AddressRequest permanentAddress,

		@Valid
		@NotNull
		EmploymentRequest employment,

		@Valid
		@NotNull
		FinancialRequest financial,

		// STEP 2 ADDED: Individual-only field.
		@Pattern(
				regexp = CustomerValidationPatterns.OCCUPATION_TYPE,
				message = "occupationType is invalid"
		)
		String occupationType,

		@Valid
		OccupationDetailsRequest occupationDetails,

		// STEP 2 ADDED: Individual-only field.
		@Pattern(
				regexp = "Salary|Business Income|Rental Income|Investment Income|Pension|Agriculture|Other",
				message = "sourceOfIncome is invalid"
		)
		String sourceOfIncome,

		// STEP 2 ADDED: Individual-only field.
		@PositiveOrZero(message = "annualIncome cannot be negative")
		@Digits(integer = 17, fraction = 2)
		BigDecimal annualIncome,

		// STEP 2 ADDED: Organisation-only information.
		@Valid
		OrganisationRequest organisation,

		// STEP 2 ADDED: Required for both customer types.
		@Valid
		@NotNull
		@JsonAlias("branchDetails")
		AccountDetailsRequest accountDetails,

		// STEP 2 ADDED: Individual-only information.
		@Valid
		NomineeRequest nominee,

		// STEP 2 ADDED
		@NotBlank
		@Pattern(
				regexp = "Not Started|Signed",
				message = "eSignStatus must be Not Started or Signed"
		)
		String eSignStatus,

		// STEP 2 ADDED
		@Valid
		@NotNull
		LocationVerificationRequest locationVerification,

		@Valid
		KycDetailsRequest kycDetails,

		@Email @Size(max = 254) String alternateEmail
) {

	public record AddressRequest(

			@NotBlank
			@Pattern(
					regexp = "Permanent|Current|Office",
					message = "address type is invalid"
			)
			String type,

			@NotBlank
			@Size(max = 300)
			String line1,

			@Size(max = 300)
			String line2,

			@NotBlank
			@Size(max = 100)
			String city,

			@Size(max = 100)
			String district,

			@NotBlank
			@Size(max = 100)
			String state,

			@NotBlank
			@Size(max = 100)
			String country,

			@NotBlank
			@Pattern(
					regexp = "[0-9]{6}",
					message = "pincode must contain exactly 6 digits"
			)
			String pincode
	) {
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record EmploymentRequest(

			@NotBlank
			@Pattern(
					regexp = "Salaried|Self-Employed|Business|Professional|Pensioner|Other",
					message = "employment type is invalid"
			)
			String type,

			@NotBlank
			@Size(max = 200)
			String employerOrBusinessName,

			@Size(max = 200)
			String designationOrBusinessType,

			@PastOrPresent(message = "employment startDate cannot be in the future")
			LocalDate startDate,

			@Size(max = 100)
			String employeeId,

			@Size(max = 100)
			String department,

			@PositiveOrZero(message = "existingEmployerLoans cannot be negative")
			@Digits(integer = 17, fraction = 2)
			BigDecimal existingEmployerLoans,
			@Pattern(regexp = "Yes|No", message = "hasExistingLoans must be Yes or No") String hasExistingLoans
	) {
		public EmploymentRequest(String type, String employerOrBusinessName, String designationOrBusinessType, LocalDate startDate, String employeeId, String department, BigDecimal existingEmployerLoans) {
			this(type, employerOrBusinessName, designationOrBusinessType, startDate, employeeId, department, existingEmployerLoans, null);
		}
	}

	public record FinancialRequest(

			@NotNull
			@PositiveOrZero(message = "monthlyNetIncome cannot be negative")
			@Digits(integer = 17, fraction = 2)
			BigDecimal monthlyNetIncome,

			@NotNull
			@PositiveOrZero(message = "otherMonthlyIncome cannot be negative")
			@Digits(integer = 17, fraction = 2)
			BigDecimal otherMonthlyIncome,

			@PositiveOrZero(message = "existingMonthlyObligations cannot be negative")
			@Digits(integer = 17, fraction = 2)
			BigDecimal existingMonthlyObligations
	) {
	}

	// STEP 2 ADDED
	public record OrganisationRequest(

			@NotBlank
			@Size(max = 200)
			String entityName,

			@Pattern(
					regexp = "Single|Joint|Either or Survivor|Any One or Survivor|All Jointly",
					message = "organisation operationType is invalid"
			)
			String operationType,

			@NotBlank
			@Pattern(
					regexp = "Proprietorship|Partnership|LLP|Private Limited|Public Limited|Trust|Society|HUF|Government|Other",
					message = "organisation constitution is invalid"
			)
			String constitution,

			@NotBlank
			@Size(
					min = 21,
					max = 21,
					message = "mcaRegistrationNo must contain exactly 21 characters"
			)
			String mcaRegistrationNo,

			@NotBlank
			@Size(max = 100)
			String industryType,

			@NotNull
			@PositiveOrZero(message = "annualTurnover cannot be negative")
			@Digits(integer = 17, fraction = 2)
			BigDecimal annualTurnover,

		@NotBlank
		@Pattern(
					regexp = "[0-9]{2}[A-Z]{5}[0-9]{4}[A-Z][1-9A-Z]Z[0-9A-Z]",
					message = "gstin format is invalid"
			)
			String gstin,

		@Valid
			List<BeneficialOwnerRequest> beneficialOwners,

			@Size(max = 200) String tradeName,
			@Size(max = 100) String countryOfIncorporation,
			@Size(max = 100) String stateOfRegistration,
			@PositiveOrZero Integer yearsInBusiness,
			@PositiveOrZero Integer numberOfEmployees,
			@Size(max = 21) String cin,
			@Size(max = 20) String llpin,
			@Size(max = 10) String tanNumber,
			@Size(max = 30) String udyamRegistrationNo,
			@Size(max = 100) String subIndustry,
			@Size(max = 500) String productsServices,
			@Size(max = 500) String operatingLocations,
			@Size(max = 2000) String businessDescription,
			@NotNull @Positive @Digits(integer = 17, fraction = 2) BigDecimal annualRevenue,
			@NotNull @Positive @Digits(integer = 17, fraction = 2) BigDecimal annualProfit,
			@NotNull @Positive @Digits(integer = 17, fraction = 2) BigDecimal netWorth,
			@PositiveOrZero @Digits(integer = 17, fraction = 2) BigDecimal existingDebt,
			@Size(max = 200) String primaryContactName,
		@NotBlank @Size(max = 100) String primaryContactDesignation,
			@Valid @Size(min = 1) List<KeyPersonRequest> keyPersons,
			@Pattern(regexp = "Yes|No", message = "authorisedSignatory must be Yes or No") String authorisedSignatory,
			@Valid List<AuthorizedSignatoryRequest> authorizedSignatories
	) {
	}

	// STEP 2 ADDED
	@JsonIgnoreProperties(ignoreUnknown = true)
	public record AccountDetailsRequest(

			@Pattern(
					regexp = "^$|.*\\S.*",
					message = "account branchName must not be blank when provided"
			)
			@Size(max = 100)
			String branchName,

			@NotBlank
			@Size(max = 50)
			String branchId,

			@NotBlank
			@Pattern(
					regexp = "^[A-Z]{4}0[A-Z0-9]{6}$",
					message = "IFSC code must contain 4 letters, 0, and 6 alphanumeric characters"
			)
			@Size(min = 11, max = 11)
			String ifscCode,

			@Pattern(
					regexp = "Savings|Current|Overdraft|Cash Credit",
					message = "accountType is invalid"
			)
			String accountType,

			@Pattern(
					regexp = "Single|Joint",
					message = "holdingType must be Single or Joint"
			)
			String holdingType
	) {
	}

	// STEP 2 ADDED
	public record NomineeRequest(

			@NotBlank
			@Size(max = 200)
			String name,

			@NotBlank
			@Pattern(
					regexp = "Spouse|Father|Mother|Son|Daughter|Brother|Sister|Other",
					message = "nominee relationship is invalid"
			)
			String relationship
	) {
	}

	// STEP 2 ADDED
	public record LocationVerificationRequest(

			@NotNull
			Boolean verified,

			@DecimalMin(
					value = "-90.0",
					message = "latitude cannot be less than -90"
			)
			@DecimalMax(
					value = "90.0",
					message = "latitude cannot be greater than 90"
			)
			BigDecimal latitude,

			@DecimalMin(
					value = "-180.0",
					message = "longitude cannot be less than -180"
			)
			@DecimalMax(
					value = "180.0",
					message = "longitude cannot be greater than 180"
			)
			BigDecimal longitude,

			// OffsetDateTime accepts the frontend ISO value ending with Z.
			OffsetDateTime checkedAt,

			@Size(max = 1000)
			String note
	) {
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record KycDetailsRequest(

			@Size(max = 100)
			String verificationSource,

			@Size(max = 1000)
			String remarks
	) {
	}
}
