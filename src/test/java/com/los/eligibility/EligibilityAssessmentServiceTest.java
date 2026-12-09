package com.los.eligibility;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.los.authEntity.AdminAccount;
import com.los.authRepository.AdminAccountRepository;
import com.los.loanApplication.LoanApplication;
import com.los.loanApplication.LoanApplicationRepository;
import com.los.origination.OriginationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class EligibilityAssessmentServiceTest {
    private final ObjectMapper mapper = new ObjectMapper();
    private final LoanApplicationRepository applications = mock(LoanApplicationRepository.class);
    private final EligibilityAssessmentRepository assessments = mock(EligibilityAssessmentRepository.class);
    private final AdminAccountRepository admins = mock(AdminAccountRepository.class);
    private final EligibilityAssessmentService service = new EligibilityAssessmentService(applications, assessments, admins, mapper);
    private final LoanApplication application = new LoanApplication();
    private static final String ACTOR_ID = "92140153-a65f-4195-b417-6620d105f146";

    @BeforeEach
    void setUp() {
        application.setId("APP-PL-20261022-00001");
        application.setCustomerId("C000001");
        application.setStatus("PENDING");
        application.setAmount(new BigDecimal("200000"));
        application.setUpdatedAt(LocalDateTime.of(2026, 10, 22, 10, 20, 30));
        when(applications.findById(application.getId())).thenReturn(Optional.of(application));
        when(applications.findForEligibilityUpdate(application.getId())).thenReturn(Optional.of(application));
        when(assessments.saveAndFlush(any())).thenAnswer(call -> call.getArgument(0));
        AdminAccount admin = new AdminAccount();
        admin.setId(ACTOR_ID);
        admin.setEmail("reviewer@example.test");
        when(admins.findById(ACTOR_ID)).thenReturn(Optional.of(admin));
    }

    private ObjectNode request() {
        ObjectNode result = mapper.createObjectNode();
        result.put("decision", "REFER");
        result.put("inputsHash", "abcdef12");
        result.put("isSimulation", false);
        result.put("requestedAmount", 200000);
        result.put("bureauStatus", "WAIVED");
        result.put("obligationsSource", "DECLARED");
        result.putNull("bureauUsed");
        result.putObject("bureauWaiver")
                .put("reason", "No report is available; refer to credit officer")
                .put("recordedBy", "forged-browser-identity")
                .put("recordedAt", "2000-01-01T00:00:00Z");
        ObjectNode request = mapper.createObjectNode();
        request.set("result", result);
        request.put("inputsHash", "abcdef12");
        request.put("applicationUpdatedAt", application.getUpdatedAt().toString());
        return request;
    }

    @Test
    void createsCurrentAssessmentWithServerAttributedWaiverWithoutChangingApplication() {
        ObjectNode saved = service.save(application.getId(), request(), ACTOR_ID);

        ArgumentCaptor<EligibilityAssessment> captor = ArgumentCaptor.forClass(EligibilityAssessment.class);
        verify(assessments).saveAndFlush(captor.capture());
        EligibilityAssessment row = captor.getValue();
        assertEquals(application.getId(), row.getApplicationId());
        assertEquals("REFER", row.getDecision());
        assertEquals(ACTOR_ID, row.getCreatedBy());
        assertEquals(ACTOR_ID, row.getUpdatedBy());
        assertEquals("reviewer@example.test", saved.path("savedBy").asText());
        assertEquals("CLIENT_CALCULATED_INDICATIVE", saved.path("assessmentSource").asText());
        assertEquals("reviewer@example.test", saved.path("result").path("bureauWaiver").path("recordedBy").asText());
        assertNotEquals("2000-01-01T00:00:00Z", saved.path("result").path("bureauWaiver").path("recordedAt").asText());
        assertEquals("PENDING", application.getStatus());
        verify(applications, never()).save(any());
        verify(applications).findForEligibilityUpdate(application.getId());
    }

    @Test
    void savesAssessmentWhenFoirIsNotRequired() throws Exception {
        ObjectNode request = request();
        ObjectNode result = (ObjectNode) request.path("result");
        result.put("bureauStatus", "NOT_REQUIRED");
        result.putNull("bureauWaiver");
        result.putNull("foirLimitPercent");
        result.putNull("availableEmi");
        result.putNull("amountByIncome");

        ObjectNode saved = service.save(application.getId(), request, ACTOR_ID);
        assertEquals("REFER", saved.path("result").path("decision").asText());
        assertTrue(saved.path("result").path("foirLimitPercent").isNull());
        ArgumentCaptor<EligibilityAssessment> captor = ArgumentCaptor.forClass(EligibilityAssessment.class);
        verify(assessments).saveAndFlush(captor.capture());
        assertTrue(mapper.readTree(captor.getValue().getResultJson()).path("availableEmi").isNull());
    }

    @Test
    void rejectsStaleApplicationAndChangedAmount() {
        ObjectNode stale = request();
        stale.put("applicationUpdatedAt", "2026-10-21T10:20:30");
        assertThrows(OriginationException.class, () -> service.save(application.getId(), stale, ACTOR_ID));
        ObjectNode amount = request();
        ((ObjectNode) amount.path("result")).put("requestedAmount", 900000);
        assertThrows(OriginationException.class, () -> service.save(application.getId(), amount, ACTOR_ID));
        verify(assessments, never()).saveAndFlush(any());
    }

    @Test
    void rejectsSimulationIncompleteResultAndMismatchedFingerprint() {
        ObjectNode simulation = request();
        ((ObjectNode) simulation.path("result")).put("isSimulation", true);
        assertThrows(IllegalArgumentException.class, () -> service.save(application.getId(), simulation, ACTOR_ID));
        ObjectNode incomplete = request();
        ((ObjectNode) incomplete.path("result")).put("decision", "CANNOT_ASSESS");
        assertThrows(IllegalArgumentException.class, () -> service.save(application.getId(), incomplete, ACTOR_ID));
        ObjectNode mismatch = request();
        mismatch.put("inputsHash", "00000000");
        assertThrows(IllegalArgumentException.class, () -> service.save(application.getId(), mismatch, ACTOR_ID));
    }

    @Test
    void rejectsUnverifiedLiveBureauClaimAndUnreasonedWaiver() {
        ObjectNode live = request();
        ((ObjectNode) live.path("result")).put("bureauStatus", "USED");
        assertThrows(IllegalArgumentException.class, () -> service.save(application.getId(), live, ACTOR_ID));
        ObjectNode shortReason = request();
        ((ObjectNode) shortReason.path("result").path("bureauWaiver")).put("reason", "none");
        assertThrows(IllegalArgumentException.class, () -> service.save(application.getId(), shortReason, ACTOR_ID));
    }

    @Test
    void latestReadsThePersistedSnapshotAndResolvesActorEmail() {
        service.save(application.getId(), request(), ACTOR_ID);
        ArgumentCaptor<EligibilityAssessment> captor = ArgumentCaptor.forClass(EligibilityAssessment.class);
        verify(assessments).saveAndFlush(captor.capture());
        when(assessments.findTopByApplicationIdOrderByCreatedAtDescIdDesc(application.getId()))
                .thenReturn(Optional.of(captor.getValue()));

        ObjectNode latest = service.latest(application.getId());
        assertEquals(application.getId(), latest.path("applicationId").asText());
        assertEquals("reviewer@example.test", latest.path("savedBy").asText());
        assertEquals("abcdef12", latest.path("result").path("inputsHash").asText());
    }

    private EligibilityAssessment existingAssessment() {
        service.save(application.getId(), request(), ACTOR_ID);
        ArgumentCaptor<EligibilityAssessment> captor = ArgumentCaptor.forClass(EligibilityAssessment.class);
        verify(assessments).saveAndFlush(captor.capture());
        EligibilityAssessment row = captor.getValue();
        when(assessments.findTopByApplicationIdOrderByCreatedAtDescIdDesc(application.getId()))
                .thenReturn(Optional.of(row));
        clearInvocations(assessments);
        return row;
    }

    @Test
    void unchangedRetryKeepsSameIdTimestampAndOriginalSaveActor() {
        EligibilityAssessment existing = existingAssessment();
        LocalDateTime savedAt = existing.getUpdatedAt();
        ObjectNode retry = request();
        ((ObjectNode) retry.path("result")).put("calculatedAt", "2026-10-22T15:00:00Z");
        ObjectNode saved = service.save(application.getId(), retry, "another-admin");
        assertEquals(existing.getId(), saved.path("assessmentId").asText());
        assertEquals("reviewer@example.test", saved.path("savedBy").asText());
        assertEquals(savedAt, existing.getUpdatedAt());
        verify(assessments, never()).saveAndFlush(any());
    }

    @Test
    void changedReasonUpdatesExistingRowAndPreservesCreationDetails() {
        EligibilityAssessment existing = existingAssessment();
        String originalId = existing.getId();
        LocalDateTime originalCreatedAt = existing.getCreatedAt();
        ObjectNode changed = request();
        changed.put("inputsHash", "00000001");
        ((ObjectNode) changed.path("result")).put("inputsHash", "00000001");
        ((ObjectNode) changed.path("result").path("bureauWaiver")).put("reason", "Revised review reason with additional verified evidence");
        service.save(application.getId(), changed, "second-admin");
        verify(assessments).saveAndFlush(same(existing));
        assertEquals(originalId, existing.getId());
        assertEquals(originalCreatedAt, existing.getCreatedAt());
        assertEquals(ACTOR_ID, existing.getCreatedBy());
        assertEquals("second-admin", existing.getUpdatedBy());
        assertTrue(existing.getResultJson().contains("Revised review reason"));
    }

    @Test
    void changedChecksWithSameInputHashStillUpdateTheAssessment() {
        EligibilityAssessment existing = existingAssessment();
        ObjectNode changed = request();
        ((ObjectNode) changed.path("result")).put("decision", "NOT_ELIGIBLE");
        service.save(application.getId(), changed, ACTOR_ID);
        verify(assessments).saveAndFlush(same(existing));
        assertEquals("NOT_ELIGIBLE", existing.getDecision());
    }
}
