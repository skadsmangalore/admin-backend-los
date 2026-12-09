package com.los.loanProductServiceImpl;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.los.loanProductEntity.LoanBenchmarkRate;
import com.los.loanProductEntity.LoanProduct;
import com.los.loanProductException.DuplicateLoanProductCodeException;
import com.los.loanProductException.LoanProductNotFoundException;
import com.los.loanProductRepository.LoanBenchmarkRateRepository;
import com.los.loanProductRepository.LoanProductRepository;
import com.los.loanProductResponse.BenchmarkRateResponse;
import com.los.loanProductService.LoanProductService;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

@Service
@Transactional
public class LoanProductServiceImpl implements LoanProductService {
    private static final Map<String, String> BENCHMARK_NAMES = Map.of(
            "REPO_RATE", "Repo Rate",
            "MCLR", "MCLR",
            "BASE_RATE", "Base Rate",
            "BANK_INTERNAL_RATE", "Bank Internal Rate"
    );
    private static final List<String> SERVER_MANAGED_FIELDS = List.of(
            "id", "status", "createdBy", "createdAt", "updatedBy", "updatedAt",
            "checkerName", "checkedBy", "approvedAt", "rejectedAt", "rejectionRemarks", "version", "isEnabled"
    );

    private final LoanProductRepository products;
    private final LoanBenchmarkRateRepository benchmarks;
    private final ObjectMapper objectMapper;

    public LoanProductServiceImpl(
            LoanProductRepository products,
            LoanBenchmarkRateRepository benchmarks,
            ObjectMapper objectMapper
    ) {
        this.products = products;
        this.benchmarks = benchmarks;
        this.objectMapper = objectMapper;
    }

    @Override
    @Transactional(readOnly = true)
    public List<JsonNode> list() {
        return products.findAllByOrderByCreatedAtDesc().stream().map(this::toResponse).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public JsonNode get(String id) {
        return toResponse(find(id));
    }

    @Override
    public JsonNode create(JsonNode request, String actor) {
        ObjectNode config = validatedConfig(request);
        config.put("isEnabled", true);
        String code = config.path("productCode").asText();
        if (products.existsByProductCodeIgnoreCase(code)) {
            throw new DuplicateLoanProductCodeException(code);
        }

        LocalDateTime now = LocalDateTime.now();
        LoanProduct product = new LoanProduct();
        product.setId("LP-" + UUID.randomUUID());
        copyIndexedFields(product, config);
        product.setStatus("PENDING");
        product.setConfigJson(writeConfig(config));
        product.setCreatedBy(normalizedActor(actor));
        product.setCreatedAt(now);
        return toResponse(products.saveAndFlush(product));
    }

    @Override
    public JsonNode update(String id, JsonNode request, String actor) {
        LoanProduct product = find(id);
        verifyVersion(product, request);
        requireEnabled(product, "edited");
        ObjectNode config = validatedConfig(request);
        config.put("isEnabled", readConfig(product).path("isEnabled").asBoolean(true));
        String code = config.path("productCode").asText();
        if (products.existsByProductCodeIgnoreCaseAndIdNot(code, id)) {
            throw new DuplicateLoanProductCodeException(code);
        }

        copyIndexedFields(product, config);
        product.setConfigJson(writeConfig(config));
        product.setStatus("PENDING");
        product.setCheckedBy(null);
        product.setApprovedAt(null);
        product.setRejectedAt(null);
        product.setRejectionRemarks(null);
        product.setUpdatedBy(normalizedActor(actor));
        product.setUpdatedAt(LocalDateTime.now());
        return toResponse(products.saveAndFlush(product));
    }

    @Override
    public JsonNode setEnabled(String id, boolean enabled, Long version, String actor) {
        LoanProduct product = find(id);
        if (version != null && product.getVersion() != null && !version.equals(product.getVersion())) {
            throw new ObjectOptimisticLockingFailureException(LoanProduct.class, product.getId());
        }
        ObjectNode config = readConfig(product);
        config.put("isEnabled", enabled);
        product.setConfigJson(writeConfig(config));
        product.setUpdatedBy(normalizedActor(actor));
        product.setUpdatedAt(LocalDateTime.now());
        return toResponse(products.saveAndFlush(product));
    }

    @Override
    public JsonNode approve(String id, String actor) {
        LoanProduct product = find(id);
        requirePending(product, "approved");
        requireEnabled(product, "approved");
        String checker = normalizedActor(actor);
        product.setStatus("APPROVED");
        product.setCheckedBy(checker);
        product.setApprovedAt(LocalDateTime.now());
        product.setRejectedAt(null);
        product.setRejectionRemarks(null);
        product.setUpdatedBy(checker);
        product.setUpdatedAt(LocalDateTime.now());
        return toResponse(products.saveAndFlush(product));
    }

    @Override
    public JsonNode reject(String id, String remarks, String actor) {
        LoanProduct product = find(id);
        requirePending(product, "rejected");
        String checker = normalizedActor(actor);
        product.setStatus("REJECTED");
        product.setCheckedBy(checker);
        product.setRejectedAt(LocalDateTime.now());
        product.setApprovedAt(null);
        product.setRejectionRemarks(remarks.trim());
        product.setUpdatedBy(checker);
        product.setUpdatedAt(LocalDateTime.now());
        return toResponse(products.saveAndFlush(product));
    }

    @Override
    public void delete(String id) {
        LoanProduct product = find(id);
        if ("APPROVED".equals(product.getStatus())) {
            throw new IllegalArgumentException("An approved loan product cannot be deleted");
        }
        products.delete(product);
    }

    @Override
    @Transactional(readOnly = true)
    public List<BenchmarkRateResponse> benchmarks() {
        return benchmarks.findAllByOrderByBenchmarkNameAsc().stream()
                .map(this::benchmarkResponse)
                .toList();
    }

    @Override
    public BenchmarkRateResponse updateBenchmark(String name, BigDecimal rate, String actor) {
        String normalizedName = name.trim().toUpperCase(Locale.ROOT);
        String displayName = BENCHMARK_NAMES.get(normalizedName);
        if (displayName == null) {
            throw new IllegalArgumentException("Unsupported benchmark rate " + normalizedName);
        }
        LoanBenchmarkRate benchmark = benchmarks.findById(normalizedName)
                .orElseGet(() -> {
                    LoanBenchmarkRate missing = new LoanBenchmarkRate();
                    missing.setBenchmarkName(normalizedName);
                    missing.setDisplayName(displayName);
                    return missing;
                });
        benchmark.setBenchmarkRate(rate);
        benchmark.setUpdatedBy(normalizedActor(actor));
        benchmark.setUpdatedAt(LocalDateTime.now());
        return benchmarkResponse(benchmarks.save(benchmark));
    }

    private ObjectNode validatedConfig(JsonNode request) {
        if (request == null || !request.isObject()) {
            throw new IllegalArgumentException("Loan product request must be a JSON object");
        }
        ObjectNode config = ((ObjectNode) request).deepCopy();
        SERVER_MANAGED_FIELDS.forEach(config::remove);

        String productCode = requiredText(config, "productCode", 50).toUpperCase(Locale.ROOT);
        String productName = requiredText(config, "productName", 200);
        String categoryGroup = requiredText(config, "categoryGroup", 80);
        String category = requiredText(config, "category", 80);
        config.put("productCode", productCode);
        config.put("productName", productName);
        config.put("categoryGroup", categoryGroup);
        config.put("category", category);

        if ("LAP".equalsIgnoreCase(category)) {
            for (String field : List.of("lapEncumbranceCertificateRequired", "lapPropertyDocumentRequired", "lapTaxPaidReceiptRequired")) {
                String value=config.path(field).asText("").trim();
                if (!value.isEmpty() && !"YES".equalsIgnoreCase(value) && !"NO".equalsIgnoreCase(value))
                    throw new IllegalArgumentException(field + " must be YES or NO");
            }
        }

        BigDecimal minimum = requiredNonNegativeNumber(config, "minimumAmount");
        BigDecimal maximum = requiredNonNegativeNumber(config, "maximumAmount");
        if (minimum.stripTrailingZeros().scale() > 0 || maximum.stripTrailingZeros().scale() > 0
                || minimum.compareTo(new BigDecimal("99999999")) > 0 || maximum.compareTo(new BigDecimal("99999999")) > 0) {
            throw new IllegalArgumentException("Product amounts must be whole rupees with at most 8 digits");
        }
        if (minimum.compareTo(maximum) > 0) {
            throw new IllegalArgumentException("maximumAmount must be greater than or equal to minimumAmount");
        }
        refreshFloatingOdRates(config, true);
        validateSlabs(config, minimum, maximum);
        int minimumAge = requiredAge(config, "minimumAge");
        int maximumAge = requiredAge(config, "maximumAge");
        if (maximumAge < minimumAge) {
            throw new IllegalArgumentException("maximumAge must be greater than or equal to minimumAge");
        }
        LocalDate effectiveFrom = requiredDate(config, "effectiveFrom");
        LocalDate effectiveTo = requiredDate(config, "effectiveTo");
        if (effectiveTo.isBefore(effectiveFrom)) {
            throw new IllegalArgumentException("effectiveTo must not be before effectiveFrom");
        }
        optionalPercentage(config, "interestRate");
        if ("CC".equalsIgnoreCase(category)) {
            optionalWholeNumber(config, "ccSanctionedLimit", 99999999);
            optionalWholeNumber(config, "ccMaxReceivableAgeDays", 999);
            {
                config.put("ccDrawingPowerApplicable", "YES");
                String basis=config.path("ccDrawingPowerBasis").asText("").trim();
                boolean stock=com.los.common.CashCreditBasis.usesStock(basis);
                boolean receivables=com.los.common.CashCreditBasis.usesReceivables(basis);
                if (!stock && !receivables && !com.los.common.CashCreditBasis.isBankAssessment(basis))
                    throw new IllegalArgumentException("Select a valid cash-credit drawing power basis");
                if (receivables) config.put("ccBookDebtsConsidered", "YES");
                if(stock || receivables) {
                    if(requiredNonNegativeNumber(config,"ccSanctionedLimit").signum()==0)
                        throw new IllegalArgumentException("CC sanctioned limit must be greater than zero");
                    if(stock) { requiredNonNegativeNumber(config,"ccStockMarginPercent"); optionalPercentage(config,"ccStockMarginPercent"); }
                    if(receivables) {
                        requiredNonNegativeNumber(config,"ccReceivableMarginPercent"); optionalPercentage(config,"ccReceivableMarginPercent");
                        if(!"YES".equalsIgnoreCase(config.path("ccBookDebtsConsidered").asText("")))
                            throw new IllegalArgumentException("Book debts must be considered when drawing power includes receivables");
                        if(requiredNonNegativeNumber(config,"ccMaxReceivableAgeDays").signum()==0)
                            throw new IllegalArgumentException("Maximum receivable age must be greater than zero");
                    }
                }
            }
        }
        if ("OD".equalsIgnoreCase(category)) {
            optionalWholeNumber(config, "odSanctionedLimit", 99999999);
            String facility=config.path("odFacility").asText("").trim();
            if (!facility.isEmpty()) {
                boolean stock="OD against Stock".equalsIgnoreCase(facility);
                boolean fd="OD against FD".equalsIgnoreCase(facility);
                if (!stock && !fd) throw new IllegalArgumentException("Select a valid OD facility");
                config.put("odFacility", stock ? "OD against Stock" : "OD against FD");
                config.put("odDrawingPowerApplicable", "YES");
                String basis=config.path("odDrawingPowerBasis").asText("").trim();
                if (stock && !"Stock".equalsIgnoreCase(basis))
                    throw new IllegalArgumentException("OD against Stock requires the Stock drawing power basis");
                if (fd && !"FD Value".equalsIgnoreCase(basis) && !"FD Lien Value".equalsIgnoreCase(basis))
                    throw new IllegalArgumentException("OD against FD requires an FD drawing power basis");
                if(fd) {
                    optionalPercentage(config,"odFdSpreadPercent");
                    optionalWholeNumber(config,"odBufferDays",99999);
                    if (!config.hasNonNull("odBufferDays") || config.path("odBufferDays").asText("").isBlank())
                        config.put("odBufferDays",0);
                    else config.put("odBufferDays",requiredNonNegativeNumber(config,"odBufferDays").intValueExact());
                    config.putNull("minTenureMonths");
                    config.putNull("maxTenureMonths");
                }
                if (stock) {
                    if (requiredNonNegativeNumber(config,"odSanctionedLimit").signum()==0)
                        throw new IllegalArgumentException("OD sanctioned limit must be greater than zero");
                    requiredNonNegativeNumber(config,"odMarginPercent");
                    optionalPercentage(config,"odMarginPercent");
                    String statement=config.path("odStockStatementRequired").asText("").trim();
                    if (!"YES".equalsIgnoreCase(statement) && !"NO".equalsIgnoreCase(statement))
                        throw new IllegalArgumentException("Select whether a stock statement is required");
                    if ("YES".equalsIgnoreCase(statement)) requiredText(config,"odStockStatementFrequency",100);
                }
            }
        }
        if ("DL".equalsIgnoreCase(category)) {
            optionalWholeNumber(config, "dlNoticePeriodDays", 999);
            String securityRequired=config.path("dlSecurityRequired").asText("").trim();
            if (!securityRequired.isEmpty() && !"YES".equalsIgnoreCase(securityRequired) && !"NO".equalsIgnoreCase(securityRequired))
                throw new IllegalArgumentException("Security Required must be YES or NO");
            if ("YES".equalsIgnoreCase(securityRequired)) requiredText(config,"dlSecurityType",200);
            if ("NO".equalsIgnoreCase(securityRequired)) config.put("dlSecurityType","");
        }
        if ("EDUCATION_LOAN".equalsIgnoreCase(category)) {
            optionalWholeNumber(config, "maximumCourseDurationMonths", 9999);
        }
        if ("YES".equalsIgnoreCase(config.path("moratorium").asText(""))) {
            optionalWholeNumber(config, "moratoriumPeriod", 999);
            if ("EDUCATION_LOAN".equalsIgnoreCase(category)) {
                optionalWholeNumber(config, "gracePeriodAfterCourseMonths", 999);
            }
        }
        if ("CROP_LOAN".equalsIgnoreCase(category)) {
            optionalWholeNumber(config, "cultivationCost", 9999999);
            optionalWholeNumber(config, "cropCycleDuration", 999);
        }
        if (config.hasNonNull("graceDays") && !config.path("graceDays").asText("").isBlank()) {
            BigDecimal days = requiredNonNegativeNumber(config, "graceDays");
            if (days.stripTrailingZeros().scale() > 0 || days.compareTo(new BigDecimal("9999")) > 0) {
                throw new IllegalArgumentException("graceDays must be a whole number with at most 4 digits");
            }
        }
        if ("YES".equalsIgnoreCase(config.path("existingLoanAllowed").asText(""))) {
            BigDecimal obligations = requiredNonNegativeNumber(config, "maximumExistingObligations");
            if (obligations.compareTo(new BigDecimal("99999999.99")) > 0 || obligations.stripTrailingZeros().scale() > 2) {
                throw new IllegalArgumentException("maximumExistingObligations must have at most 8 digits before and 2 digits after the decimal point");
            }
        }
        config.remove("maximumFoir");
        config.remove("foirReferMargin");

        JsonNode branches = config.get("availabilityBranches");
        if (branches == null || !branches.isArray() || branches.isEmpty()) {
            throw new IllegalArgumentException("availabilityBranches must contain at least one branch");
        }
        JsonNode customerTypes = config.get("customerType");
        if (customerTypes == null || !customerTypes.isArray() || customerTypes.isEmpty()) {
            throw new IllegalArgumentException("customerType must contain at least one customer type");
        }
        return config;
    }

    /** Resolve the current OD product quote from the bank's benchmark, not a browser-supplied rate. */
    private void refreshFloatingOdRates(ObjectNode config, boolean saving) {
        if (!"OD".equalsIgnoreCase(config.path("category").asText(""))
                || !config.path("interestApplicable").asBoolean(false)) return;
        if ("OD against FD".equalsIgnoreCase(config.path("odFacility").asText("").trim())) {
            if (saving) {
                if (!"Fixed Rate".equalsIgnoreCase(config.path("interestRateType").asText("")))
                    throw new IllegalArgumentException("OD against FD requires a single FD spread, not interest slabs");
                BigDecimal spread=requiredNonNegativeNumber(config,"odFdSpreadPercent");
                if (spread.compareTo(BigDecimal.valueOf(100))>0 || spread.stripTrailingZeros().scale()>4)
                    throw new IllegalArgumentException("FD spread must be between 0 and 100, with up to 4 decimal places");
            }
            // The FD rate is specific to each application, so no product-level quote can be supplied.
            config.putNull("interestRate");
            config.put("interestRateSource", "");
            config.putNull("spreadRate");
            return;
        }
        if (!"Floating".equalsIgnoreCase(config.path("interestType").asText(""))) return;
        if ("Slab Based".equalsIgnoreCase(config.path("interestRateType").asText(""))) {
            JsonNode slabs=config.path("slabInterestRates");
            if (!slabs.isArray()) {
                if (saving) throw new IllegalArgumentException("Floating OD interest slabs are required");
                return;
            }
            for (JsonNode item : slabs) {
                if (!(item instanceof ObjectNode row)) {
                    if (saving) throw new IllegalArgumentException("Floating OD interest slab must be an object");
                    continue;
                }
                applyFloatingOdRate(row,"benchmark","spread","interestRate",true,saving);
            }
        } else {
            applyFloatingOdRate(config,"interestRateSource","spreadRate","interestRate",false,saving);
        }
    }

    private void applyFloatingOdRate(ObjectNode target, String benchmarkField, String spreadField,
                                     String rateField, boolean slab, boolean saving) {
        try {
            String name=requiredText(target,benchmarkField,50).toUpperCase(Locale.ROOT);
            if (!BENCHMARK_NAMES.containsKey(name)) throw new IllegalArgumentException("Unsupported benchmark " + name);
            LoanBenchmarkRate benchmark=benchmarks.findById(name)
                .orElseThrow(()->new IllegalArgumentException("The selected benchmark is not available"));
            BigDecimal base=benchmark.getBenchmarkRate();
            BigDecimal spread=requiredNonNegativeNumber(target,spreadField);
            if (base==null || base.signum()<0 || base.compareTo(BigDecimal.valueOf(100))>0
                    || spread.compareTo(BigDecimal.valueOf(100))>0 || spread.stripTrailingZeros().scale()>4)
                throw new IllegalArgumentException("Benchmark and spread must be between 0 and 100, with up to 4 decimal places");
            BigDecimal calculated=base.add(spread).setScale(slab?2:4,RoundingMode.HALF_UP);
            if (calculated.compareTo(BigDecimal.valueOf(100))>0) throw new IllegalArgumentException("Benchmark plus spread cannot exceed 100%");
            if (saving) {
                BigDecimal supplied=requiredNonNegativeNumber(target,rateField);
                if (supplied.compareTo(calculated)!=0)
                    throw new IllegalArgumentException("Benchmark rate or spread changed. Refresh the product and review the interest rate before saving.");
            }
            target.put(rateField,calculated);
            if (slab) target.put("benchmarkRate",base);
        } catch (IllegalArgumentException ex) {
            if (saving) throw ex;
            target.putNull(rateField);
            if (slab) target.putNull("benchmarkRate");
        }
    }

    private void validateSlabs(ObjectNode config, BigDecimal minimum, BigDecimal maximum) {
        if (!"Slab Based".equalsIgnoreCase(config.path("interestRateType").asText(""))) return;
        JsonNode slabs = config.path("slabInterestRates");
        if (!slabs.isArray() || slabs.isEmpty()) throw new IllegalArgumentException("At least one interest-rate slab is required");
        BigDecimal expectedFrom = minimum;
        BigDecimal lastTo = null;
        for (JsonNode slab : slabs) {
            if (!slab.isObject()) throw new IllegalArgumentException("Interest-rate slab must be an object");
            ObjectNode row = (ObjectNode) slab;
            BigDecimal from = requiredNonNegativeNumber(row, "fromAmount");
            BigDecimal to = requiredNonNegativeNumber(row, "toAmount");
            if (from.compareTo(expectedFrom) != 0 || to.compareTo(from) <= 0 || to.compareTo(maximum) > 0)
                throw new IllegalArgumentException("Interest-rate slabs must cover the product range consecutively");
            boolean floating = "Floating".equalsIgnoreCase(config.path("interestType").asText(""));
            if (floating) {
                BigDecimal spread = requiredNonNegativeNumber(row, "spread");
                if (spread.compareTo(BigDecimal.valueOf(100)) > 0)
                    throw new IllegalArgumentException("Interest-rate slab spread must be between 0 and 100");
            }
            String rateField = floating ? "interestRate" : "rate";
            BigDecimal rate = requiredNonNegativeNumber(row, rateField);
            if (rate.compareTo(BigDecimal.valueOf(100)) > 0) throw new IllegalArgumentException("Interest-rate slab rate must be between 0 and 100");
            lastTo = to;
            expectedFrom = to.add(BigDecimal.ONE);
        }
        if (lastTo.compareTo(maximum) != 0) throw new IllegalArgumentException("The final interest-rate slab must end at the product maximum amount");
    }

    private String requiredText(ObjectNode config, String field, int maxLength) {
        String value = config.path(field).asText("").trim();
        if (value.isEmpty()) throw new IllegalArgumentException(field + " is required");
        if (value.length() > maxLength) {
            throw new IllegalArgumentException(field + " cannot exceed " + maxLength + " characters");
        }
        return value;
    }

    private BigDecimal requiredNonNegativeNumber(ObjectNode config, String field) {
        JsonNode value = config.get(field);
        if (value == null || value.isNull() || value.asText("").isBlank()) {
            throw new IllegalArgumentException(field + " is required");
        }
        BigDecimal number = decimal(value, field);
        if (number.signum() < 0) throw new IllegalArgumentException(field + " cannot be negative");
        return number;
    }

    private void optionalWholeNumber(ObjectNode config, String field, int max) {
        JsonNode value = config.get(field);
        if (value == null || value.isNull() || value.asText("").isBlank()) return;
        BigDecimal number = requiredNonNegativeNumber(config, field);
        if (number.stripTrailingZeros().scale() > 0 || number.compareTo(BigDecimal.valueOf(max)) > 0) {
            throw new IllegalArgumentException(field + " must be a whole number from 0 to " + max);
        }
    }

    private int requiredAge(ObjectNode config, String field) {
        JsonNode value = config.get(field);
        if (value == null || value.isNull() || value.asText("").isBlank()) {
            throw new IllegalArgumentException(field + " is required");
        }
        BigDecimal number = decimal(value, field);
        try {
            int age = number.intValueExact();
            if (age >= 18 && age <= 999) return age;
        } catch (ArithmeticException ignored) {
        }
        throw new IllegalArgumentException(field + " must be a whole number from 18 to 999");
    }

    private LocalDate requiredDate(ObjectNode config, String field) {
        String value = requiredText(config, field, 10);
        try {
            return LocalDate.parse(value);
        } catch (DateTimeParseException exception) {
            throw new IllegalArgumentException(field + " must be a valid date in YYYY-MM-DD format");
        }
    }

    private void optionalPercentage(ObjectNode config, String field) {
        JsonNode value = config.get(field);
        if (value == null || value.isNull() || value.asText("").isBlank()) return;
        BigDecimal number = decimal(value, field);
        if (number.signum() < 0 || number.compareTo(new BigDecimal("100")) > 0) {
            throw new IllegalArgumentException(field + " must be between 0 and 100");
        }
    }

    private BigDecimal decimal(JsonNode value, String field) {
        try {
            return new BigDecimal(value.asText());
        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException(field + " must be a valid number");
        }
    }

    private void copyIndexedFields(LoanProduct product, ObjectNode config) {
        product.setProductCode(config.path("productCode").asText());
        product.setProductName(config.path("productName").asText());
        product.setCategoryGroup(config.path("categoryGroup").asText());
        product.setCategory(config.path("category").asText());
    }

    private String writeConfig(ObjectNode config) {
        try {
            return objectMapper.writeValueAsString(config);
        } catch (JsonProcessingException exception) {
            throw new IllegalArgumentException("Loan product configuration is not valid JSON");
        }
    }

    private JsonNode toResponse(LoanProduct product) {
        ObjectNode response = readConfig(product);
        refreshFloatingOdRates(response, false);
        if (!response.has("isEnabled")) response.put("isEnabled", true);
        response.put("id", product.getId());
        response.put("productCode", product.getProductCode());
        response.put("productName", product.getProductName());
        response.put("categoryGroup", product.getCategoryGroup());
        response.put("category", product.getCategory());
        if ("CC".equalsIgnoreCase(product.getCategory())) {
            response.put("ccDrawingPowerApplicable", "YES");
            if (com.los.common.CashCreditBasis.usesReceivables(response.path("ccDrawingPowerBasis").asText("")))
                response.put("ccBookDebtsConsidered", "YES");
        }
        response.put("status", product.getStatus());
        put(response, "createdBy", product.getCreatedBy());
        put(response, "createdAt", product.getCreatedAt());
        put(response, "updatedBy", product.getUpdatedBy());
        put(response, "updatedAt", product.getUpdatedAt());
        put(response, "checkerName", product.getCheckedBy());
        put(response, "checkedBy", product.getCheckedBy());
        put(response, "approvedAt", product.getApprovedAt());
        put(response, "rejectedAt", product.getRejectedAt());
        put(response, "rejectionRemarks", product.getRejectionRemarks());
        if (product.getVersion() != null) response.put("version", product.getVersion());
        return response;
    }

    private ObjectNode readConfig(LoanProduct product) {
        try {
            return (ObjectNode) objectMapper.readTree(product.getConfigJson());
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Stored loan product configuration is invalid", exception);
        }
    }

    private void put(ObjectNode response, String field, Object value) {
        if (value == null) {
            response.putNull(field);
        } else {
            response.put(field, value.toString());
        }
    }

    private void verifyVersion(LoanProduct product, JsonNode request) {
        JsonNode version = request == null ? null : request.get("version");
        if (version != null && version.canConvertToLong() && product.getVersion() != null
                && version.longValue() != product.getVersion()) {
            throw new ObjectOptimisticLockingFailureException(LoanProduct.class, product.getId());
        }
    }

    private void requireEnabled(LoanProduct product, String action) {
        if (!readConfig(product).path("isEnabled").asBoolean(true)) {
            throw new IllegalArgumentException("A disabled loan product cannot be " + action + "; enable it first");
        }
    }

    private void requirePending(LoanProduct product, String action) {
        if (!"PENDING".equals(product.getStatus())) {
            throw new IllegalArgumentException(
                    "Only a pending loan product can be " + action + "; current status is " + product.getStatus());
        }
    }

    private LoanProduct find(String id) {
        return products.findById(id).orElseThrow(() -> new LoanProductNotFoundException(id));
    }

    private BenchmarkRateResponse benchmarkResponse(LoanBenchmarkRate benchmark) {
        return new BenchmarkRateResponse(
                benchmark.getBenchmarkName(), benchmark.getDisplayName(), benchmark.getBenchmarkRate());
    }

    private String normalizedActor(String actor) {
        return actor == null || actor.isBlank() ? "SYSTEM" : actor.trim();
    }
}
