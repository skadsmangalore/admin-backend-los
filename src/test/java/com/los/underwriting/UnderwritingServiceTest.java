package com.los.underwriting;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.los.customerEntity.Customer;
import com.los.customerRepository.CustomerRepository;
import com.los.loanApplication.LoanApplication;
import com.los.loanApplication.LoanApplicationRepository;
import com.los.origination.OriginationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class UnderwritingServiceTest {
    private final ObjectMapper mapper = new ObjectMapper();
    private final LoanApplicationRepository applications = mock(LoanApplicationRepository.class);
    private final CustomerRepository customers = mock(CustomerRepository.class);
    private final UnderwritingAssessmentRepository assessments = mock(UnderwritingAssessmentRepository.class);
    private final UnderwritingService service = new UnderwritingService(applications, customers, assessments, mapper);
    private LoanApplication application;
    private Customer customer;

    @BeforeEach
    void setUp() {
        application = new LoanApplication();
        application.setId("APP-PL-20261022-00001");
        application.setCustomerId("C000001");
        application.setStatus("PENDING");
        application.setAmount(new BigDecimal("800000"));
        application.setVersion(1L);
        application.setConfigJson("""
                {"customerDetails":{"annualIncome":1200000},
                 "incomeEmployment":{"otherMonthlyObligations":10000},
                 "loanDetails":{"estimatedEmi":20000},
                 "collateral":{"propertyValue":1000000},
                 "productSnapshot":{"maximumFoir":40},
                 "creditDetails":{}}
                """);
        customer = new Customer();
        customer.setId("C000001");
        customer.setType("Individual");
        when(applications.findById(application.getId())).thenReturn(Optional.of(application));
        when(customers.findById(customer.getId())).thenReturn(Optional.of(customer));
        when(assessments.saveAndFlush(any())).thenAnswer(call -> call.getArgument(0));
    }

    @Test
    void persistsEvidenceLabelledManualAssessmentWithoutFabricatedAiDecision() {
        ObjectNode request = mapper.createObjectNode().put("reviewPath", "PRELIMINARY").put("manualCreditScore", 740);
        ObjectNode result = service.assess(application.getId(), request, "admin@example.com");

        assertEquals("MANUAL_REVIEW", result.path("status").asText());
        assertEquals("Manual Review", result.path("modelDecision").asText());
        assertEquals("Unassessed", result.path("riskBand").asText());
        assertEquals(740, result.path("creditScore").asInt());
        assertEquals("UNDERWRITER_MANUAL_UNVERIFIED", result.path("creditScoreSource").asText());
        assertEquals(30.0, result.path("dtiRatio").asDouble());
        assertEquals(80.0, result.path("ltvRatio").asDouble());
        assertFalse(result.path("incomeVerified").asBoolean());
        assertTrue(result.path("fraudRisk").isNull());
        assertTrue(result.path("confidence").isNull());
        ArgumentCaptor<UnderwritingAssessment> saved = ArgumentCaptor.forClass(UnderwritingAssessment.class);
        verify(assessments).saveAndFlush(saved.capture());
        assertEquals(application.getId(), saved.getValue().getApplicationId());
        assertEquals("admin@example.com", saved.getValue().getCreatedBy());
        assertEquals(result.path("assessmentId").asText(), saved.getValue().getId());
    }

    @Test
    void manualReviewUsesTheSavedProductSpecificCollateralValue() {
        application.setAmount(new BigDecimal("900000"));
        application.setConfigJson("""
                {"customerDetails":{"annualIncome":1200000},
                 "incomeEmployment":{"otherMonthlyObligations":10000},
                 "loanDetails":{"estimatedEmi":20000,"productSpecificDetails":{"fields":{"homePropertyValue":4800000}}},
                 "productSnapshot":{"category":"HOME_LOAN","ltvPercent":80},"creditDetails":{}}
                """);
        ObjectNode result = service.assess(application.getId(), mapper.createObjectNode().put("reviewPath", "MANUAL"), "reviewer");
        assertEquals(18.8, result.path("ltvRatio").asDouble());
        assertEquals(4800000, result.path("inputSnapshot").path("propertyValue").asInt());
        assertEquals("MANUAL_REVIEW", result.path("status").asText());
    }

    @Test
    void manualReviewContainsSavedWorkingCapitalDrawingPower() throws Exception {
        customer.setType("Organisation");
        application.setAmount(new BigDecimal("700000"));
        application.setConfigJson(new WorkingCapitalUnderwritingTest().application().toString());
        ObjectNode result = service.assess(application.getId(), mapper.createObjectNode().put("reviewPath", "MANUAL"), "reviewer");
        assertEquals(560000, result.path("workingCapitalDrawingPower").path("drawingPower").asInt());
        assertEquals(140000, result.path("workingCapitalDrawingPower").path("excessAmount").asInt());
        assertEquals("MANUAL_REVIEW", result.path("status").asText());
        verify(assessments).saveAndFlush(argThat(saved -> saved.getAssessmentJson().contains("workingCapitalDrawingPower")));
    }

    @Test
    void creditScoreIsOptionalAndManualRouteIsRecorded() {
        ObjectNode result = service.assess(application.getId(), mapper.createObjectNode().put("reviewPath", "MANUAL"), "reviewer");
        assertTrue(result.path("creditScore").isNull());
        assertEquals("MANUAL_REVIEW_REQUEST", result.path("assessmentType").asText());
    }
    @Test
    void zeroRateStillCountsPrincipalRepaymentInDti() {
        application.setAmount(new BigDecimal("12000"));
        application.setConfigJson("""
                {"customerDetails":{"annualIncome":240000},
                 "incomeEmployment":{"otherMonthlyObligations":500},
                 "loanDetails":{"estimatedEmi":0,"interestRate":0,"tenureMonths":12},
                 "productSnapshot":{"maximumFoir":40},
                 "creditDetails":{}}
                """);
        ObjectNode result = service.assess(application.getId(), mapper.createObjectNode(), "reviewer");
        assertEquals(7.5, result.path("dtiRatio").asDouble());
    }

    @Test
    void noEmiStartRuleDoesNotTreatOldEstimateAsMonthlyPayment() {
        application.setConfigJson("""
                {"customerDetails":{"annualIncome":240000},
                 "incomeEmployment":{"otherMonthlyObligations":500},
                 "loanDetails":{"estimatedEmi":1000,"interestRate":0,"tenureMonths":12},
                 "productSnapshot":{"emiStartRule":"Not Applicable (N/A)"},
                 "creditDetails":{}}
                """);
        ObjectNode result = service.assess(application.getId(), mapper.createObjectNode(), "reviewer");
        assertTrue(result.path("dtiRatio").isNull());
    }

    @Test
    void usesSavedAnnualIncomeAndObligationsFallbacksWithoutTrustingRequestValues() {
        application.setConfigJson("""
                {"customerDetails":{},
                 "incomeEmployment":{"grossAnnualIncome":600000,"monthlyObligations":5000},
                 "loanDetails":{"estimatedEmi":5000},
                 "creditDetails":{}}
                """);
        ObjectNode result = service.assess(application.getId(), mapper.createObjectNode(), "reviewer");
        assertEquals("APPLICATION_INCOME_EMPLOYMENT", result.path("incomeSource").asText());
        assertEquals(20.0, result.path("dtiRatio").asDouble());
        assertTrue(result.path("ltvRatio").isNull());
    }

    @Test
    void latestReturnsThePersistedAssessmentForTheApplication() {
        UnderwritingAssessment row = new UnderwritingAssessment();
        row.setAssessmentJson("{\"modelDecision\":\"Manual Review\"}");
        when(assessments.findTopByApplicationIdOrderByCreatedAtDescIdDesc(application.getId()))
                .thenReturn(Optional.of(row));
        assertEquals("Manual Review", service.latest(application.getId()).path("modelDecision").asText());
    }

    @Test
    void previousWorkingCapitalManualAssessmentIsMarkedHistoricalAfterApplicationChanges() {
        UnderwritingAssessment row = new UnderwritingAssessment();
        row.setAssessmentJson("{\"assessmentType\":\"MANUAL_REVIEW_REQUEST\",\"workingCapitalDrawingPower\":{\"status\":\"AVAILABLE\"},\"inputSnapshot\":{\"applicationVersion\":1}}");
        when(assessments.findTopByApplicationIdOrderByCreatedAtDescIdDesc(application.getId())).thenReturn(Optional.of(row));
        assertTrue(service.latest(application.getId()).path("current").asBoolean());
        application.setVersion(2L);
        assertFalse(service.latest(application.getId()).path("current").asBoolean());
    }

    @Test
    void rejectsBrowserSuppliedIncomeAndUnsupportedReviewPath() {
        assertThrows(IllegalArgumentException.class,
                () -> service.assess(application.getId(), mapper.createObjectNode().put("annualIncome", 99999999), "reviewer"));
        assertThrows(IllegalArgumentException.class,
                () -> service.assess(application.getId(), mapper.createObjectNode().put("reviewPath", "APPROVE"), "reviewer"));
        verify(assessments, never()).saveAndFlush(any());
    }

    @Test
    void rejectsDraftAndUnknownCustomerTypes() {
        application.setStatus("DRAFT");
        assertThrows(OriginationException.class,
                () -> service.assess(application.getId(), mapper.createObjectNode(), "reviewer"));
        application.setStatus("PENDING");
        customer.setType("Unknown");
        assertThrows(OriginationException.class,
                () -> service.assess(application.getId(), mapper.createObjectNode(), "reviewer"));
        verify(assessments, never()).saveAndFlush(any());
    }

    @Test
    void organisationManualReviewDoesNotTreatTurnoverAsIncome() {
        customer.setType("Organisation");
        ObjectNode result = service.assess(application.getId(), mapper.createObjectNode().put("reviewPath", "MANUAL"), "reviewer");
        assertEquals("MANUAL_REVIEW", result.path("status").asText());
        assertEquals("NOT_ASSESSED_ORGANISATION", result.path("incomeSource").asText());
        assertTrue(result.path("dtiRatio").isNull());
        assertTrue(result.path("inputSnapshot").path("annualIncome").isNull());
        assertTrue(result.path("flags").toString().contains("Organisation income, turnover, profit"));
        verify(assessments).saveAndFlush(any());
    }
}
