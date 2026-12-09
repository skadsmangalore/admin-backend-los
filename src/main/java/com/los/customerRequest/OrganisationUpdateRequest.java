package com.los.customerRequest;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.List;

/** Optional organisation fields used only by customer PATCH requests. */
public record OrganisationUpdateRequest(
		@Pattern(regexp = ".*\\S.*", message = "organisation entityName must not be blank")
		@Size(max = 200)
		String entityName,

		@Pattern(
				regexp = "Single|Joint|Either or Survivor|Any One or Survivor|All Jointly",
				message = "organisation operationType is invalid"
		)
		String operationType,

		@Pattern(
				regexp = "Proprietorship|Partnership|LLP|Private Limited|Public Limited|Trust|Society|HUF|Government|Other",
				message = "organisation constitution is invalid"
		)
		String constitution,

		@Size(
				min = 21,
				max = 21,
				message = "mcaRegistrationNo must contain exactly 21 characters"
		)
		@Pattern(regexp = ".*\\S.*", message = "mcaRegistrationNo must not be blank")
		String mcaRegistrationNo,

		@Pattern(regexp = ".*\\S.*", message = "industryType must not be blank")
		@Size(max = 100)
		String industryType,

		@PositiveOrZero(message = "annualTurnover cannot be negative")
		@Digits(integer = 17, fraction = 2)
		BigDecimal annualTurnover,

		@Pattern(
				regexp = "[0-9]{2}[A-Z]{5}[0-9]{4}[A-Z][1-9A-Z]Z[0-9A-Z]",
				message = "gstin format is invalid"
		)
		String gstin,

		@Valid
		List<BeneficialOwnerUpdateRequest> beneficialOwners,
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
		@Positive @Digits(integer = 17, fraction = 2) BigDecimal annualRevenue,
		@Positive @Digits(integer = 17, fraction = 2) BigDecimal annualProfit,
		@Positive @Digits(integer = 17, fraction = 2) BigDecimal netWorth,
		@PositiveOrZero @Digits(integer = 17, fraction = 2) BigDecimal existingDebt,
		@Size(max = 200) String primaryContactName,
		@Size(max = 100) String primaryContactDesignation,
		@Valid List<KeyPersonRequest> keyPersons,
		@Pattern(regexp = "Yes|No", message = "authorisedSignatory must be Yes or No") String authorisedSignatory,
		@Valid List<AuthorizedSignatoryRequest> authorizedSignatories
) {
	public OrganisationUpdateRequest(
			String entityName, String operationType, String constitution,
			String mcaRegistrationNo, String industryType, BigDecimal annualTurnover,
			String gstin, List<BeneficialOwnerUpdateRequest> beneficialOwners) {
		this(entityName, operationType, constitution, mcaRegistrationNo, industryType,
				annualTurnover, gstin, beneficialOwners, null, null, null, null, null,
				null, null, null, null, null, null, null, null, null, null, null,
				null, null, null, null, null, null);
	}
}
