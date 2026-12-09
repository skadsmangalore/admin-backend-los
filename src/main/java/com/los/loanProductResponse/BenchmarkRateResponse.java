package com.los.loanProductResponse;

import java.math.BigDecimal;

public record BenchmarkRateResponse(
        String benchmarkName,
        String displayName,
        BigDecimal benchmarkRate
) {
}
