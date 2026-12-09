package com.los.customerRequest;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Optional employment fields used only by customer PATCH requests. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record EmploymentUpdateRequest(
        @Pattern(
                regexp = "Salaried|Self-Employed|Business|Professional|Pensioner|Other",
                message = "employment type is invalid"
        )
        String type,
        @Pattern(regexp = ".*\\S.*", message = "employerOrBusinessName must not be blank")
        @Size(max = 200) String employerOrBusinessName,
        @Size(max = 200) String designationOrBusinessType,
        @PastOrPresent(message = "employment startDate cannot be in the future") LocalDate startDate,
        @Size(max = 100) String employeeId,
        @Size(max = 100) String department,
        @PositiveOrZero(message = "existingEmployerLoans cannot be negative")
        @Digits(integer = 17, fraction = 2) BigDecimal existingEmployerLoans,
        @Pattern(regexp = "Yes|No", message = "hasExistingLoans must be Yes or No") String hasExistingLoans
) {
    public EmploymentUpdateRequest(String type, String employerOrBusinessName, String designationOrBusinessType, LocalDate startDate, String employeeId, String department, BigDecimal existingEmployerLoans) {
        this(type, employerOrBusinessName, designationOrBusinessType, startDate, employeeId, department, existingEmployerLoans, null);
    }
}
