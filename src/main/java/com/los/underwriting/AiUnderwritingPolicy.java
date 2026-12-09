package com.los.underwriting;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.los.origination.OriginationException;
import com.los.loanApplication.LoanApplicationFinancials;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.List;
import java.util.Set;

@Component
public class AiUnderwritingPolicy {
    public static final String VERSION = "PROVISIONAL_MONTHLY_V6";
    static final List<String> NUMBERS = List.of("monthlyIncome", "proposedEmi", "dtiRatio", "ltvRatio", "indicativeAmount");
    private static final Set<String> MONTHLY_EMI_LOAN_TYPES = Set.of(
            "PERSONAL_LOAN", "TERM_LOAN", "HOME_LOAN", "VEHICLE_LOAN", "EDUCATION_LOAN", "GOLD_LOAN",
            "BUSINESS_LOAN", "MSME_LOAN", "WORKING_CAPITAL_LOAN", "CROP_LOAN", "SHORT_TERM_CROP_LOAN",
            "TRACTOR_LOAN", "AGRICULTURAL_GOLD_LOAN", "FARM_EQUIPMENT_LOAN", "ALLIED_AGRICULTURE_LOANS",
            "LONG_TERM_AGRI_LOAN", "LAP");
    private static final MathContext MC = MathContext.DECIMAL128;
    private final ObjectMapper mapper;

    public AiUnderwritingPolicy(ObjectMapper mapper) { this.mapper = mapper; }
    public record Prepared(ObjectNode input, ObjectNode expected) {}

    public Prepared prepare(JsonNode application, JsonNode product, BigDecimal amount) {
        return prepare(application, product, amount, false);
    }

    public Prepared prepare(JsonNode application, JsonNode product, BigDecimal amount, boolean organisation) {
        JsonNode income = application.path("incomeEmployment"), loan = application.path("loanDetails");
        ObjectNode input = mapper.createObjectNode();
        BigDecimal gross = organisation ? null : number(income.path("grossMonthlyIncome"));
        if (!organisation && gross == null) {
            BigDecimal annual = first(income, "annualIncome", "grossAnnualIncome");
            if (annual == null) annual = number(application.path("customerDetails").path("annualIncome"));
            if (annual != null) gross = annual.divide(BigDecimal.valueOf(12), MC);
        }
        put(input, "grossMonthlyIncome", gross);
        put(input, "monthlyDeductions", organisation ? null : number(income.path("monthlyDeductions")));
        put(input, "monthlyObligations", organisation ? null : first(income, "otherMonthlyObligations", "monthlyObligations"));
        put(input, "requestedAmount", amount != null && amount.signum() > 0 ? amount : null);
        BigDecimal asset = LoanApplicationFinancials.underwritingAssetValue(application, product);
        put(input, "propertyValue", asset == null ? null : number(mapper.valueToTree(asset)));
        put(input, "tenureMonths", number(loan.path("tenureMonths")));
        for (String field : List.of("interestRate", "minTenureMonths", "maxTenureMonths", "minimumMonthlyIncome", "ltvPercent"))
            put(input, field, number(product.path(field)));
        put(input, "minAmount", first(product, "minimumAmount", "minAmount"));
        put(input, "maxAmount", first(product, "maximumAmount", "maxAmount"));
        put(input, "maximumFoir", first(product, "maximumFoir", "maximumFoirDbrPercent"));
        String method = monthlyMethod(product.path("calculationMethod").asText(""));
        input.put("calculationMethod", method);
        String secured = product.path("secured").asText("").trim();
        input.put("secured", "YES".equalsIgnoreCase(secured) ? "Yes" : "NO".equalsIgnoreCase(secured) ? "No" : "UNKNOWN");
        String loanType = loan.path("loanType").asText("").trim();
        String productType = product.path("category").asText("").trim();
        boolean supported = MONTHLY_EMI_LOAN_TYPES.contains(loanType)
                && (productType.isEmpty() || productType.equalsIgnoreCase(loanType))
                && "Fixed".equals(product.path("interestType").asText())
                && "Fixed Rate".equals(product.path("interestRateType").asText())
                && Set.of("Flat", "Reducing").contains(method)
                && monthly(product.path("frequency")) && monthly(product.path("installmentFreq"))
                && monthlyOrEmpty(loan.path("repaymentFrequency"))
                && !"Yes".equalsIgnoreCase(product.path("moratorium").asText())
                && !"Yes".equalsIgnoreCase(product.path("dlMoratoriumApplicable").asText())
                && "Next Month".equalsIgnoreCase(product.path("emiStartRule").asText("").trim())
                && noGrace(product.path("gracePrincipal"), "PERSONAL_LOAN".equals(loanType))
                && noGrace(product.path("graceInterest"), "PERSONAL_LOAN".equals(loanType))
                && isEmi(product.path("repaymentType"));
        BigDecimal savedRate = number(loan.path("interestRate")), rate = number(input.path("interestRate"));
        supported &= savedRate != null && rate != null && savedRate.compareTo(rate) == 0 && rate.compareTo(BigDecimal.valueOf(100)) <= 0;
        input.put("supportedMonthlyTerms", supported);
        // Other products can show a standard EMI illustration, but not an eligibility limit
        // until their loan-specific income, collateral and policy rules are available.
        input.put("supportedIndicativeLimit", !organisation && Set.of("TERM_LOAN", "PERSONAL_LOAN").contains(loanType));
        return new Prepared(input, calculate(input));
    }

    private ObjectNode calculate(ObjectNode input) {
        ObjectNode result = mapper.createObjectNode();
        BigDecimal gross = number(input.path("grossMonthlyIncome")), deductions = number(input.path("monthlyDeductions"));
        BigDecimal monthly = gross == null || deductions == null ? null : gross.subtract(deductions).max(BigDecimal.ZERO);
        BigDecimal amount = number(input.path("requestedAmount")), value = number(input.path("propertyValue"));
        BigDecimal obligations = number(input.path("monthlyObligations")), months = number(input.path("tenureMonths"));
        BigDecimal rate = number(input.path("interestRate")), factor = null;
        if (input.path("supportedMonthlyTerms").asBoolean() && amount != null && months != null
                && months.signum() > 0 && months.compareTo(BigDecimal.valueOf(1200)) <= 0 && months.stripTrailingZeros().scale() <= 0
                && inRange(months, number(input.path("minTenureMonths")), number(input.path("maxTenureMonths")))) {
            if (rate.signum() == 0) factor = BigDecimal.ONE.divide(months, MC);
            else if ("Flat".equals(input.path("calculationMethod").asText()))
                factor = BigDecimal.ONE.add(rate.multiply(months).divide(BigDecimal.valueOf(1200), MC)).divide(months, MC);
            else {
                BigDecimal r = rate.divide(BigDecimal.valueOf(1200), MC);
                BigDecimal power = BigDecimal.ONE.add(r).pow(months.intValueExact(), MC);
                factor = r.multiply(power, MC).divide(power.subtract(BigDecimal.ONE), MC);
            }
        }
        BigDecimal emi = factor == null ? null : amount.multiply(factor, MC);
        BigDecimal dti = monthly == null || monthly.signum() == 0 || emi == null || obligations == null ? null
                : obligations.add(emi).multiply(BigDecimal.valueOf(100)).divide(monthly, MC);
        BigDecimal ltv = amount == null || value == null || value.signum() == 0 ? null
                : amount.multiply(BigDecimal.valueOf(100)).divide(value, MC);
        BigDecimal foir = number(input.path("maximumFoir")), min = number(input.path("minAmount")), max = number(input.path("maxAmount"));
        BigDecimal minimumIncome = number(input.path("minimumMonthlyIncome"));
        BigDecimal capacity = null;
        String secured = input.path("secured").asText();
        if (input.path("supportedIndicativeLimit").asBoolean() && factor != null && monthly != null && monthly.signum() > 0 && obligations != null && foir != null
                && foir.signum() > 0 && foir.compareTo(BigDecimal.valueOf(100)) <= 0 && minimumIncome != null
                && min != null && max != null && max.signum() > 0 && min.compareTo(max) <= 0 && !"UNKNOWN".equals(secured)) {
            capacity = monthly.multiply(foir).divide(BigDecimal.valueOf(100), MC).subtract(obligations).max(BigDecimal.ZERO)
                    .divide(factor, MC).min(max);
            if ("Yes".equals(secured)) {
                BigDecimal limit = number(input.path("ltvPercent"));
                if (limit == null || limit.signum() <= 0 || limit.compareTo(BigDecimal.valueOf(100)) > 0 || value == null || value.signum() <= 0) capacity = null;
                else capacity = capacity.min(value.multiply(limit).divide(BigDecimal.valueOf(100), MC));
            }
            if (capacity != null && (capacity.compareTo(min) < 0 || monthly.compareTo(minimumIncome) < 0)) capacity = BigDecimal.ZERO;
        }
        put(result, "monthlyIncome", round(monthly, 2));
        put(result, "proposedEmi", round(emi, 2));
        put(result, "dtiRatio", round(dti, 2));
        put(result, "ltvRatio", round(ltv, 2));
        put(result, "indicativeAmount", capacity == null ? null : capacity.setScale(0, RoundingMode.FLOOR));
        result.put("comparison", capacity == null || amount == null ? "INSUFFICIENT_DATA"
                : amount.compareTo(capacity.setScale(0, RoundingMode.FLOOR)) <= 0 && amount.compareTo(min) >= 0
                ? "WITHIN_CALCULATED_LIMIT" : "EXCEEDS_CALCULATED_LIMIT");
        return result;
    }

    public void validate(Prepared prepared, JsonNode actual) {
        if (actual == null || !actual.isObject() || actual.size() != NUMBERS.size() + 1) throw invalid();
        for (String field : NUMBERS) {
            JsonNode expected = prepared.expected().path(field), received = actual.path(field);
            if (expected.isNull()) { if (!received.isNull()) throw invalid(); }
            else if (!received.isNumber() || received.decimalValue().subtract(expected.decimalValue()).abs().compareTo(new BigDecimal("0.01")) > 0)
                throw invalid();
            if ("indicativeAmount".equals(field) && !expected.isNull() && expected.decimalValue().compareTo(received.decimalValue()) != 0)
                throw invalid();
        }
        if (!prepared.expected().path("comparison").equals(actual.path("comparison"))) throw invalid();
    }

    private OriginationException invalid() { return new OriginationException(HttpStatus.BAD_GATEWAY, "AI calculation did not pass backend validation. No assessment was saved; use manual review or retry."); }
    private boolean monthlyOrEmpty(JsonNode value) { return value.asText("").isBlank() || "Monthly".equalsIgnoreCase(value.asText()); }
    private boolean monthly(JsonNode value) { return "Monthly".equalsIgnoreCase(value.asText("").trim()); }
    private boolean noGrace(JsonNode value, boolean required) {
        if (value.isMissingNode() || value.isNull() || value.asText("").isBlank()) return !required;
        BigDecimal grace = number(value);
        return grace != null && grace.signum() == 0;
    }
    private String monthlyMethod(String value) {
        return switch (value.trim()) {
            case "Flat" -> "Flat";
            case "Reducing", "Monthly Reducing Balance", "Reducing Balance / Monthly Reducing" -> "Reducing";
            default -> "UNSUPPORTED";
        };
    }
    private boolean isEmi(JsonNode value) {
        String repayment = value.asText("").trim();
        return "EMI".equalsIgnoreCase(repayment) || "Installment/EMI".equalsIgnoreCase(repayment);
    }
    private boolean inRange(BigDecimal value, BigDecimal min, BigDecimal max) { return min != null && max != null && min.compareTo(max) <= 0 && value.compareTo(min) >= 0 && value.compareTo(max) <= 0; }
    private BigDecimal round(BigDecimal value, int scale) { return value == null ? null : value.setScale(scale, RoundingMode.HALF_UP); }
    private BigDecimal first(JsonNode node, String... names) { for (String name : names) { BigDecimal value = number(node.path(name)); if (value != null) return value; } return null; }
    static BigDecimal number(JsonNode node) {
        if (node.isNumber()) {
            BigDecimal value = node.decimalValue();
            return value.signum() >= 0 && value.scale() <= 34 && value.precision() <= 40
                    && value.compareTo(new BigDecimal("1000000000000000")) <= 0 ? value : null;
        }
        if (!node.isNumber() && !node.isTextual()) return null;
        String text = node.asText().trim().replace(",", "");
        if (text.length() > 30 || !text.matches("[0-9]+(\\.[0-9]{1,12})?")) return null;
        try { BigDecimal value = new BigDecimal(text); return value.compareTo(new BigDecimal("1000000000000000")) <= 0 ? value : null; }
        catch (NumberFormatException e) { return null; }
    }
    static void put(ObjectNode node, String field, BigDecimal value) { if (value == null) node.putNull(field); else node.put(field, value); }
}
