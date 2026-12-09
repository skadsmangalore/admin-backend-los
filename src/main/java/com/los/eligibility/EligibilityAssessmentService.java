package com.los.eligibility;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.los.authRepository.AdminAccountRepository;
import com.los.loanApplication.LoanApplication;
import com.los.loanApplication.LoanApplicationRepository;
import com.los.origination.OriginationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Set;
import java.util.UUID;

@Service
public class EligibilityAssessmentService {
    private static final Set<String> SAVEABLE_STATUSES = Set.of("DRAFT", "PENDING", "UNDER_REVIEW");
    private static final Set<String> DECISIONS = Set.of("ELIGIBLE", "REFER", "NOT_ELIGIBLE");
    private static final Set<String> BUREAU_STATUSES = Set.of("NOT_REQUIRED", "WAIVED", "MISSING", "EXPIRED", "NO_SCORE", "MOCK_ONLY");
    private final LoanApplicationRepository applications;
    private final EligibilityAssessmentRepository assessments;
    private final AdminAccountRepository admins;
    private final ObjectMapper mapper;

    public EligibilityAssessmentService(LoanApplicationRepository applications, EligibilityAssessmentRepository assessments,
                                        AdminAccountRepository admins, ObjectMapper mapper) {
        this.applications = applications;
        this.assessments = assessments;
        this.admins = admins;
        this.mapper = mapper;
    }

    @Transactional
    public ObjectNode save(String applicationId, JsonNode request, String actorId) {
        LoanApplication application = applications.findForEligibilityUpdate(applicationId)
                .orElseThrow(() -> new OriginationException(HttpStatus.NOT_FOUND, "Loan application not found"));
        if (!SAVEABLE_STATUSES.contains(application.getStatus())) {
            throw new OriginationException(HttpStatus.CONFLICT, "This application is no longer open for eligibility assessment");
        }
        if (request == null || !request.isObject() || !request.path("result").isObject()) {
            throw new IllegalArgumentException("An eligibility result is required");
        }
        ObjectNode result = (ObjectNode) request.path("result").deepCopy();
        if (result.toString().length() > 200_000) throw new IllegalArgumentException("Eligibility result is too large");
        String decision = result.path("decision").asText("");
        if (!DECISIONS.contains(decision)) throw new IllegalArgumentException("Only complete eligibility results can be saved");
        if (!result.path("isSimulation").isBoolean() || result.path("isSimulation").asBoolean()) {
            throw new IllegalArgumentException("Simulated eligibility results cannot be saved");
        }
        String hash = request.path("inputsHash").asText("");
        if (!hash.matches("[0-9a-f]{8}") || !hash.equals(result.path("inputsHash").asText(""))) {
            throw new IllegalArgumentException("Eligibility input fingerprint does not match the result");
        }
        if (!application.getUpdatedAt().toString().equals(request.path("applicationUpdatedAt").asText(""))) {
            throw new OriginationException(HttpStatus.CONFLICT, "The loan application changed. Refresh and recalculate eligibility before saving");
        }
        if (application.getAmount() != null && (!result.path("requestedAmount").isNumber()
                || application.getAmount().compareTo(result.path("requestedAmount").decimalValue()) != 0)) {
            throw new OriginationException(HttpStatus.CONFLICT, "The requested amount changed. Refresh and recalculate eligibility");
        }
        String bureauStatus = result.path("bureauStatus").asText("");
        if (!BUREAU_STATUSES.contains(bureauStatus) || "BUREAU".equals(result.path("obligationsSource").asText())
                || (result.path("bureauUsed").isObject() && !result.path("bureauUsed").path("isMock").asBoolean())) {
            throw new IllegalArgumentException("A verified bureau assessment is not connected; a browser result cannot claim a live bureau report");
        }
        String savedBy = admins.findById(actorId).map(admin -> admin.getEmail()).orElse(actorId);
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        JsonNode waiver = result.path("bureauWaiver");
        if ("WAIVED".equals(bureauStatus)) {
            String reason = waiver.path("reason").asText("").trim();
            if (reason.length() < 10 || reason.length() > 2000) {
                throw new IllegalArgumentException("A bureau waiver reason must be between 10 and 2000 characters");
            }
            ObjectNode verifiedWaiver = mapper.createObjectNode();
            verifiedWaiver.put("reason", reason);
            verifiedWaiver.put("recordedBy", savedBy);
            verifiedWaiver.put("recordedAt", now.toInstant(ZoneOffset.UTC).toString());
            result.set("bureauWaiver", verifiedWaiver);
        } else if (!waiver.isNull() && !waiver.isMissingNode()) {
            throw new IllegalArgumentException("A waiver is only valid when the bureau status is WAIVED");
        }

        EligibilityAssessment row = assessments.findTopByApplicationIdOrderByCreatedAtDescIdDesc(applicationId)
                .orElse(null);
        if (row != null && application.getUpdatedAt().equals(row.getApplicationUpdatedAt()) && equivalent(readResult(row), result)) {
            // Retrying an unchanged save preserves both the record and its last-saved attribution.
            return response(row, readResult(row), actorLabel(row.getUpdatedBy()));
        }
        if (row == null) {
            row = new EligibilityAssessment();
            row.setId("EL-" + UUID.randomUUID());
            row.setApplicationId(application.getId());
            row.setCreatedBy(actorId);
            row.setCreatedAt(now);
        }
        row.setDecision(decision);
        row.setInputsHash(hash);
        row.setApplicationUpdatedAt(application.getUpdatedAt());
        row.setResultJson(result.toString());
        row.setUpdatedBy(actorId);
        row.setUpdatedAt(now);
        assessments.saveAndFlush(row);
        return response(row, result, savedBy);
    }

    @Transactional(readOnly = true)
    public ObjectNode latest(String applicationId) {
        application(applicationId);
        EligibilityAssessment row = assessments.findTopByApplicationIdOrderByCreatedAtDescIdDesc(applicationId)
                .orElseThrow(() -> new OriginationException(HttpStatus.NOT_FOUND, "No saved eligibility assessment exists"));
        return response(row, readResult(row), actorLabel(row.getUpdatedBy()));
    }

    @Transactional(readOnly = true)
    public String customerId(String applicationId) {
        return application(applicationId).getCustomerId();
    }

    private LoanApplication application(String id) {
        return applications.findById(id)
                .orElseThrow(() -> new OriginationException(HttpStatus.NOT_FOUND, "Loan application not found"));
    }

    private String actorLabel(String id) {
        return admins.findById(id).map(admin -> admin.getEmail()).orElse(id);
    }

    private ObjectNode readResult(EligibilityAssessment row) {
        try {
            JsonNode value = mapper.readTree(row.getResultJson());
            if (value instanceof ObjectNode object) return object;
        } catch (JsonProcessingException ignored) {
            // Surface corrupted saved data instead of replacing it silently.
        }
        throw new OriginationException(HttpStatus.CONFLICT, "Saved eligibility assessment is unreadable");
    }

    private boolean equivalent(ObjectNode previous, ObjectNode current) {
        return comparable(previous).equals(comparable(current));
    }

    private ObjectNode comparable(ObjectNode result) {
        ObjectNode copy = result.deepCopy();
        copy.remove("calculatedAt");
        if (copy.path("bureauWaiver") instanceof ObjectNode waiver) {
            waiver.remove(java.util.List.of("recordedAt", "recordedBy"));
        }
        return copy;
    }

    private ObjectNode response(EligibilityAssessment row, JsonNode result, String savedBy) {
        ObjectNode response = mapper.createObjectNode();
        response.put("applicationId", row.getApplicationId());
        response.put("assessmentId", row.getId());
        response.put("savedAt", row.getUpdatedAt().toInstant(ZoneOffset.UTC).toString());
        response.put("savedBy", savedBy);
        response.put("assessmentSource", "CLIENT_CALCULATED_INDICATIVE");
        response.set("result", result);
        return response;
    }
}
