package com.los.loanProductController;

import com.fasterxml.jackson.databind.JsonNode;
import com.los.loanProductRequest.BenchmarkRateUpdateRequest;
import com.los.loanProductRequest.ProductAvailabilityRequest;
import com.los.loanProductRequest.RejectLoanProductRequest;
import com.los.loanProductResponse.BenchmarkRateResponse;
import com.los.loanProductService.LoanProductService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/loan-products")
public class LoanProductController {
    private final LoanProductService loanProducts;

    public LoanProductController(LoanProductService loanProducts) {
        this.loanProducts = loanProducts;
    }

    @GetMapping
    public List<JsonNode> list() {
        return loanProducts.list();
    }

    @GetMapping("/benchmarks")
    public List<BenchmarkRateResponse> benchmarks() {
        return loanProducts.benchmarks();
    }

    @PutMapping("/benchmarks/{name}")
    public BenchmarkRateResponse updateBenchmark(
            @PathVariable String name,
            @Valid @RequestBody BenchmarkRateUpdateRequest request
    ) {
        return loanProducts.updateBenchmark(name, request.benchmarkRate(), currentActor());
    }

    @GetMapping("/{id}")
    public JsonNode get(@PathVariable String id) {
        return loanProducts.get(id);
    }

    @PostMapping
    public ResponseEntity<JsonNode> create(@RequestBody JsonNode request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(loanProducts.create(request, currentActor()));
    }

    @PutMapping("/{id}")
    public JsonNode update(@PathVariable String id, @RequestBody JsonNode request) {
        return loanProducts.update(id, request, currentActor());
    }

    @PutMapping("/{id}/availability")
    public JsonNode setAvailability(@PathVariable String id, @Valid @RequestBody ProductAvailabilityRequest request) {
        return loanProducts.setEnabled(id, request.isEnabled(), request.version(), currentActor());
    }

    @PostMapping("/{id}/approve")
    public JsonNode approve(@PathVariable String id) {
        return loanProducts.approve(id, currentActor());
    }

    @PostMapping("/{id}/reject")
    public JsonNode reject(
            @PathVariable String id,
            @Valid @RequestBody RejectLoanProductRequest request
    ) {
        return loanProducts.reject(id, request.remarks(), currentActor());
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable String id) {
        loanProducts.delete(id);
        return ResponseEntity.noContent().build();
    }

    private String currentActor() {
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        return authentication != null && authentication.getName() != null
                ? authentication.getName()
                : "SYSTEM";
    }
}
