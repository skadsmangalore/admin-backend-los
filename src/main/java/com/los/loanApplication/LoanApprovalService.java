package com.los.loanApplication;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.los.authRepository.AdminAccountRepository;
import com.los.origination.OriginationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.UUID;

@Service
public class LoanApprovalService {
    private final LoanApplicationRepository applications;
    private final LoanApprovalDecisionRepository decisions;
    private final AdminAccountRepository admins;
    private final ObjectMapper mapper;

    public LoanApprovalService(LoanApplicationRepository applications, LoanApprovalDecisionRepository decisions,
                               AdminAccountRepository admins, ObjectMapper mapper) {
        this.applications = applications;
        this.decisions = decisions;
        this.admins = admins;
        this.mapper = mapper;
    }

    @Transactional(readOnly = true)
    public ObjectNode history(String applicationId) {
        LoanApplication application = applications.findById(applicationId)
                .orElseThrow(() -> new OriginationException(HttpStatus.NOT_FOUND, "Loan application not found"));
        ObjectNode response = mapper.createObjectNode();
        response.put("applicationId", application.getId());
        response.put("status", application.getStatus());
        response.put("finalDecisionsAvailable", false);
        ArrayNode events = response.putArray("events");
        decisions.findByApplicationIdOrderByCreatedAtAscIdAsc(applicationId)
                .forEach(decision -> events.add(toResponse(decision)));
        return response;
    }

    @Transactional
    public ObjectNode startReview(String applicationId, String actorId) {
        LoanApplication application = applications.findForEligibilityUpdate(applicationId)
                .orElseThrow(() -> new OriginationException(HttpStatus.NOT_FOUND, "Loan application not found"));
        if (!"PENDING".equals(application.getStatus())) {
            throw new OriginationException(HttpStatus.CONFLICT, "Only pending applications can enter approval review");
        }
        String actorEmail = admins.findById(actorId)
                .orElseThrow(() -> new OriginationException(HttpStatus.FORBIDDEN, "A registered administrator is required"))
                .getEmail();
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        ObjectNode applicationJson = readApplication(application.getConfigJson());
        if ("TEST_MOCK_UNVERIFIED".equals(applicationJson.path("loanDetails").path("productSpecificDetails")
                .path("fields").path("odFdVerificationStatus").asText(""))) {
            throw new OriginationException(HttpStatus.CONFLICT, "Test FD applications cannot enter approval until real FD and lien verification is supported.");
        }
        try {
            LoanApplicationFinancials.validateLtv(applicationJson, applicationJson.path("productSnapshot"), application.getAmount());
        } catch (IllegalArgumentException exception) {
            throw new OriginationException(HttpStatus.CONFLICT, exception.getMessage());
        }
        ObjectNode workflow = applicationJson.path("statusWorkflow") instanceof ObjectNode existing
                ? existing : mapper.createObjectNode();
        workflow.put("status", "UNDER_REVIEW");
        workflow.put("reviewStartedBy", actorEmail);
        workflow.put("reviewStartedAt", now.toInstant(ZoneOffset.UTC).toString());
        applicationJson.set("statusWorkflow", workflow);
        applicationJson.put("status", "UNDER_REVIEW");
        application.setStatus("UNDER_REVIEW");
        application.setUpdatedAt(now);
        application.setUpdatedBy(actorId);
        application.setConfigJson(applicationJson.toString());

        LoanApprovalDecision decision = new LoanApprovalDecision();
        decision.setId("APR-" + UUID.randomUUID());
        decision.setApplicationId(applicationId);
        decision.setAction("START_REVIEW");
        decision.setPreviousStatus("PENDING");
        decision.setResultingStatus("UNDER_REVIEW");
        decision.setActorId(actorId);
        decision.setActorEmail(actorEmail);
        decision.setActorRole("ADMIN");
        decision.setCreatedAt(now);
        applications.saveAndFlush(application);
        decisions.saveAndFlush(decision);
        ObjectNode response = toResponse(decision);
        response.put("customerId", application.getCustomerId());
        return response;
    }

    private ObjectNode readApplication(String json) {
        try {
            JsonNode value = mapper.readTree(json);
            if (value instanceof ObjectNode object) return object;
        } catch (JsonProcessingException ignored) {
        }
        throw new OriginationException(HttpStatus.CONFLICT, "Stored loan application cannot be read");
    }

    private ObjectNode toResponse(LoanApprovalDecision decision) {
        ObjectNode response = mapper.createObjectNode();
        response.put("decisionId", decision.getId());
        response.put("applicationId", decision.getApplicationId());
        response.put("action", decision.getAction());
        response.put("previousStatus", decision.getPreviousStatus());
        response.put("resultingStatus", decision.getResultingStatus());
        response.put("reason", decision.getReason());
        response.put("actorId", decision.getActorId());
        response.put("actorEmail", decision.getActorEmail());
        response.put("actorRole", decision.getActorRole());
        response.put("createdAt", decision.getCreatedAt().toInstant(ZoneOffset.UTC).toString());
        return response;
    }
}
