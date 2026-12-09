package com.los.customerRequest;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Occupation-specific information sent by the customer-creation frontend.
 * Fields are structurally optional because the applicable subset depends on
 * occupationType; CustomerServiceImpl enforces those conditional requirements.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record OccupationDetailsRequest(
		@Size(max = 200)
		String practiceName,

		@Size(max = 200)
		String natureOfWork,

		@PastOrPresent(message = "selfEmployedStartDate cannot be in the future")
		LocalDate selfEmployedStartDate,

		@Pattern(
				regexp = "Doctor|Lawyer|Chartered Accountant|Architect|Consultant|Engineer|Other",
				message = "profession is invalid"
		)
		String profession,

		@Size(max = 200)
		String practiceOrgName,

		@Min(value = 0, message = "yearsInProfession cannot be negative")
		@Max(value = 100, message = "yearsInProfession cannot exceed 100")
		Integer yearsInProfession,

		@Pattern(
				regexp = "Crop Farming|Horticulture|Dairy|Poultry|Fisheries|Mixed Agriculture|Other",
				message = "agricultureType is invalid"
		)
		String agricultureType,

		@Pattern(
				regexp = "Owned|Leased|Family Owned|Other",
				message = "landOwnershipType is invalid"
		)
		String landOwnershipType,

		@PositiveOrZero(message = "landArea cannot be negative")
		@Digits(integer = 8, fraction = 4)
		BigDecimal landArea,

		@Pattern(regexp = "Acres|Hectares", message = "landAreaUnit is invalid")
		String landAreaUnit,

		@Min(value = 0, message = "yearsInAgriculture cannot be negative")
		@Max(value = 100, message = "yearsInAgriculture cannot exceed 100")
		Integer yearsInAgriculture,

		@Size(max = 200)
		String institutionName,

		@Size(max = 200)
		String courseProgram,

		@Pattern(regexp = "[0-9]{4}", message = "expectedGraduationYear must contain 4 digits")
		String expectedGraduationYear,

		@Size(max = 200)
		String previousOccupation,

		@Size(max = 200)
		String previousEmployer,

		@Pattern(
				regexp = "Government Pension|Private Pension|Family Pension|Other",
				message = "pensionType is invalid"
		)
		String pensionType,

		@Size(max = 500)
		String occupationDescription
) {
}
