package com.los.underwriting;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import java.math.BigDecimal;
import java.util.Optional;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class AiUnderwritingServiceTest {
    private final ObjectMapper mapper = new ObjectMapper();
    private final AiUnderwritingRecords records = mock(AiUnderwritingRecords.class);
    private final OpenAiUnderwritingClient client = mock(OpenAiUnderwritingClient.class);
    private final AiUnderwritingPolicy policy = new AiUnderwritingPolicy(mapper);
    private final AiUnderwritingService service = new AiUnderwritingService(records, client, policy, mapper);
    private AiUnderwritingRecords.Snapshot snapshot;

    @BeforeEach void setUp() throws Exception {
        var fixtures = new AiUnderwritingPolicyTest();
        snapshot = new AiUnderwritingRecords.Snapshot("APP-1", "CUSTOMER-PRIVATE", "PRODUCT-PRIVATE", fixtures.application().toString(),
                fixtures.product().toString(), new BigDecimal("120000"), "application-hash", "product-hash", 1L, 2L, false);
        when(records.load("APP-1")).thenReturn(snapshot);
        when(records.latest("APP-1")).thenReturn(Optional.empty());
        when(client.configuredModel()).thenReturn("test-model");
        var calculated = policy.prepare(fixtures.application(), fixtures.product(), new BigDecimal("120000"));
        when(client.assess(any())).thenReturn(new OpenAiUnderwritingClient.Answer(calculated.expected(), "resp_test", "test-model"));
        when(records.save(eq(snapshot), any(), anyString())).thenAnswer(call -> call.getArgument(1));
    }

    @Test void savesOnlyValidatedAiFiguresWithStaffReviewAndNoApprovalSideEffect() {
        var result = service.assess("APP-1", mapper.createObjectNode().put("reviewPath", "AI").put("manualCreditScore", 750), "staff");
        assertEquals("OPENAI_ADVISORY", result.path("assessmentType").asText());
        assertEquals("MANUAL_REVIEW", result.path("status").asText());
        assertEquals("Manual Review", result.path("modelDecision").asText());
        assertEquals(139285, result.path("aiCalculation").path("indicativeAmount").asInt());
        assertTrue(result.path("confidence").isNull());
        assertTrue(result.path("fraudRisk").isNull());
        assertFalse(result.path("incomeVerified").asBoolean());
        assertEquals(750, result.path("creditScore").asInt());
        verify(client).assess(argThat(input -> !input.toString().contains("PRIVATE") && !input.has("indicativeAmount")));
        verify(records).save(eq(snapshot), any(), eq("staff"));
    }

    @Test void otherLoanTypeShowsOnlyAnIllustrativeEmiAndRequiresStaffReview() throws Exception {
        var fixtures = new AiUnderwritingPolicyTest();
        var application = fixtures.application();
        ((ObjectNode) application.path("loanDetails")).put("loanType", "HOME_LOAN");
        var product = fixtures.product().put("category", "HOME_LOAN");
        snapshot = new AiUnderwritingRecords.Snapshot("APP-1", "C-1", "P-1", application.toString(),
                product.toString(), new BigDecimal("120000"), "app-hash", "product-hash", 1L, 1L, false);
        when(records.load("APP-1")).thenReturn(snapshot);
        when(records.save(eq(snapshot), any(), anyString())).thenAnswer(call -> call.getArgument(1));
        var prepared = policy.prepare(application, product, snapshot.amount());
        when(client.assess(any())).thenReturn(new OpenAiUnderwritingClient.Answer(prepared.expected(), "resp_test", "test-model"));

        var result = service.assess("APP-1", mapper.createObjectNode(), "staff");
        assertEquals(11200, result.path("aiCalculation").path("proposedEmi").asInt());
        assertTrue(result.path("aiCalculation").path("indicativeAmount").isNull());
        assertEquals("MANUAL_REVIEW", result.path("status").asText());
        assertTrue(result.path("flags").toString().contains("only an illustration"));
    }

    @Test void aiAssessmentIncludesSeparateBackendWorkingCapitalCalculation() throws Exception {
        var application = new WorkingCapitalUnderwritingTest().application();
        var product = new AiUnderwritingPolicyTest().product().put("category", "WORKING_CAPITAL_LOAN");
        snapshot = new AiUnderwritingRecords.Snapshot("APP-1", "C-1", "P-1", application.toString(),
                product.toString(), new BigDecimal("700000"), "app-hash", "product-hash", 1L, 1L, true);
        when(records.load("APP-1")).thenReturn(snapshot);
        when(records.save(eq(snapshot), any(), anyString())).thenAnswer(call -> call.getArgument(1));
        var prepared = policy.prepare(application, product, snapshot.amount(), true);
        when(client.assess(any())).thenReturn(new OpenAiUnderwritingClient.Answer(prepared.expected(), "resp_test", "test-model"));
        var result = service.assess("APP-1", mapper.createObjectNode(), "staff");
        assertEquals(560000, result.path("workingCapitalDrawingPower").path("drawingPower").asInt());
        assertTrue(result.path("aiCalculation").path("indicativeAmount").isNull());
        assertEquals("MANUAL_REVIEW", result.path("status").asText());
        verify(client).assess(argThat(input -> !input.toString().contains("workingCapitalReceivables")));
    }

    @Test void missingFoirExplainsWhyIndicativeLimitIsUnavailable() throws Exception {
        var fixtures = new AiUnderwritingPolicyTest();
        var application = fixtures.application(); var product = fixtures.product(); product.remove("maximumFoir");
        snapshot = new AiUnderwritingRecords.Snapshot("APP-1", "C-1", "P-1", application.toString(),
                product.toString(), new BigDecimal("120000"), "app-hash", "product-hash", 1L, 1L, false);
        when(records.load("APP-1")).thenReturn(snapshot);
        when(records.save(eq(snapshot), any(), anyString())).thenAnswer(call -> call.getArgument(1));
        var prepared = policy.prepare(application, product, snapshot.amount());
        when(client.assess(any())).thenReturn(new OpenAiUnderwritingClient.Answer(prepared.expected(), "resp_test", "test-model"));

        var result = service.assess("APP-1", mapper.createObjectNode(), "staff");
        assertTrue(result.path("aiCalculation").path("indicativeAmount").isNull());
        assertTrue(result.path("flags").toString().contains("maximum FOIR is unavailable"));
    }

    @Test void invalidAiArithmeticIsNeverSaved() {
        when(client.assess(any())).thenReturn(new OpenAiUnderwritingClient.Answer(mapper.createObjectNode().put("approved", true), "resp_test", "test-model"));
        assertThrows(RuntimeException.class, () -> service.assess("APP-1", mapper.createObjectNode(), "staff"));
        verify(records, never()).save(any(), any(), any());
    }

    @Test void organisationGetsAnEmiIllustrationButNoIncomeBasedDecision() throws Exception {
        var fixtures = new AiUnderwritingPolicyTest();
        var application = fixtures.application();
        ((ObjectNode) application.path("loanDetails")).put("loanType", "BUSINESS_LOAN");
        var product = fixtures.product().put("category", "BUSINESS_LOAN");
        snapshot = new AiUnderwritingRecords.Snapshot("APP-1", "C-1", "P-1", application.toString(),
                product.toString(), new BigDecimal("120000"), "app-hash", "product-hash", 1L, 1L, true);
        when(records.load("APP-1")).thenReturn(snapshot);
        when(records.save(eq(snapshot), any(), anyString())).thenAnswer(call -> call.getArgument(1));
        var prepared = policy.prepare(application, product, snapshot.amount(), true);
        when(client.assess(any())).thenReturn(new OpenAiUnderwritingClient.Answer(prepared.expected(), "resp_test", "test-model"));
        var result = service.assess("APP-1", mapper.createObjectNode(), "staff");
        assertEquals(11200, result.path("aiCalculation").path("proposedEmi").asInt());
        assertTrue(result.path("aiCalculation").path("indicativeAmount").isNull());
        assertTrue(result.path("aiCalculation").path("monthlyIncome").isNull());
        assertTrue(result.path("dtiRatio").isNull());
        assertTrue(result.path("organisation").asBoolean());
        assertEquals("MANUAL_REVIEW", result.path("status").asText());
        assertTrue(result.path("flags").toString().contains("Organisation income, turnover, profit"));
        assertFalse(result.path("flags").toString().contains("Uses base income less declared deductions"));
        assertTrue(result.path("explanation").asText().contains("Organisation income and eligibility are not assessed"));
        verify(client).assess(argThat(input -> input.path("grossMonthlyIncome").isNull() && input.path("monthlyObligations").isNull()));
    }

    @Test void rejectsBrowserSuppliedFactsBeforeCallingProvider() {
        assertThrows(IllegalArgumentException.class, () -> service.assess("APP-1", mapper.createObjectNode().put("annualIncome", 99999999), "staff"));
        assertThrows(IllegalArgumentException.class, () -> service.assess("APP-1", mapper.createObjectNode().put("manualCreditScore", 999), "staff"));
        verifyNoInteractions(client);
    }

    @Test void repeatedUnchangedAssessmentReusesSavedResultInsteadOfChargingAgain() {
        var first = service.assess("APP-1", mapper.createObjectNode(), "staff");
        when(records.latest("APP-1")).thenReturn(Optional.of(first));
        var second = service.assess("APP-1", mapper.createObjectNode(), "staff");
        assertEquals(first.path("assessmentId"), second.path("assessmentId"));
        verify(client, times(1)).assess(any());
        verify(records, times(1)).save(any(), any(), any());
    }

    @Test void changedManualScoreTriggersNewAssessmentAndStaleSavePropagatesFailure() {
        var first = service.assess("APP-1", mapper.createObjectNode(), "staff");
        when(records.latest("APP-1")).thenReturn(Optional.of(first));
        when(records.save(eq(snapshot), any(), eq("staff"))).thenThrow(new IllegalStateException("Changed during assessment"));
        assertThrows(IllegalStateException.class, () -> service.assess("APP-1", mapper.createObjectNode().put("manualCreditScore", 700), "staff"));
        verify(client, times(2)).assess(any());
    }
}
