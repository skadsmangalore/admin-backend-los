package com.los.customerRequest;

import jakarta.validation.constraints.Pattern;

public record CustomerIdentityAvailabilityRequest(
        @Pattern(regexp = "[A-Za-z]{5}[0-9]{4}[A-Za-z]", message = "pan format is invalid") String pan,
        @Pattern(regexp = "[0-9]{12}", message = "aadhaar must contain 12 digits") String aadhaar) {
}
