package com.los.loanApplication;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.los.authEntity.AdminAccount;
import com.los.authRepository.AdminAccountRepository;
import com.los.origination.OriginationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class LoanApprovalServiceTest {
    private final ObjectMapper mapper = new ObjectMapper();
    private final LoanApplicationRepository applications = mock(LoanApplicationRepository.class);
    private final LoanApprovalDecisionRepository decisions = mock(LoanApprovalDecisionRepository.class);
    private final AdminAccountRepository admins = mock(AdminAccountRepository.class);
    private final LoanApprovalService service = new LoanApprovalService(applications, decisions, admins, mapper);
    private final LoanApplication application = new LoanApplication();

    @BeforeEach
    void setUp() {
        application.setId("APP-HL-20261025-00001");
        application.setCustomerId("C000002");
        application.setStatus("PENDING");
        application.setConfigJson("{\"status\":\"PENDING\",\"statusWorkflow\":{\"status\":\"PENDING\"}}");
        application.setUpdatedAt(LocalDateTime.of(2026, 10, 25, 10, 0));
        when(applications.findById(application.getId())).thenReturn(Optional.of(application));
        when(applications.findForEligibilityUpdate(application.getId())).thenReturn(Optional.of(application));
        AdminAccount admin = new AdminAccount();
        admin.setId("admin-id");
        admin.setEmail("manager@example.test");
        when(admins.findById("admin-id")).thenReturn(Optional.of(admin));
    }

    @Test
    void startsReviewAndRecordsTheAdminAction() throws Exception {
        var response = service.startReview(application.getId(), "admin-id");

        assertEquals("UNDER_REVIEW", application.getStatus());
        assertEquals("UNDER_REVIEW", mapper.readTree(application.getConfigJson()).path("statusWorkflow").path("status").asText());
        assertEquals("START_REVIEW", response.path("action").asText());
        assertEquals("C000002", response.path("customerId").asText());
        ArgumentCaptor<LoanApprovalDecision> saved = ArgumentCaptor.forClass(LoanApprovalDecision.class);
        verify(decisions).saveAndFlush(saved.capture());
        assertEquals("admin-id", saved.getValue().getActorId());
        assertEquals("manager@example.test", saved.getValue().getActorEmail());
        assertEquals("ADMIN", saved.getValue().getActorRole());
        verify(applications).saveAndFlush(application);
    }

    @Test
    void refusesToStartReviewTwice() {
        application.setStatus("UNDER_REVIEW");
        assertThrows(OriginationException.class, () -> service.startReview(application.getId(), "admin-id"));
        verify(decisions, never()).saveAndFlush(any());
    }

    @Test void mockFdApplicationsCannotEnterRealApprovalReview() {
        application.setConfigJson("""
            {"status":"PENDING","loanDetails":{"productSpecificDetails":{"fields":
             {"odFdVerificationStatus":"TEST_MOCK_UNVERIFIED"}}}}
            """);
        var error=assertThrows(OriginationException.class,()->service.startReview(application.getId(),"admin-id"));
        assertTrue(error.getMessage().toLowerCase().contains("test"));
        verify(applications,never()).saveAndFlush(any());
    }

    @Test
    void rejectsAnActorWithoutAnAdminAccount() {
        assertThrows(OriginationException.class, () -> service.startReview(application.getId(), "unknown"));
        verify(applications, never()).saveAndFlush(any());
    }

    @Test
    void olderPendingApplicationCannotEnterReviewAboveLtvLimit() {
        application.setAmount(new java.math.BigDecimal("500000"));
        application.setConfigJson("""
            {"status":"PENDING","productSnapshot":{"category":"CROP_LOAN","ltvPercent":80},
             "loanDetails":{"productSpecificDetails":{"fields":{"cropCultivationCost":700000}}},
             "collateral":{"propertyValue":500000}}
            """);
        var error=assertThrows(OriginationException.class,()->service.startReview(application.getId(),"admin-id"));
        assertTrue(error.getMessage().contains("400000"));
        assertEquals("PENDING",application.getStatus());
        verify(applications,never()).saveAndFlush(any());
        verify(decisions,never()).saveAndFlush(any());
        application.setAmount(new java.math.BigDecimal("400000"));
        assertEquals("START_REVIEW",service.startReview(application.getId(),"admin-id").path("action").asText());
    }

    @Test
    void returnsPersistedHistoryWithFinalDecisionsUnavailable() {
        LoanApprovalDecision decision = new LoanApprovalDecision();
        decision.setId("APR-1");
        decision.setApplicationId(application.getId());
        decision.setAction("START_REVIEW");
        decision.setPreviousStatus("PENDING");
        decision.setResultingStatus("UNDER_REVIEW");
        decision.setActorId("admin-id");
        decision.setActorEmail("manager@example.test");
        decision.setActorRole("ADMIN");
        decision.setCreatedAt(LocalDateTime.of(2026, 10, 25, 10, 5));
        when(decisions.findByApplicationIdOrderByCreatedAtAscIdAsc(application.getId())).thenReturn(List.of(decision));

        var history = service.history(application.getId());

        assertFalse(history.path("finalDecisionsAvailable").asBoolean());
        assertEquals(1, history.path("events").size());
        assertEquals("manager@example.test", history.path("events").get(0).path("actorEmail").asText());
        assertTrue(history.path("events").get(0).path("createdAt").asText().endsWith("Z"));
    }
}
