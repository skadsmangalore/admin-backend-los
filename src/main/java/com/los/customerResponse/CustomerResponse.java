package com.los.customerResponse;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.util.List;

public record CustomerResponse(
		String id,
		String type,
		String status,
		String statusReason,
		LocalDate statusChangedDate,
		String statusChangedBy,
		String source,
		String consumerAppCustomerId,
		String registeredBranch,
		LocalDateTime createdAt,
		String createdBy,
		LocalDateTime updatedAt,
		String updatedBy,
		String name,
		String firstName,
		String middleName,
		String lastName,
		LocalDate dob,
		String gender,
		String pan,
		String aadhaar,
		String mobile,
		String email,
		String alternateMobile,
		String alternateEmail,
		String memberId,
		String membershipNumber,
		String maritalStatus,
		@JsonProperty("fatherSpouseName") String fatherOrSpouseName,
		String nationality,
		String residentialStatus,
		Integer numberOfDependents,
		AddressResponse address,

		// STEP 3 ADDED
		AddressResponse currentAddress,

		// STEP 3 ADDED
		AddressResponse permanentAddress,

		EmploymentResponse employment,
		FinancialResponse financial,

		// STEP 3 ADDED
		String occupationType,
		OccupationDetailsResponse occupationDetails,
		String sourceOfIncome,
		BigDecimal annualIncome,
		OrganisationResponse organisation,
		AccountDetailsResponse accountDetails,
		NomineeResponse nominee,
		String eSignStatus,
		LocationVerificationResponse locationVerification,

		String kycStatus,
		KycDetailsResponse kycDetails,
		List<CustomerDocumentResponse> documents,
		List<ActivityResponse> activity
) {

	public record AddressResponse(
			String type,
			String line1,
			String line2,
			String city,
			String district,
			String state,
			String country,
			String pincode
	) {
	}

	public record EmploymentResponse(
			String type,
			String employerOrBusinessName,
			String designationOrBusinessType,
			LocalDate startDate,
			String employeeId,
			String department,
			BigDecimal existingEmployerLoans,
			String hasExistingLoans
	) {
	}

	public record FinancialResponse(
			BigDecimal monthlyNetIncome,
			BigDecimal otherMonthlyIncome,
			BigDecimal existingMonthlyObligations
	) {
	}

	public record OccupationDetailsResponse(
			String practiceName,
			String natureOfWork,
			LocalDate selfEmployedStartDate,
			String profession,
			String practiceOrgName,
			Integer yearsInProfession,
			String agricultureType,
			String landOwnershipType,
			BigDecimal landArea,
			String landAreaUnit,
			Integer yearsInAgriculture,
			String institutionName,
			String courseProgram,
			String expectedGraduationYear,
			String previousOccupation,
			String previousEmployer,
			String pensionType,
			String occupationDescription
	) {
	}

	// STEP 3 ADDED
	public record OrganisationResponse(
			String entityName,
			String operationType,
			String constitution,
			String mcaRegistrationNo,
			String industryType,
			BigDecimal annualTurnover,
			String gstin,
			List<BeneficialOwnerResponse> beneficialOwners,
			String tradeName,
			String countryOfIncorporation,
			String stateOfRegistration,
			Integer yearsInBusiness,
			Integer numberOfEmployees,
			String cin,
			String llpin,
			String tanNumber,
			String udyamRegistrationNo,
			String subIndustry,
			String productsServices,
			String operatingLocations,
			String businessDescription,
			BigDecimal annualRevenue,
			BigDecimal annualProfit,
			BigDecimal netWorth,
			BigDecimal existingDebt,
			String primaryContactName,
			String primaryContactDesignation,
			List<KeyPersonResponse> keyPersons,
			String authorisedSignatory,
			List<AuthorizedSignatoryResponse> authorizedSignatories
	) {
	}

	public record KeyPersonResponse(
			String personId,
			String existingCustomerId,
			String name,
			String role,
			String designation,
			String pan,
			String aadhaar,
			LocalDate dob,
			String gender,
			String nationality,
			String address,
			String mobile,
			String email,
			String din,
			BigDecimal ownershipPercentage,
			LocalDate dateOfAppointment,
			String kycStatus
	) {
	}

	// STEP 3 ADDED
	public record BeneficialOwnerResponse(
			String name,
			String panOrId,
			BigDecimal sharePercentage,
			String aadhaar,
			LocalDate dob,
			String gender,
			String nationality,
			String address,
			String mobile,
			String email,
			BigDecimal controlPercentage,
			String natureOfControl,
			String cersaiRegistrationNo,
			String existingCustomerId,
			String kycStatus,
			Boolean isPEP,
			String ownerId
	) {
	}

	public record AuthorizedSignatoryResponse(
			String personId,
			String existingCustomerId,
			String name,
			String designation,
			String pan,
			String aadhaar,
			String mobile,
			String email,
			String authorityType,
			String signingAuthority,
			String scopeOfAuthority,
			String boardResolutionRef,
			java.time.LocalDate effectiveDate,
			java.time.LocalDate expiryDate,
			String kycStatus
	) {
	}

	// STEP 3 ADDED
	public record AccountDetailsResponse(
			String branchName,
			String branchId,
			String ifscCode,
			String accountType,
			String holdingType
	) {
	}

	// STEP 3 ADDED
	public record NomineeResponse(
			String name,
			String relationship
	) {
	}

	// STEP 3 ADDED
	public record LocationVerificationResponse(
			Boolean verified,
			BigDecimal latitude,
			BigDecimal longitude,
			OffsetDateTime checkedAt,
			String note
	) {
	}

	public record KycDetailsResponse(
			LocalDate verificationDate,
			String verificationSource,
			String referenceNumber,
			String remarks
	) {
	}

	public record ActivityResponse(
			String id,
			LocalDateTime date,
			String description,
			String actor
	) {
	}
}
