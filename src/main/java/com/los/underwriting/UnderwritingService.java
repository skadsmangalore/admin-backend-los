package com.los.underwriting;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.los.customerRepository.CustomerRepository;
import com.los.loanApplication.LoanApplication;
import com.los.loanApplication.LoanApplicationRepository;
import com.los.origination.OriginationException;
import com.los.loanApplication.LoanApplicationFinancials;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Preliminary, evidence-labelled underwriting facts. This is deliberately not
 * an AI model or an approval engine: neither a bureau integration nor an
 * institution-approved model/policy has been configured.
 */
@Service
public class UnderwritingService {
    private static final Set<String> ASSESSABLE_STATUSES = Set.of("PENDING", "UNDER_REVIEW");
    private final LoanApplicationRepository applications;
    private final CustomerRepository customers;
    private final UnderwritingAssessmentRepository assessments;
    private final ObjectMapper mapper;

    public UnderwritingService(LoanApplicationRepository applications, CustomerRepository customers,
                               UnderwritingAssessmentRepository assessments, ObjectMapper mapper) {
        this.applications = applications;
        this.customers = customers;
        this.assessments = assessments;
        this.mapper = mapper;
    }

    @Transactional
    public ObjectNode assess(String applicationId, JsonNode request, String actor) {
        if (request != null && !request.isNull() && (!request.isObject() || !validRequestFields(request))) {
            throw new IllegalArgumentException("Only reviewPath and optional manualCreditScore may be submitted; application facts come from saved records");
        }
        LoanApplication application = application(applicationId);
        if (!ASSESSABLE_STATUSES.contains(application.getStatus())) {
            throw new OriginationException(HttpStatus.CONFLICT, "Submit the application before underwriting assessment");
        }
        var customer = customers.findById(application.getCustomerId())
                .orElseThrow(() -> new OriginationException(HttpStatus.CONFLICT, "The application customer no longer exists"));
        boolean organisation = "Organisation".equalsIgnoreCase(customer.getType()) || "Organization".equalsIgnoreCase(customer.getType());
        if (!organisation && !"Individual".equalsIgnoreCase(customer.getType()))
            throw new OriginationException(HttpStatus.CONFLICT, "Customer type is not supported for underwriting");

        JsonNode saved = savedApplication(application);
        JsonNode customerDetails = saved.path("customerDetails");
        JsonNode income = saved.path("incomeEmployment");
        JsonNode loan = saved.path("loanDetails");
        JsonNode credit = saved.path("creditDetails");
        JsonNode product = saved.path("productSnapshot");

        BigDecimal annualIncome = organisation ? null : decimal(customerDetails.path("annualIncome"));
        String incomeSource = organisation ? "NOT_ASSESSED_ORGANISATION" : "APPLICATION_CUSTOMER_SNAPSHOT";
        if (!organisation && annualIncome == null) {
            annualIncome = firstNumber(income, "annualIncome", "grossAnnualIncome");
            incomeSource = "APPLICATION_INCOME_EMPLOYMENT";
            if (annualIncome == null) {
                BigDecimal monthly = decimal(income.path("grossMonthlyIncome"));
                if (monthly != null) {
                    annualIncome = monthly.multiply(BigDecimal.valueOf(12));
                    incomeSource = "APPLICATION_MONTHLY_INCOME";
                } else {
                    incomeSource = "MISSING";
                }
            }
        }
        BigDecimal obligations = organisation ? null : firstNumber(income, "otherMonthlyObligations", "monthlyObligations");
        String emiStartRule=product.path("emiStartRule").asText("").trim();
        boolean emiNotApplicable="Not Applicable (N/A)".equalsIgnoreCase(emiStartRule) || "N/A".equalsIgnoreCase(emiStartRule);
        BigDecimal proposedEmi = emiNotApplicable ? null : decimal(loan.path("estimatedEmi"));
        BigDecimal loanRate = decimal(loan.path("interestRate"));
        BigDecimal loanTenure = decimal(loan.path("tenureMonths"));
        if (!emiNotApplicable && loanRate != null && loanRate.signum() == 0 && loanTenure != null && loanTenure.signum() > 0
                && application.getAmount() != null) {
            proposedEmi = application.getAmount().divide(loanTenure, 2, RoundingMode.HALF_UP);
        }
        BigDecimal collateralValue = LoanApplicationFinancials.underwritingAssetValue(saved, product);
        BigDecimal amount = application.getAmount();
        BigDecimal dti = null;
        if (annualIncome != null && annualIncome.signum() > 0 && obligations != null && proposedEmi != null) {
            dti = obligations.add(proposedEmi).multiply(BigDecimal.valueOf(1200))
                    .divide(annualIncome, 1, RoundingMode.HALF_UP);
        }
        BigDecimal ltv = amount != null && collateralValue != null && collateralValue.signum() > 0
                ? amount.multiply(BigDecimal.valueOf(100)).divide(collateralValue, 1, RoundingMode.HALF_UP)
                : null;

        Integer savedScore = validScore(credit.path("creditScore"));
        if (savedScore == null) savedScore = validScore(credit.path("cibilScore"));
        if (savedScore == null) savedScore = validScore(credit.path("score"));
        Integer manualScore = manualScore(request);
        if (savedScore != null && manualScore != null) {
            throw new IllegalArgumentException("A saved application score cannot be overridden in an underwriting assessment");
        }
        Integer score = savedScore == null ? manualScore : savedScore;
        String scoreSource = savedScore != null ? "APPLICATION_MANUAL_UNVERIFIED"
                : manualScore != null ? "UNDERWRITER_MANUAL_UNVERIFIED" : "NOT_AVAILABLE";

        List<String> flags = new ArrayList<>();
        flags.add("No verified credit bureau report is attached; credit score is not bureau-verified.");
        flags.add("Income documents have not been verified by this assessment.");
        if (organisation) flags.add("Organisation income, turnover, profit and obligations are not used to calculate eligibility. Staff must review business finances and policy.");
        if (!organisation && (annualIncome == null || annualIncome.signum() == 0)) flags.add("Annual income is unavailable or zero.");
        if (!organisation && obligations == null) flags.add("Monthly obligations are unavailable.");
        if (proposedEmi == null) flags.add("Proposed EMI is unavailable.");
        BigDecimal maximumFoir = decimal(product.path("maximumFoir"));
        if (maximumFoir == null) maximumFoir = decimal(product.path("maximumFoirDbrPercent"));
        if (dti != null && maximumFoir != null && dti.compareTo(maximumFoir) > 0) {
            flags.add("Indicative obligations ratio exceeds the Product Master maximum FOIR; verify income and obligations.");
        }
        if ("Yes".equalsIgnoreCase(saved.path("eligibility").path("existingLoans").asText(""))) {
            flags.add("Existing loans were declared; confirm all liabilities before a decision.");
        }

        String reviewPath = reviewPath(request);
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        String id = "UW-" + UUID.randomUUID();
        ObjectNode response = mapper.createObjectNode();
        response.put("assessmentId", id);
        response.put("applicationId", application.getId());
        response.put("customerId", application.getCustomerId());
        response.put("status", "MANUAL_REVIEW");
        response.put("assessmentType", "MANUAL".equals(reviewPath) ? "MANUAL_REVIEW_REQUEST" : "PRELIMINARY_RULES");
        response.put("modelDecision", "Manual Review");
        response.put("riskBand", "Unassessed");
        response.put("incomeVerified", false);
        response.putNull("fraudRisk");
        response.putNull("confidence");
        putNullable(response, "creditScore", score);
        putNullable(response, "dtiRatio", dti);
        putNullable(response, "ltvRatio", ltv);
        response.put("creditScoreSource", scoreSource);
        response.put("incomeSource", incomeSource);
        response.put("createdAt", now.toString() + "Z");
        response.put("createdBy", actor);
        response.put("explanation", "Preliminary figures from the saved loan application. No trained AI model, verified bureau report, "
                + "fraud model, or approved automatic lending policy is connected. A qualified staff member must review the source evidence and make the decision.");
        ObjectNode workingCapital=WorkingCapitalUnderwriting.calculate(mapper,saved,amount);
        if (workingCapital!=null) {
            response.set("workingCapitalDrawingPower",workingCapital);
            flags.add("Working Capital drawing power is a separate unverified calculation from saved application terms; it is not an eligibility or approval decision.");
        }
        response.set("flags", mapper.valueToTree(flags));
        ObjectNode snapshot = mapper.createObjectNode();
        putNullable(snapshot, "annualIncome", annualIncome);
        putNullable(snapshot, "monthlyObligations", obligations);
        putNullable(snapshot, "proposedEmi", proposedEmi);
        putNullable(snapshot, "loanAmount", amount);
        putNullable(snapshot, "propertyValue", collateralValue);
        putNullable(snapshot, "maximumFoir", maximumFoir);
        snapshot.put("applicationStatus", application.getStatus());
        snapshot.put("applicationVersion", application.getVersion() == null ? -1 : application.getVersion());
        response.set("inputSnapshot", snapshot);

        UnderwritingAssessment row = new UnderwritingAssessment();
        row.setId(id);
        row.setApplicationId(application.getId());
        row.setStatus("MANUAL_REVIEW");
        row.setAssessmentJson(response.toString());
        row.setCreatedBy(actor);
        row.setCreatedAt(now);
        assessments.saveAndFlush(row);
        return response;
    }

    @Transactional(readOnly = true)
    public ObjectNode latest(String applicationId) {
        LoanApplication currentApplication=application(applicationId);
        UnderwritingAssessment row = assessments.findTopByApplicationIdOrderByCreatedAtDescIdDesc(applicationId)
                .orElseThrow(() -> new OriginationException(HttpStatus.NOT_FOUND, "No underwriting assessment exists for this application"));
        ObjectNode result=(ObjectNode) savedJson(row.getAssessmentJson());
        if (result.has("workingCapitalDrawingPower") && !"OPENAI_ADVISORY".equals(result.path("assessmentType").asText())) {
            JsonNode assessedVersion=result.path("inputSnapshot").path("applicationVersion");
            boolean current=currentApplication.getVersion()!=null && assessedVersion.isIntegralNumber()
                    && currentApplication.getVersion().longValue()==assessedVersion.asLong();
            result.put("current",current);
        }
        return result;
    }

    private LoanApplication application(String id) {
        return applications.findById(id)
                .orElseThrow(() -> new OriginationException(HttpStatus.NOT_FOUND, "Loan application not found"));
    }

    private JsonNode savedApplication(LoanApplication application) {
        return savedJson(application.getConfigJson());
    }

    private JsonNode savedJson(String value) {
        try {
            JsonNode json = mapper.readTree(value);
            if (json != null && json.isObject()) return json;
        } catch (JsonProcessingException ignored) {
            // A corrupted saved record must never turn into an invented risk decision.
        }
        throw new OriginationException(HttpStatus.CONFLICT, "Saved assessment data is not readable");
    }

    private boolean validRequestFields(JsonNode request) {
        var names = request.fieldNames();
        while (names.hasNext()) {
            if (!Set.of("manualCreditScore", "reviewPath").contains(names.next())) return false;
        }
        return true;
    }

    private String reviewPath(JsonNode request) {
        if (request == null || !request.has("reviewPath")) return "PRELIMINARY";
        String path = request.path("reviewPath").asText("");
        if (!Set.of("PRELIMINARY", "MANUAL").contains(path)) {
            throw new IllegalArgumentException("reviewPath must be PRELIMINARY or MANUAL");
        }
        return path;
    }

    private Integer manualScore(JsonNode request) {
        if (request == null || !request.hasNonNull("manualCreditScore")) return null;
        Integer score = validScore(request.path("manualCreditScore"));
        if (score == null) throw new IllegalArgumentException("manualCreditScore must be a whole number from 300 to 900");
        return score;
    }

    private Integer validScore(JsonNode value) {
        if (value == null || value.isMissingNode() || value.isNull()) return null;
        String raw = value.asText("").trim();
        if (!raw.matches("[0-9]{3}")) return null;
        int score = Integer.parseInt(raw);
        return score >= 300 && score <= 900 ? score : null;
    }

    private BigDecimal decimal(JsonNode value) {
        if (value == null || value.isMissingNode() || value.isNull()) return null;
        String raw = value.asText("").trim().replace(",", "");
        if (raw.isEmpty()) return null;
        try {
            BigDecimal number = new BigDecimal(raw);
            return number.signum() < 0 ? null : number;
        } catch (NumberFormatException ignored) {
            return null;
        }
    }

    private BigDecimal firstNumber(JsonNode object, String... fields) {
        for (String field : fields) {
            BigDecimal value = decimal(object.path(field));
            if (value != null) return value;
        }
        return null;
    }

    private void putNullable(ObjectNode target, String field, Number value) {
        if (value == null) target.putNull(field);
        else if (value instanceof BigDecimal decimal) target.put(field, decimal);
        else target.put(field, value.intValue());
    }
}
