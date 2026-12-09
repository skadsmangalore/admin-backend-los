package com.los.loanProductRequest;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

public record BenchmarkRateUpdateRequest(
        @NotNull(message = "benchmarkRate is required")
        @DecimalMin(value = "0.0", message = "benchmarkRate cannot be negative")
        @DecimalMax(value = "100.0", message = "benchmarkRate cannot exceed 100")
        BigDecimal benchmarkRate
) {
}
