package com.los.loanProductService;

import com.fasterxml.jackson.databind.JsonNode;
import com.los.loanProductResponse.BenchmarkRateResponse;

import java.math.BigDecimal;
import java.util.List;

public interface LoanProductService {
    List<JsonNode> list();
    JsonNode get(String id);
    JsonNode create(JsonNode request, String actor);
    JsonNode update(String id, JsonNode request, String actor);
    JsonNode setEnabled(String id, boolean enabled, Long version, String actor);
    JsonNode approve(String id, String actor);
    JsonNode reject(String id, String remarks, String actor);
    void delete(String id);
    List<BenchmarkRateResponse> benchmarks();
    BenchmarkRateResponse updateBenchmark(String name, BigDecimal rate, String actor);
}
