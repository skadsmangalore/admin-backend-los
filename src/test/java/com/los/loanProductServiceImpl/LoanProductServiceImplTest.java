package com.los.loanProductServiceImpl;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.los.loanProductEntity.LoanBenchmarkRate;
import com.los.loanProductEntity.LoanProduct;
import com.los.loanProductException.DuplicateLoanProductCodeException;
import com.los.loanProductRepository.LoanBenchmarkRateRepository;
import com.los.loanProductRepository.LoanProductRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.MockMakers;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.withSettings;

class LoanProductServiceImplTest {
    private LoanProductRepository products;
    private LoanBenchmarkRateRepository benchmarks;
    private LoanProductServiceImpl service;
    private ObjectMapper objectMapper;

    @Test void odFdBufferIsValidatedAndLegacyTenureIsCleared() {
        var request=validRequest().put("category","OD").put("odFacility","OD against FD")
            .put("odDrawingPowerBasis","FD Value").put("odBufferDays","7")
            .put("minTenureMonths",12).put("maxTenureMonths",36);
        var created=service.create(request,"admin");
        assertEquals(7,created.path("odBufferDays").asInt());
        assertTrue(created.path("minTenureMonths").isNull());
        assertTrue(created.path("maxTenureMonths").isNull());
        for(String bad:new String[]{"-1","1.5","100000","abc"}) {
            request.put("odBufferDays",bad);
            assertThrows(IllegalArgumentException.class,()->service.create(request,"admin"));
        }
    }

    @Test void demandSecurityTypeFollowsRequiredChoice() {
        var request=validRequest().put("category","DL").put("dlSecurityRequired","YES").put("dlSecurityType","");
        assertThrows(IllegalArgumentException.class,()->service.create(request,"admin"));
        request.put("dlSecurityType","Fixed Deposit");
        assertEquals("Fixed Deposit",service.create(request,"admin").path("dlSecurityType").asText());
        request.put("dlSecurityRequired","NO");
        assertTrue(service.create(request,"admin").path("dlSecurityType").asText("").isEmpty());
        request.put("dlSecurityRequired","MAYBE");
        assertThrows(IllegalArgumentException.class,()->service.create(request,"admin"));
    }

    @Test void lapDocumentSettingsAreSavedAndInvalidChoicesRejected() {
        var input=validRequest().put("category","LAP").put("lapEncumbranceCertificateRequired","YES").put("lapPropertyDocumentRequired","NO").put("lapTaxPaidReceiptRequired","YES");
        var created=service.create(input,"admin");
        assertEquals("YES",created.path("lapEncumbranceCertificateRequired").asText());
        assertEquals("NO",created.path("lapPropertyDocumentRequired").asText());
        assertEquals("YES",created.path("lapTaxPaidReceiptRequired").asText());
        input.put("lapPropertyDocumentRequired","MAYBE");
        assertThrows(IllegalArgumentException.class,()->service.create(input,"admin"));
    }

    @BeforeEach
    void setUp() {
        products = mock(
                LoanProductRepository.class,
                withSettings().mockMaker(MockMakers.PROXY)
        );
        benchmarks = mock(
                LoanBenchmarkRateRepository.class,
                withSettings().mockMaker(MockMakers.PROXY)
        );
        objectMapper = new ObjectMapper();
        service = new LoanProductServiceImpl(products, benchmarks, objectMapper);
        when(products.saveAndFlush(any(LoanProduct.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(benchmarks.save(any(LoanBenchmarkRate.class))).thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    void latestProductFieldsAreStoredAndTheirLimitsValidated() {
        var request = validRequest().put("category", "CROP_LOAN").put("moratorium", "YES")
            .put("moratoriumPeriod", "999").put("cultivationCost", "9999999")
            .put("cropCycleDuration", "999").put("repaymentPriority", "Charges → Interest → Principal");
        var result = service.create(request, "admin");
        assertEquals("9999999", result.path("cultivationCost").asText());
        assertEquals("999", result.path("cropCycleDuration").asText());
        assertEquals("Charges → Interest → Principal", result.path("repaymentPriority").asText());
        for (String field : new String[]{"moratoriumPeriod", "cultivationCost", "cropCycleDuration"}) {
            var invalid = request.deepCopy();
            invalid.put(field, "-1");
            assertThrows(IllegalArgumentException.class, () -> service.create(invalid, "admin"));
            invalid.put(field, field.equals("cultivationCost") ? "10000000" : "1000");
            assertThrows(IllegalArgumentException.class, () -> service.create(invalid, "admin"));
            invalid.put(field, "1.5");
            assertThrows(IllegalArgumentException.class, () -> service.create(invalid, "admin"));
        }
        var education = validRequest().put("category", "EDUCATION_LOAN").put("moratorium", "YES")
            .put("educationMoratoriumType", "Course period").put("gracePeriodAfterCourseMonths", "999");
        assertEquals("999", service.create(education, "admin").path("gracePeriodAfterCourseMonths").asText());
        education.put("gracePeriodAfterCourseMonths", "1000");
        assertThrows(IllegalArgumentException.class, () -> service.create(education, "admin"));
    }

    @Test
    void educationCourseDurationMatchesFrontendAndInterestKeepsDecimals() {
        var request=validRequest().put("category", "EDUCATION_LOAN")
            .put("maximumCourseDurationMonths", "9999").put("interestRate", "8.5");
        var result=service.create(request, "admin");
        assertEquals("9999", result.path("maximumCourseDurationMonths").asText());
        assertEquals("8.5", result.path("interestRate").asText());
        for(String invalid:new String[]{"-1", "10000", "1.5", "abc"}) {
            request.put("maximumCourseDurationMonths",invalid);
            assertThrows(IllegalArgumentException.class,()->service.create(request,"admin"));
        }
    }

    @Test
    void personalLoanMonthlyReducingMethodIsStoredAndReloaded() {
        var request=validRequest().put("category","PERSONAL_LOAN").put("calculationMethod","Reducing Balance / Monthly Reducing");
        var created=service.create(request,"admin");
        ArgumentCaptor<LoanProduct> captor=ArgumentCaptor.forClass(LoanProduct.class);
        verify(products).saveAndFlush(captor.capture());
        var stored=captor.getValue();
        when(products.findById(stored.getId())).thenReturn(Optional.of(stored));
        assertEquals("Reducing Balance / Monthly Reducing",created.path("calculationMethod").asText());
        assertEquals("Reducing Balance / Monthly Reducing",service.get(stored.getId()).path("calculationMethod").asText());
    }

    @Test
    void msmeProductCanBeSavedWithoutIndustrySector() {
        var request=validRequest().put("category","MSME_LOAN");
        request.remove("industrySector");
        var created=service.create(request,"admin");
        assertTrue(created.path("industrySector").isMissingNode() || created.path("industrySector").isNull());
    }

    @Test
    void educationLoanAfterMoratoriumRuleIsStoredAndReloaded() {
        var request=validRequest().put("category","EDUCATION_LOAN").put("moratorium","YES")
            .put("educationMoratoriumType","Course period").put("emiStartRule","After Moratorium");
        var created=service.create(request,"admin");
        ArgumentCaptor<LoanProduct> captor=ArgumentCaptor.forClass(LoanProduct.class);
        verify(products).saveAndFlush(captor.capture());
        var stored=captor.getValue();
        when(products.findById(stored.getId())).thenReturn(Optional.of(stored));
        assertEquals("After Moratorium",created.path("emiStartRule").asText());
        assertEquals("After Moratorium",service.get(stored.getId()).path("emiStartRule").asText());
    }

    @Test
    void vehicleLoanMonthlyReducingMethodIsStoredAndReloaded() {
        var request=validRequest().put("category","VEHICLE_LOAN").put("calculationMethod","Reducing Balance / Monthly Reducing");
        var created=service.create(request,"admin");
        ArgumentCaptor<LoanProduct> captor=ArgumentCaptor.forClass(LoanProduct.class);
        verify(products).saveAndFlush(captor.capture());
        var stored=captor.getValue();
        when(products.findById(stored.getId())).thenReturn(Optional.of(stored));
        assertEquals("Reducing Balance / Monthly Reducing",created.path("calculationMethod").asText());
        assertEquals("Reducing Balance / Monthly Reducing",service.get(stored.getId()).path("calculationMethod").asText());
    }

    @Test
    void latestDemandAndTractorCalculationMethodsAreStored() {
        var demand=validRequest().put("category","DL").put("calculationMethod","Daily Outstanding Principal");
        assertEquals("Daily Outstanding Principal",service.create(demand,"admin").path("calculationMethod").asText());
        var tractor=validRequest().put("category","TRACTOR_LOAN").put("calculationMethod","Reducing Balance / Monthly Reducing");
        assertEquals("Reducing Balance / Monthly Reducing",service.create(tractor,"admin").path("calculationMethod").asText());
    }

    @Test
    void cashCreditSecurityTypeIsStoredAndReloaded() {
        var request=validRequest().put("category","CC").put("secured","YES")
            .put("collateralType","Hypothecation of Stock & Receivables");
        var created=service.create(request,"admin");
        ArgumentCaptor<LoanProduct> captor=ArgumentCaptor.forClass(LoanProduct.class);
        verify(products).saveAndFlush(captor.capture());
        var stored=captor.getValue();
        when(products.findById(stored.getId())).thenReturn(Optional.of(stored));
        assertEquals("Hypothecation of Stock & Receivables",created.path("collateralType").asText());
        assertEquals("Hypothecation of Stock & Receivables",service.get(stored.getId()).path("collateralType").asText());
    }

    @Test
    void dailyOutstandingCalculationMethodIsStoredAndReloaded() {
        var request=validRequest().put("category","CC").put("calculationMethod","Daily Outstanding Balance");
        var created=service.create(request,"admin");
        ArgumentCaptor<LoanProduct> captor=ArgumentCaptor.forClass(LoanProduct.class);
        verify(products).saveAndFlush(captor.capture());
        var stored=captor.getValue();
        when(products.findById(stored.getId())).thenReturn(Optional.of(stored));
        assertEquals("Daily Outstanding Balance",created.path("calculationMethod").asText());
        assertEquals("Daily Outstanding Balance",service.get(stored.getId()).path("calculationMethod").asText());
    }

    @Test
    void flatCalculationMethodIsStoredAndReloaded() {
        var request = validRequest().put("calculationMethod", "Flat");
        var created = service.create(request, "admin");
        ArgumentCaptor<LoanProduct> captor = ArgumentCaptor.forClass(LoanProduct.class);
        verify(products).saveAndFlush(captor.capture());
        var stored = captor.getValue();
        when(products.findById(stored.getId())).thenReturn(Optional.of(stored));
        assertEquals("Flat", created.path("calculationMethod").asText());
        assertEquals("Flat", service.get(stored.getId()).path("calculationMethod").asText());
    }

    @Test
    void newCashCreditOptionsAndOverdraftLimitAreSaved() {
        var cc=validRequest().put("category","CC")
            .put("ccInterestCalculationBasis","Daily Utilized Outstanding").put("repaymentType","Revolving CC");
        var result=service.create(cc,"admin");
        assertEquals("Daily Utilized Outstanding",result.path("ccInterestCalculationBasis").asText());
        assertEquals("Revolving CC",result.path("repaymentType").asText());
        var od=validRequest().put("category","OD").put("odSanctionedLimit","99999999");
        assertEquals("99999999",service.create(od,"admin").path("odSanctionedLimit").asText());
        for(String invalid:new String[]{"100000000","-1","1.5","abc"}) {
            od.put("odSanctionedLimit",invalid);
            assertThrows(IllegalArgumentException.class,()->service.create(od,"admin"));
        }
    }

    @Test
    void existingCashCreditProductUsesMandatoryDrawingPowerWithoutChangingStoredRecord() {
        var stored=storedProduct("APPROVED");
        stored.setCategory("CC");
        var config=validRequest().put("category","CC").put("ccDrawingPowerBasis","Receivables/Book debts")
            .put("ccDrawingPowerApplicable","NO").put("ccBookDebtsConsidered","NO");
        stored.setConfigJson(config.toString());
        when(products.findById(stored.getId())).thenReturn(Optional.of(stored));
        var response=service.get(stored.getId());
        assertEquals("YES",response.path("ccDrawingPowerApplicable").asText());
        assertEquals("YES",response.path("ccBookDebtsConsidered").asText());
        assertTrue(stored.getConfigJson().contains("\"ccDrawingPowerApplicable\":\"NO\""));
    }

    @Test
    void cashCreditNewBasisNamesRequireRelevantMargins() {
        var cc=validRequest().put("category","CC").put("ccDrawingPowerApplicable","YES")
            .put("ccDrawingPowerBasis","Receivables/Book debts").put("ccSanctionedLimit","1000000")
            .put("ccBookDebtsConsidered","YES").put("ccMaxReceivableAgeDays","90");
        assertThrows(IllegalArgumentException.class,()->service.create(cc,"admin"));
        cc.put("ccReceivableMarginPercent","30");
        assertNotNull(service.create(cc,"admin"));
        cc.put("ccDrawingPowerBasis","Stock and Receivables/Book debts ");
        assertThrows(IllegalArgumentException.class,()->service.create(cc,"admin"));
        cc.put("ccStockMarginPercent","25");
        assertNotNull(service.create(cc,"admin"));
        cc.put("ccDrawingPowerBasis","Stock + Receivables - Payable").put("insurancePremiumMode","Annual");
        var created=service.create(cc,"admin");
        assertEquals("Stock + Receivables - Payable",created.path("ccDrawingPowerBasis").asText());
        assertEquals("Annual",created.path("insurancePremiumMode").asText());
        cc.remove("ccStockMarginPercent");
        assertThrows(IllegalArgumentException.class,()->service.create(cc,"admin"));
        cc.put("ccStockMarginPercent","25");
        cc.put("ccDrawingPowerApplicable", "NO");
        assertEquals("YES", service.create(cc,"admin").path("ccDrawingPowerApplicable").asText());
        cc.remove("ccDrawingPowerBasis");
        assertThrows(IllegalArgumentException.class,()->service.create(cc,"admin"));
    }

    @Test
    void cashCreditDrawingPowerRequiresOnlySelectedBasisTerms() {
        var cc=validRequest().put("category","CC").put("ccDrawingPowerApplicable","YES")
            .put("ccDrawingPowerBasis","Stock").put("ccSanctionedLimit","1000000");
        assertThrows(IllegalArgumentException.class,()->service.create(cc,"admin"));
        cc.put("ccStockMarginPercent","25");
        assertEquals("25",service.create(cc,"admin").path("ccStockMarginPercent").asText());
        cc.put("ccDrawingPowerBasis","Receivables").remove("ccStockMarginPercent");
        assertThrows(IllegalArgumentException.class,()->service.create(cc,"admin"));
        cc.put("ccReceivableMarginPercent","30").put("ccBookDebtsConsidered","YES").put("ccMaxReceivableAgeDays","90");
        assertEquals("30",service.create(cc,"admin").path("ccReceivableMarginPercent").asText());
        cc.put("ccBookDebtsConsidered","NO");
        assertEquals("YES",service.create(cc,"admin").path("ccBookDebtsConsidered").asText());
        cc.put("ccDrawingPowerBasis","Stock and Receivables").put("ccBookDebtsConsidered","YES");
        assertThrows(IllegalArgumentException.class,()->service.create(cc,"admin"));
        cc.put("ccStockMarginPercent","25");
        assertNotNull(service.create(cc,"admin"));
    }

    @Test
    void cashCreditAndDemandProductLimitsMatchFrontend() {
        var cc=validRequest().put("category","CC").put("ccSanctionedLimit","99999999").put("ccMaxReceivableAgeDays","999");
        var saved=service.create(cc,"admin");
        assertEquals("99999999",saved.path("ccSanctionedLimit").asText());
        assertEquals("999",saved.path("ccMaxReceivableAgeDays").asText());
        cc.put("ccSanctionedLimit","100000000");
        assertThrows(IllegalArgumentException.class,()->service.create(cc,"admin"));
        cc.put("ccSanctionedLimit","100").put("ccMaxReceivableAgeDays","1000");
        assertThrows(IllegalArgumentException.class,()->service.create(cc,"admin"));
        var dl=validRequest().put("category","DL").put("dlNoticePeriodDays","999");
        assertEquals("999",service.create(dl,"admin").path("dlNoticePeriodDays").asText());
        dl.put("dlNoticePeriodDays","1000");
        assertThrows(IllegalArgumentException.class,()->service.create(dl,"admin"));
    }

    @Test
    void savingMissingSupportedBenchmarksCreatesEachSelectedRate() {
        Map<String, String> names = Map.of(
                "REPO_RATE", "Repo Rate",
                "MCLR", "MCLR",
                "BASE_RATE", "Base Rate",
                "BANK_INTERNAL_RATE", "Bank Internal Rate"
        );
        names.forEach((name, displayName) -> {
            when(benchmarks.findById(name)).thenReturn(Optional.empty());
            var result = service.updateBenchmark(name, new BigDecimal("7.25"), "admin");
            assertEquals(name, result.benchmarkName());
            assertEquals(displayName, result.displayName());
            assertEquals(0, result.benchmarkRate().compareTo(new BigDecimal("7.25")));
        });
    }

    @Test
    void savingExistingBenchmarkUpdatesItsRate() {
        LoanBenchmarkRate existing = new LoanBenchmarkRate();
        existing.setBenchmarkName("REPO_RATE");
        existing.setDisplayName("Repo Rate");
        existing.setBenchmarkRate(new BigDecimal("7"));
        when(benchmarks.findById("REPO_RATE")).thenReturn(Optional.of(existing));

        service.updateBenchmark("REPO_RATE", new BigDecimal("7.25"), "admin");

        assertEquals(0, existing.getBenchmarkRate().compareTo(new BigDecimal("7.25")));
        assertEquals("admin", existing.getUpdatedBy());
    }

    @Test
    void savingUnsupportedBenchmarkIsRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> service.updateBenchmark("OTHER", new BigDecimal("7"), "admin"));
    }

    @Test
    void createStoresCompleteConfigurationAndOwnsWorkflowFields() throws Exception {
        ObjectNode request = validRequest();
        request.put("homeLoanSpecialRule", "FIRST_HOME_ONLY");
        request.putArray("slabInterestRates").addObject().put("fromAmount", "100000")
                .put("toAmount", "500000").put("rate", "8.5");
        request.putArray("chargeScheduleRows").addObject().put("chargeType", "Processing Fee")
                .put("value", "1").put("gstApplicable", "YES");
        request.put("status", "APPROVED");
        request.put("createdBy", "browser-value");
        when(products.existsByProductCodeIgnoreCase("HL001")).thenReturn(false);

        JsonNode response = service.create(request, "maker@example.com");

        ArgumentCaptor<LoanProduct> captor = ArgumentCaptor.forClass(LoanProduct.class);
        verify(products).saveAndFlush(captor.capture());
        LoanProduct stored = captor.getValue();
        JsonNode storedConfig = objectMapper.readTree(stored.getConfigJson());

        assertTrue(stored.getId().startsWith("LP-"));
        assertEquals("HL001", stored.getProductCode());
        assertEquals("PENDING", stored.getStatus());
        assertEquals("maker@example.com", stored.getCreatedBy());
        assertNotNull(stored.getCreatedAt());
        assertEquals("FIRST_HOME_ONLY", storedConfig.path("homeLoanSpecialRule").asText());
        assertTrue(storedConfig.path("availabilityBranches").isArray());
        assertTrue(storedConfig.path("status").isMissingNode());
        assertTrue(storedConfig.path("createdBy").isMissingNode());
        assertEquals("PENDING", response.path("status").asText());
        assertTrue(response.path("isEnabled").asBoolean());
        when(products.findById(stored.getId())).thenReturn(Optional.of(stored));
        JsonNode reloaded = service.get(stored.getId());
        storedConfig.fields().forEachRemaining(field ->
                assertEquals(field.getValue(), reloaded.get(field.getKey()), field.getKey()));
    }

    @Test
    void slabBasedProductRequiresCompleteConsecutiveProductRange() {
        ObjectNode request=validRequest();
        request.put("interestRateType","Slab Based").put("interestType","Fixed");
        var slabs=request.putArray("slabInterestRates");
        slabs.addObject().put("fromAmount",100000).put("toAmount",500000).put("rate",8);
        slabs.addObject().put("fromAmount",500001).put("toAmount",5000000).put("rate",10);
        assertNotNull(service.create(request,"admin"));
        ((ObjectNode)slabs.get(1)).put("fromAmount",500002);
        assertThrows(IllegalArgumentException.class,()->service.create(request,"admin"));
        ((ObjectNode)slabs.get(1)).put("fromAmount",500001).put("toAmount",4999999);
        assertThrows(IllegalArgumentException.class,()->service.create(request,"admin"));
    }

    @Test
    void floatingSlabSpreadMustMatchFrontendRange() {
        ObjectNode request = validRequest().put("interestRateType", "Slab Based").put("interestType", "Floating");
        ObjectNode slab = request.putArray("slabInterestRates").addObject()
                .put("fromAmount", 100000).put("toAmount", 5000000).put("interestRate", 8.5);
        for (String invalid : new String[]{"-1", "100.01", "not a number", ""}) {
            slab.put("spread", invalid);
            assertThrows(IllegalArgumentException.class, () -> service.create(request, "admin"), invalid);
        }
        slab.remove("spread");
        assertThrows(IllegalArgumentException.class, () -> service.create(request, "admin"));
        slab.put("spread", "0");
        assertNotNull(service.create(request, "admin"));
        slab.put("spread", "100");
        assertNotNull(service.create(request, "admin"));
    }

    @Test
    void productAmountLimitsMatchEightDigitWholeRupeeFields() {
        ObjectNode request=validRequest();
        request.put("maximumAmount",99999999);
        assertNotNull(service.create(request,"admin"));
        request.put("maximumAmount",100000000);
        assertThrows(IllegalArgumentException.class,()->service.create(request,"admin"));
        request.put("maximumAmount","5000000.50");
        assertThrows(IllegalArgumentException.class,()->service.create(request,"admin"));
    }

    @Test
    void existingObligationsLimitAcceptsEightDigitsAndTwoDecimals() {
        ObjectNode request=validRequest().put("existingLoanAllowed","YES");
        request.put("maximumExistingObligations","99999999.99");
        assertEquals("99999999.99",service.create(request,"admin").path("maximumExistingObligations").asText());
        for(String invalid:new String[]{"100000000", "5.001", "-1", "not a number", ""}) {
            request.put("maximumExistingObligations",invalid);
            assertThrows(IllegalArgumentException.class,()->service.create(request,"admin"));
        }
        request.put("maximumExistingObligations","0");
        assertNotNull(service.create(request,"admin"));
    }

    @Test
    void createRejectsDuplicateProductCodeIgnoringCase() {
        when(products.existsByProductCodeIgnoreCase("HL001")).thenReturn(true);

        assertThrows(
                DuplicateLoanProductCodeException.class,
                () -> service.create(validRequest(), "maker")
        );
    }

    @Test
    void createRejectsAmountRangeWhenMaximumIsLowerThanMinimum() {
        ObjectNode request = validRequest();
        request.put("minimumAmount", "500000");
        request.put("maximumAmount", "100000");

        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> service.create(request, "maker")
        );

        assertEquals(
                "maximumAmount must be greater than or equal to minimumAmount",
                exception.getMessage()
        );
    }
    @Test
    void productRequiringFoirNeedsNoMaximum() {
        ObjectNode request = validRequest();
        request.put("foirRequired", "YES");
        request.put("maximumFoir", 40).put("foirReferMargin", 5);
        var created = service.create(request, "maker");
        assertEquals("YES", created.path("foirRequired").asText());
        assertFalse(created.has("maximumFoir"));
        assertFalse(created.has("foirReferMargin"));
    }

    @Test
    void createRejectsEmptyCustomerType() {
        ObjectNode request = validRequest();
        request.putArray("customerType");

        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> service.create(request, "maker")
        );

        assertEquals(
                "customerType must contain at least one customer type",
                exception.getMessage()
        );
    }

    @Test
    void productAgeAndEffectivePeriodMatchTheFormRules() {
        ObjectNode request = validRequest();
        request.put("minimumAge", 17);
        assertThrows(IllegalArgumentException.class, () -> service.create(request, "maker"));
        request.put("minimumAge", 18).put("maximumAge", 1000);
        assertThrows(IllegalArgumentException.class, () -> service.create(request, "maker"));
        request.put("maximumAge", 65).put("effectiveTo", "2025-12-31");
        assertThrows(IllegalArgumentException.class, () -> service.create(request, "maker"));
    }

    @Test
    void newKccAndChargeOptionsSurviveProductSave() {
        ObjectNode request = validRequest();
        request.put("category", "KCC");
        request.put("kccReviewFrequency", "Annually");
        request.put("kccDrawingPowerMethod", "Crop / Season Based");
        request.put("kccInsuranceType", "Not Applicable");
        request.put("kccInsurancePremiumMode", "Not Applicable");
        request.putArray("chargeScheduleRows").addObject().put("chargeType", "Stamp Duty");

        JsonNode saved = service.create(request, "maker");

        assertEquals("Annually", saved.path("kccReviewFrequency").asText());
        assertEquals("Crop / Season Based", saved.path("kccDrawingPowerMethod").asText());
        assertEquals("Not Applicable", saved.path("kccInsuranceType").asText());
        assertEquals("Not Applicable", saved.path("kccInsurancePremiumMode").asText());
        assertEquals("Stamp Duty", saved.path("chargeScheduleRows").get(0).path("chargeType").asText());
    }

    @Test
    void cashCreditAndCropValuesSurviveCreateAndReload() {
        ObjectNode request = validRequest().put("category", "CC")
                .put("ccInterestCalculationBasis", "Daily Outstanding Balance / Daily Product");
        JsonNode created = service.create(request, "maker");
        ArgumentCaptor<LoanProduct> captor = ArgumentCaptor.forClass(LoanProduct.class);
        verify(products).saveAndFlush(captor.capture());
        LoanProduct stored = captor.getValue();
        when(products.findById(stored.getId())).thenReturn(Optional.of(stored));
        assertEquals("Daily Outstanding Balance / Daily Product", service.get(stored.getId()).path("ccInterestCalculationBasis").asText());

        ObjectNode crop = validRequest().put("category", "CROP_LOAN").put("areaOfCultivationAcres", "2.50")
                .put("scaleOfFinancePerAcre", "40000").put("harvestPeriod", "November-January")
                .put("maximumLoanPeriodMonths", "12");
        JsonNode result = service.create(crop, "maker");
        assertEquals("2.50", result.path("areaOfCultivationAcres").asText());
        assertEquals("40000", result.path("scaleOfFinancePerAcre").asText());
        assertEquals("November-January", result.path("harvestPeriod").asText());
    }

    @Test
    void odStockProductRequiresConsistentDrawingPowerTerms() {
        var od=validRequest().put("category","OD").put("odFacility","OD against Stock")
            .put("odDrawingPowerBasis","Stock").put("odSanctionedLimit","400000");
        assertThrows(IllegalArgumentException.class,()->service.create(od,"admin"));
        od.put("odMarginPercent","25").put("odStockStatementRequired","NO");
        var saved=service.create(od,"admin");
        assertEquals("OD against Stock",saved.path("odFacility").asText());
        assertEquals("YES",saved.path("odDrawingPowerApplicable").asText());
        od.put("odMarginPercent","101");
        assertThrows(IllegalArgumentException.class,()->service.create(od,"admin"));
        od.put("odMarginPercent","25").put("odDrawingPowerBasis","FD Value");
        assertThrows(IllegalArgumentException.class,()->service.create(od,"admin"));
    }

    @Test
    void odStockSecurityAndAnnualInsuranceModeAreStoredAndReloaded() {
        var request=validRequest().put("category","OD").put("odFacility","OD against Stock")
            .put("odDrawingPowerBasis","Stock").put("odSanctionedLimit","400000")
            .put("odMarginPercent","25").put("odStockStatementRequired","NO")
            .put("secured","YES").put("collateralType","Stock").put("insurancePremiumMode","Annual");
        var created=service.create(request,"admin");
        ArgumentCaptor<LoanProduct> captor=ArgumentCaptor.forClass(LoanProduct.class);
        verify(products).saveAndFlush(captor.capture());
        var stored=captor.getValue();
        when(products.findById(stored.getId())).thenReturn(Optional.of(stored));
        var reloaded=service.get(stored.getId());
        assertEquals("Stock",created.path("collateralType").asText());
        assertEquals("Stock",reloaded.path("collateralType").asText());
        assertEquals("Annual",reloaded.path("insurancePremiumMode").asText());
    }

    @Test
    void overdraftOptionsSurviveCreateAndReload() {
        ObjectNode request = validRequest();
        request.put("category", "OD");
        request.put("odDrawingPowerBasis", "FD Lien Value");
        request.put("odFdMaturity", "18 months");
        request.put("odInterestCalculationBasis", "Daily Outstanding Balance");
        request.put("odMarginPercent", "10");

        JsonNode saved = service.create(request, "maker");
        ArgumentCaptor<LoanProduct> captor = ArgumentCaptor.forClass(LoanProduct.class);
        verify(products).saveAndFlush(captor.capture());
        LoanProduct product = captor.getValue();
        when(products.findById(product.getId())).thenReturn(Optional.of(product));
        JsonNode reloaded = service.get(product.getId());

        assertEquals("FD Lien Value", saved.path("odDrawingPowerBasis").asText());
        assertEquals("FD Lien Value", reloaded.path("odDrawingPowerBasis").asText());
        assertEquals("18 months", saved.path("odFdMaturity").asText());
        assertEquals("18 months", reloaded.path("odFdMaturity").asText());
        assertEquals("Daily Outstanding Balance", reloaded.path("odInterestCalculationBasis").asText());
        assertEquals("10", reloaded.path("odMarginPercent").asText());
    }

    @Test
    void updatedRepaymentOptionsAndGraceDaysAreStored() {
        var request = validRequest().put("category", "OD")
                .put("calculationMethod", "Reducing Balance / Daily Reducing")
                .put("repaymentType", "On Demand / Revolving OD")
                .put("emiStartRule", "Not Applicable (N/A)").put("graceDays", 9999);
        var result = service.create(request, "admin");
        assertEquals("Reducing Balance / Daily Reducing", result.path("calculationMethod").asText());
        assertEquals("On Demand / Revolving OD", result.path("repaymentType").asText());
        assertEquals("Not Applicable (N/A)", result.path("emiStartRule").asText());
        assertEquals(9999, result.path("graceDays").asInt());
        for (String invalid : new String[]{"10000", "-1", "1.5", "invalid"}) {
            request.put("graceDays", invalid);
            assertThrows(IllegalArgumentException.class, () -> service.create(request, "admin"));
        }
    }

    @Test
    void demandLoanOptionsSurviveUpdateAndReload() {
        LoanProduct pending = storedProduct("PENDING");
        when(products.findById("LP-1")).thenReturn(Optional.of(pending));
        ObjectNode request = validRequest();
        request.put("category", "DL");
        request.put("dlSecurityType", "Fixed Deposit");
        request.put("dlRepaymentType", "Bullet / Lampsum");

        service.update("LP-1", request, "editor");
        JsonNode reloaded = service.get("LP-1");

        assertEquals("Fixed Deposit", reloaded.path("dlSecurityType").asText());
        assertEquals("Bullet / Lampsum", reloaded.path("dlRepaymentType").asText());
    }

    @Test
    void availabilityToggleDoesNotResetApprovedProduct() {
        LoanProduct approved = storedProduct("APPROVED");
        approved.setVersion(2L);
        approved.setCheckedBy("checker");
        approved.setApprovedAt(LocalDateTime.now());
        when(products.findById("LP-1")).thenReturn(Optional.of(approved));
        when(products.saveAndFlush(any(LoanProduct.class))).thenAnswer(invocation -> invocation.getArgument(0));

        JsonNode disabled = service.setEnabled("LP-1", false, 2L, "admin");
        assertEquals("APPROVED", disabled.path("status").asText());
        assertEquals("checker", approved.getCheckedBy());
        assertNotNull(approved.getApprovedAt());
        assertEquals(false, disabled.path("isEnabled").asBoolean());
        assertEquals("admin", approved.getUpdatedBy());

        JsonNode enabled = service.setEnabled("LP-1", true, 2L, "admin");
        assertTrue(enabled.path("isEnabled").asBoolean());
        assertEquals("APPROVED", enabled.path("status").asText());
    }

    @Test
    void editingApprovedProductReturnsItToPendingForApproval() {
        LoanProduct approved = storedProduct("APPROVED");
        approved.setCheckedBy("checker");
        approved.setApprovedAt(LocalDateTime.now());
        when(products.findById("LP-1")).thenReturn(Optional.of(approved));
        ObjectNode request = validRequest();
        request.put("productName", "Updated product");
        JsonNode updated = service.update("LP-1", request, "editor");
        assertEquals("Updated product", updated.path("productName").asText());
        assertEquals("PENDING", updated.path("status").asText());
        assertNull(approved.getCheckedBy());
        assertNull(approved.getApprovedAt());
        assertEquals("editor", approved.getUpdatedBy());
    }

    @Test
    void approvePersistsCheckerAndApprovalAuditData() {
        LoanProduct pending = storedProduct("PENDING");
        when(products.findById("LP-1")).thenReturn(Optional.of(pending));

        JsonNode response = service.approve("LP-1", "checker@example.com");

        assertEquals("APPROVED", pending.getStatus());
        assertEquals("checker@example.com", pending.getCheckedBy());
        assertNotNull(pending.getApprovedAt());
        assertEquals("APPROVED", response.path("status").asText());
        assertEquals("checker@example.com", response.path("checkedBy").asText());
    }

    @Test
    void disabledProductCannotBeEditedOrApprovedUntilEnabled() {
        LoanProduct pending = storedProduct("PENDING");
        pending.setConfigJson(validRequest().put("isEnabled", false).toString());
        when(products.findById("LP-1")).thenReturn(Optional.of(pending));
        assertTrue(assertThrows(IllegalArgumentException.class,
                () -> service.update("LP-1", validRequest(), "editor")).getMessage().contains("enable it first"));
        assertTrue(assertThrows(IllegalArgumentException.class,
                () -> service.approve("LP-1", "checker")).getMessage().contains("enable it first"));
        verify(products, org.mockito.Mockito.never()).saveAndFlush(any(LoanProduct.class));
        assertEquals("PENDING", pending.getStatus());
        service.setEnabled("LP-1", true, null, "admin");
        assertEquals("APPROVED", service.approve("LP-1", "checker").path("status").asText());
    }

    @Test
    void disabledPendingProductCanStillBeRejected() {
        LoanProduct pending = storedProduct("PENDING");
        pending.setConfigJson(validRequest().put("isEnabled", false).toString());
        when(products.findById("LP-1")).thenReturn(Optional.of(pending));
        assertEquals("REJECTED", service.reject("LP-1", "Policy mismatch", "checker").path("status").asText());
    }

    @Test
    void updateRejectsStaleVersion() {
        LoanProduct pending = storedProduct("PENDING");
        pending.setVersion(4L);
        when(products.findById("LP-1")).thenReturn(Optional.of(pending));
        ObjectNode request = validRequest();
        request.put("version", 3);

        assertThrows(
                org.springframework.orm.ObjectOptimisticLockingFailureException.class,
                () -> service.update("LP-1", request, "maker")
        );
    }

    @Test
    void updateReturnsThePersistedVersionForTheNextEdit() {
        LoanProduct pending = storedProduct("PENDING");
        pending.setVersion(4L);
        when(products.findById("LP-1")).thenReturn(Optional.of(pending));
        when(products.saveAndFlush(any(LoanProduct.class))).thenAnswer(invocation -> {
            LoanProduct saved = invocation.getArgument(0);
            saved.setVersion(saved.getVersion() + 1);
            return saved;
        });
        ObjectNode request = validRequest();
        request.put("version", 4);

        JsonNode response = service.update("LP-1", request, "editor");

        assertEquals(5L, response.path("version").asLong());
        request.put("version", response.path("version").asLong());
        assertEquals(6L, service.update("LP-1", request, "editor").path("version").asLong());
    }

    @Test
    void sameMakerCanApproveTheirPendingProduct() {
        LoanProduct pending = storedProduct("PENDING");
        when(products.findById("LP-1")).thenReturn(Optional.of(pending));

        assertEquals("APPROVED", service.approve("LP-1", "maker").path("status").asText());
    }

    @Test
    void rejectPersistsReasonAndSurvivesReload() {
        LoanProduct pending = storedProduct("PENDING");
        when(products.findById("LP-1")).thenReturn(Optional.of(pending));

        service.reject("LP-1", "  Policy mismatch  ", "checker");
        JsonNode reloaded = service.get("LP-1");

        assertEquals("REJECTED", reloaded.path("status").asText());
        assertEquals("Policy mismatch", reloaded.path("rejectionRemarks").asText());
        assertEquals("checker", reloaded.path("checkedBy").asText());
        assertNotNull(pending.getRejectedAt());
        assertNull(pending.getApprovedAt());
    }

    @Test
    void editingRejectedProductClearsPreviousDecision() {
        LoanProduct rejected = storedProduct("REJECTED");
        rejected.setCheckedBy("first-checker");
        rejected.setRejectedAt(LocalDateTime.now());
        rejected.setRejectionRemarks("Previous reason");
        when(products.findById("LP-1")).thenReturn(Optional.of(rejected));
        when(products.existsByProductCodeIgnoreCaseAndIdNot("HL001", "LP-1"))
                .thenReturn(false);

        service.update("LP-1", validRequest(), "editor@example.com");

        assertEquals("PENDING", rejected.getStatus());
        assertNull(rejected.getCheckedBy());
        assertNull(rejected.getRejectedAt());
        assertNull(rejected.getRejectionRemarks());
    }

    private ObjectNode validRequest() {
        ObjectNode request = objectMapper.createObjectNode();
        request.put("productCode", "hl001");
        request.put("productName", "Home Loan");
        request.put("categoryGroup", "RETAIL_LOANS");
        request.put("category", "HOME_LOAN");
        request.put("ccDrawingPowerBasis", "Bank Assessment");
        request.put("minimumAmount", "100000");
        request.put("maximumAmount", "5000000");
        request.put("minimumAge", 18);
        request.put("maximumAge", 65);
        request.put("effectiveFrom", "2026-01-01");
        request.put("effectiveTo", "2027-01-01");
        request.put("interestRate", "8.5");
        request.putArray("availabilityBranches").add("HO-0001");
        request.putArray("customerType").add("INDIVIDUAL");
        return request;
    }

    private LoanProduct storedProduct(String status) {
        LoanProduct product = new LoanProduct();
        product.setId("LP-1");
        product.setProductCode("HL001");
        product.setProductName("Home Loan");
        product.setCategoryGroup("RETAIL_LOANS");
        product.setCategory("HOME_LOAN");
        product.setStatus(status);
        product.setConfigJson(validRequest().toString());
        product.setCreatedBy("maker");
        product.setCreatedAt(LocalDateTime.now());
        return product;
    }
}
