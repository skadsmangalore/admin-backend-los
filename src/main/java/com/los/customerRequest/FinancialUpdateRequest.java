package com.los.customerRequest;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.PositiveOrZero;

import java.math.BigDecimal;

/** Optional financial fields used only by customer PATCH requests. */
public record FinancialUpdateRequest(
        @PositiveOrZero @Digits(integer = 17, fraction = 2) BigDecimal monthlyNetIncome,
        @PositiveOrZero @Digits(integer = 17, fraction = 2) BigDecimal otherMonthlyIncome,
        @PositiveOrZero @Digits(integer = 17, fraction = 2) BigDecimal existingMonthlyObligations
) {
}
