package com.los.loanProductRequest;

import jakarta.validation.constraints.NotNull;

public record ProductAvailabilityRequest(@NotNull Boolean isEnabled, Long version) {
}
