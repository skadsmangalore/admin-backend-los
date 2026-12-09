package com.los.underwriting;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.los.origination.OriginationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import java.util.Arrays;
import java.util.Set;
import java.util.concurrent.Semaphore;
import java.util.concurrent.locks.ReentrantLock;

@Service
public class AiUnderwritingService {
    private final AiUnderwritingRecords records;
    private final OpenAiUnderwritingClient client;
    private final AiUnderwritingPolicy policy;
    private final ObjectMapper mapper;
    private final Semaphore capacity = new Semaphore(4);
    private final ReentrantLock[] locks = new ReentrantLock[64];

    public AiUnderwritingService(AiUnderwritingRecords records, OpenAiUnderwritingClient client, AiUnderwritingPolicy policy, ObjectMapper mapper) {
        this.records = records; this.client = client; this.policy = policy; this.mapper = mapper;
        Arrays.setAll(locks, i -> new ReentrantLock());
    }

    public ObjectNode assess(String id, JsonNode request, String actor) {
        Integer manualScore = validateRequest(request);
        ReentrantLock lock = locks[Math.floorMod(id.hashCode(), locks.length)];
        if (!lock.tryLock()) throw new OriginationException(HttpStatus.CONFLICT, "An AI assessment is already running. Wait for it to complete.");
        try {
            var snapshot = records.load(id);
            ObjectNode application = json(snapshot.applicationJson()), product = json(snapshot.productJson());
            Integer savedScore = null;
            for (String name : new String[]{"creditScore", "cibilScore", "score"}) {
                Integer value = score(application.path("creditDetails").path(name));
                if (value != null) { savedScore = value; break; }
            }
            if (savedScore != null && manualScore != null) throw new IllegalArgumentException("A saved application score cannot be overridden in AI underwriting");
            Integer creditScore = savedScore == null ? manualScore : savedScore;
            var prepared = policy.prepare(application, product, snapshot.amount(), snapshot.organisation());
            ObjectNode workingCapital = WorkingCapitalUnderwriting.calculate(mapper, application, snapshot.amount());
            var hashInputs = mapper.createArrayNode().add(snapshot.applicationFingerprint())
                    .add(snapshot.productFingerprint()).add(AiUnderwritingPolicy.VERSION).add(client.configuredModel())
                    .add(String.valueOf(creditScore)).add(snapshot.organisation());
            if (workingCapital != null) hashInputs.add("WORKING_CAPITAL_DRAWING_POWER_V2");
            String hash = AiUnderwritingRecords.hash(hashInputs.toString());
            var previous = records.latest(id);
            if (previous.isPresent() && hash.equals(previous.get().path("inputsHash").asText())) return previous.get();
            if (!capacity.tryAcquire()) throw new OriginationException(HttpStatus.TOO_MANY_REQUESTS, "AI underwriting is busy. Retry shortly.");
            OpenAiUnderwritingClient.Answer answer;
            try { answer = client.assess(prepared.input()); }
            finally { capacity.release(); }
            policy.validate(prepared, answer.result());
            ObjectNode result = mapper.createObjectNode();
            result.put("applicationId", snapshot.applicationId()).put("customerId", snapshot.customerId())
                    .put("productId", snapshot.productId()).put("status", "MANUAL_REVIEW").put("assessmentType", "OPENAI_ADVISORY")
                    .put("modelDecision", "Manual Review").put("riskBand", "Unassessed").put("incomeVerified", false)
                    .put("requiresStaffReview", true).put("policyVersion", AiUnderwritingPolicy.VERSION).put("policyApproved", false)
                    .put("organisation", snapshot.organisation())
                    .put("provider", "OPENAI").put("model", answer.model()).put("providerResponseId", answer.responseId())
                    .put("inputsHash", hash).put("applicationFingerprint", snapshot.applicationFingerprint())
                    .put("productFingerprint", snapshot.productFingerprint()).put("current", true);
            if (snapshot.applicationVersion() != null) result.put("applicationVersion", snapshot.applicationVersion());
            if (snapshot.productVersion() != null) result.put("productVersion", snapshot.productVersion());
            result.putNull("confidence"); result.putNull("fraudRisk");
            if (creditScore == null) result.putNull("creditScore"); else result.put("creditScore", creditScore);
            result.put("creditScoreSource", savedScore != null ? "APPLICATION_MANUAL_UNVERIFIED" : manualScore != null ? "UNDERWRITER_MANUAL_UNVERIFIED" : "NOT_AVAILABLE");
            result.set("dtiRatio", answer.result().path("dtiRatio")); result.set("ltvRatio", answer.result().path("ltvRatio"));
            result.set("aiCalculation", answer.result()); result.set("inputSnapshot", prepared.input());
            if (workingCapital != null) result.set("workingCapitalDrawingPower", workingCapital);
            result.put("arithmeticValidated", true);
            var flags = result.putArray("flags");
            flags.add("Provisional comparison only: bank arithmetic policy is pending. Staff review is mandatory; this is not loan approval.");
            flags.add("No verified bureau report is connected. Any displayed credit score is unverified and is not used to infer creditworthiness.");
            flags.add("Income, collateral and documents have not been verified by this assessment.");
            if (workingCapital != null) flags.add("Working Capital drawing power is a separate unverified calculation from saved application terms; it is not an eligibility or approval decision.");
            if (!snapshot.organisation()) flags.add("Uses base income less declared deductions only. Variable, other and co-applicant income are excluded pending bank policy.");
            flags.add("Age, membership, guarantors, category-specific cost/margin rules, fees, insurance and legal checks require separate staff review.");
            if (snapshot.organisation()) flags.add("Organisation income, turnover, profit and obligations are not used to calculate eligibility. Staff must review business finances and policy.");
            if (!prepared.input().path("supportedMonthlyTerms").asBoolean()) flags.add("A standard monthly EMI is unavailable for these loan or repayment terms. Staff must review the product rules.");
            else if (!prepared.input().path("supportedIndicativeLimit").asBoolean()) flags.add("The monthly EMI is only an illustration. This loan's indicative limit and loan-specific eligibility rules require staff review.");
            if (prepared.input().path("supportedIndicativeLimit").asBoolean() && prepared.input().path("maximumFoir").isNull())
                flags.add("The product's maximum FOIR is unavailable. The indicative limit cannot be calculated until an approved limit is configured.");
            String comparison = answer.result().path("comparison").asText();
            if ("INSUFFICIENT_DATA".equals(comparison)) flags.add("Required arithmetic inputs or product limits are missing or unsupported; no indicative amount can be calculated.");
            if ("EXCEEDS_CALCULATED_LIMIT".equals(comparison)) flags.add("Requested amount is outside the provisional calculated range; a credit officer must review it.");
            result.put("explanation", explanation(answer.result(), snapshot.organisation()));
            return records.save(snapshot, result, actor);
        } finally { lock.unlock(); }
    }

    private String explanation(JsonNode calculation, boolean organisation) {
        String amount = calculation.path("indicativeAmount").isNull() ? "unavailable" : "INR " + calculation.path("indicativeAmount").asText();
        String comparison = switch (calculation.path("comparison").asText()) {
            case "WITHIN_CALCULATED_LIMIT" -> "Requested amount is within the provisional arithmetic limit, not confirmed eligible.";
            case "EXCEEDS_CALCULATED_LIMIT" -> "Requested amount is outside the provisional arithmetic range.";
            default -> "Missing or unsupported terms prevent a complete arithmetic comparison.";
        };
        String inputs = organisation
                ? " Uses eligible product repayment terms only for an EMI illustration. Organisation income and eligibility are not assessed. "
                : " Uses current Product Master amount, tenure, rate, minimum income, FOIR and generic LTV limits where available. ";
        return "Independent OpenAI calculation checked by the backend. Indicative amount: " + amount + ". " + comparison + inputs
                + "The Eligibility Calculator was not used or changed. Bank policy and remaining eligibility checks require staff review.";
    }

    private Integer validateRequest(JsonNode request) {
        if (request == null || request.isNull()) return null;
        if (!request.isObject()) throw new IllegalArgumentException("AI underwriting request must be an object");
        var fields = request.fieldNames();
        while (fields.hasNext()) if (!Set.of("reviewPath", "manualCreditScore").contains(fields.next()))
            throw new IllegalArgumentException("Only reviewPath and manualCreditScore may be submitted; saved application facts are used");
        if (request.has("reviewPath") && !"AI".equals(request.path("reviewPath").asText())) throw new IllegalArgumentException("reviewPath must be AI");
        if (!request.hasNonNull("manualCreditScore")) return null;
        Integer value = score(request.path("manualCreditScore"));
        if (value == null) throw new IllegalArgumentException("manualCreditScore must be a whole number from 300 to 900");
        return value;
    }
    private Integer score(JsonNode node) {
        String raw = node.asText("").trim();
        if (!raw.matches("[0-9]{3}")) return null;
        int value = Integer.parseInt(raw); return value >= 300 && value <= 900 ? value : null;
    }
    private ObjectNode json(String value) {
        try { if (mapper.readTree(value) instanceof ObjectNode object) return object; }
        catch (Exception ignored) { }
        throw new OriginationException(HttpStatus.CONFLICT, "Saved underwriting source data is unreadable");
    }
}
