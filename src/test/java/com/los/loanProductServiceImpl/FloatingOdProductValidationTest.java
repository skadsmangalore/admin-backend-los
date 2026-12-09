package com.los.loanProductServiceImpl;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.los.loanProductEntity.LoanBenchmarkRate;
import com.los.loanProductEntity.LoanProduct;
import com.los.loanProductRepository.LoanBenchmarkRateRepository;
import com.los.loanProductRepository.LoanProductRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockMakers;
import java.math.BigDecimal;
import java.util.Optional;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import org.mockito.ArgumentCaptor;

class FloatingOdProductValidationTest {
    private final ObjectMapper mapper = new ObjectMapper();
    private LoanProductRepository products;
    private LoanBenchmarkRateRepository benchmarks;
    private LoanProductServiceImpl service;
    @BeforeEach void setup() {
        products=mock(LoanProductRepository.class,withSettings().mockMaker(MockMakers.PROXY));
        benchmarks=mock(LoanBenchmarkRateRepository.class,withSettings().mockMaker(MockMakers.PROXY));
        when(products.saveAndFlush(any(LoanProduct.class))).thenAnswer(call->call.getArgument(0));
        LoanBenchmarkRate rate=new LoanBenchmarkRate(); rate.setBenchmarkName("REPO_RATE"); rate.setBenchmarkRate(new BigDecimal("7.00"));
        when(benchmarks.findById("REPO_RATE")).thenReturn(Optional.of(rate));
        service=new LoanProductServiceImpl(products,benchmarks,mapper);
    }
    private ObjectNode floating() {
        var input=mapper.createObjectNode().put("productCode","ODTEST").put("productName","Test OD")
            .put("categoryGroup","OTHERS").put("category","OD").put("minimumAmount",100000)
            .put("maximumAmount",500000).put("minimumAge",18).put("maximumAge",65)
            .put("effectiveFrom","2026-01-01").put("effectiveTo","2028-01-01")
            .put("interestApplicable",true).put("interestType","Floating").put("interestRateType","Fixed Rate")
            .put("interestRateSource","REPO_RATE").put("spreadRate","2").put("interestRate","9");
        input.putArray("availabilityBranches").add("HO-0001"); input.putArray("customerType").add("INDIVIDUAL");
        return input;
    }
    @Test void floatingOdMustMatchAuthoritativeBenchmarkAndSpread() {
        assertEquals(0,new BigDecimal("9").compareTo(new BigDecimal(service.create(floating(),"admin").path("interestRate").asText())));
        var invalid=floating().put("interestRate","8");
        assertTrue(assertThrows(IllegalArgumentException.class,()->service.create(invalid,"admin")).getMessage().toLowerCase().contains("benchmark"));
    }
    @Test void missingBenchmarkOrSpreadIsRejected() {
        var unknown=floating().put("interestRateSource","UNKNOWN");
        assertThrows(IllegalArgumentException.class,()->service.create(unknown,"admin"));
        var missing=floating(); missing.remove("spreadRate");
        assertThrows(IllegalArgumentException.class,()->service.create(missing,"admin"));
    }
    @Test void changedBenchmarkRequiresRefreshingTheProductBeforeSave() {
        var rate=new LoanBenchmarkRate(); rate.setBenchmarkName("REPO_RATE"); rate.setBenchmarkRate(new BigDecimal("8"));
        when(benchmarks.findById("REPO_RATE")).thenReturn(Optional.of(rate));
        assertThrows(IllegalArgumentException.class,()->service.create(floating(),"admin"));
        assertEquals(0,new BigDecimal("10").compareTo(new BigDecimal(service.create(floating().put("interestRate","10"),"admin").path("interestRate").asText())));
    }
    @Test void fetchingApprovedProductUsesLatestBenchmarkForNewApplications() throws Exception {
        service.create(floating(),"admin");
        var captor=ArgumentCaptor.forClass(LoanProduct.class);
        verify(products).saveAndFlush(captor.capture());
        var stored=captor.getValue();
        when(products.findById(stored.getId())).thenReturn(Optional.of(stored));
        var newRate=new LoanBenchmarkRate(); newRate.setBenchmarkName("REPO_RATE"); newRate.setBenchmarkRate(new BigDecimal("8"));
        when(benchmarks.findById("REPO_RATE")).thenReturn(Optional.of(newRate));
        assertEquals(0,new BigDecimal("10").compareTo(new BigDecimal(service.get(stored.getId()).path("interestRate").asText())));
        assertEquals(0,new BigDecimal("9").compareTo(new BigDecimal(new ObjectMapper().readTree(stored.getConfigJson()).path("interestRate").asText())));
        when(benchmarks.findById("REPO_RATE")).thenReturn(Optional.empty());
        assertTrue(service.get(stored.getId()).path("interestRate").isNull());
    }
    @Test void floatingOdSlabsMustUseVerifiedBenchmarkAndSpread() {
        var input=floating().put("interestRateType","Slab Based");
        var slab=input.putArray("slabInterestRates").addObject().put("fromAmount",100000).put("toAmount",500000)
            .put("benchmark","REPO_RATE").put("benchmarkRate",7).put("spread",2).put("interestRate",9).put("rate",5);
        assertNotNull(service.create(input,"admin"));
        slab.put("interestRate",8);
        assertThrows(IllegalArgumentException.class,()->service.create(input,"admin"));
    }
    @Test void odAgainstFdDoesNotRequireABenchmarkAndRequiresAnFdSpread() {
        var input=floating().put("odFacility","OD against FD").put("odDrawingPowerBasis","FD Value")
            .put("odFdSpreadPercent","2");
        var existingSettings=service.create(input,"admin");
        assertTrue(existingSettings.path("interestRateSource").asText("").isEmpty());
        assertTrue(existingSettings.path("spreadRate").isNull());
        input.remove(java.util.List.of("interestRateSource","spreadRate","interestRate"));
        assertNotNull(service.create(input,"admin"));
        input.remove("odFdSpreadPercent");
        assertThrows(IllegalArgumentException.class,()->service.create(input,"admin"));
    }
}
