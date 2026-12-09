package com.los.underwriting;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.los.customerRepository.CustomerRepository;
import com.los.loanApplication.LoanApplication;
import com.los.loanApplication.LoanApplicationRepository;
import com.los.loanProductEntity.LoanProduct;
import com.los.loanProductRepository.LoanProductRepository;
import com.los.origination.OriginationException;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.HexFormat;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

@Component
public class AiUnderwritingRecords {
    private final LoanApplicationRepository applications;
    private final LoanProductRepository products;
    private final CustomerRepository customers;
    private final UnderwritingAssessmentRepository assessments;
    private final EntityManager em;
    private final ObjectMapper mapper;

    public AiUnderwritingRecords(LoanApplicationRepository applications, LoanProductRepository products,
            CustomerRepository customers, UnderwritingAssessmentRepository assessments, EntityManager em, ObjectMapper mapper) {
        this.applications = applications; this.products = products; this.customers = customers;
        this.assessments = assessments; this.em = em; this.mapper = mapper;
    }

    public record Snapshot(String applicationId, String customerId, String productId, String applicationJson,
            String productJson, BigDecimal amount, String applicationFingerprint, String productFingerprint,
            Long applicationVersion, Long productVersion, boolean organisation) {}

    @Transactional(readOnly = true)
    public Snapshot load(String id) {
        LoanApplication application = applications.findById(id).orElseThrow(() -> new OriginationException(HttpStatus.NOT_FOUND, "Loan application not found"));
        if (!Set.of("PENDING", "UNDER_REVIEW").contains(application.getStatus())) throw conflict("Submit the application before AI underwriting");
        var customer = customers.findById(application.getCustomerId()).orElseThrow(() -> conflict("Application customer no longer exists"));
        boolean organisation = isOrganisation(customer.getType());
        if (application.getProductId() == null) throw conflict("A saved loan product is required for AI underwriting");
        LoanProduct product = products.findById(application.getProductId()).orElseThrow(() -> conflict("Loan product no longer exists"));
        if (!"APPROVED".equals(product.getStatus())) throw conflict("AI underwriting requires a currently approved loan product");
        return snapshot(application, product, organisation);
    }

    @Transactional(readOnly = true)
    public Optional<ObjectNode> latest(String id) {
        return assessments.findTopByApplicationIdOrderByCreatedAtDescIdDesc(id).map(row -> json(row.getAssessmentJson()));
    }

    @Transactional
    public ObjectNode save(Snapshot snapshot, ObjectNode response, String actor) {
        LoanApplication application = em.find(LoanApplication.class, snapshot.applicationId());
        if (application == null) throw conflict("Application changed during AI assessment. Reload and reassess.");
        em.refresh(application, LockModeType.PESSIMISTIC_WRITE);
        LoanProduct product = em.find(LoanProduct.class, snapshot.productId());
        if (product == null) throw conflict("Product changed during AI assessment. Reload and reassess.");
        em.refresh(product, LockModeType.PESSIMISTIC_WRITE);
        if (!snapshot.applicationFingerprint().equals(applicationFingerprint(application))
                || !snapshot.productFingerprint().equals(productFingerprint(product)))
            throw conflict("Application or product changed during AI assessment. No result was saved; reload and reassess.");
        var customer = customers.findById(snapshot.customerId()).orElseThrow(() -> conflict("Application customer no longer exists"));
        if (isOrganisation(customer.getType()) != snapshot.organisation())
            throw conflict("Customer type changed during AI assessment. No result was saved; reload and reassess.");
        Optional<ObjectNode> existing = latest(snapshot.applicationId());
        if (existing.isPresent() && response.hasNonNull("inputsHash")
                && response.path("inputsHash").equals(existing.get().path("inputsHash"))) return existing.get();
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        String id = "UW-" + UUID.randomUUID();
        response.put("assessmentId", id).put("createdAt", now.toString() + "Z").put("createdBy", actor);
        UnderwritingAssessment row = new UnderwritingAssessment();
        row.setId(id); row.setApplicationId(snapshot.applicationId()); row.setStatus("MANUAL_REVIEW");
        row.setAssessmentJson(response.toString()); row.setCreatedAt(now); row.setCreatedBy(actor);
        assessments.saveAndFlush(row);
        return response;
    }

    @Transactional(readOnly = true)
    public ObjectNode annotateFreshness(ObjectNode result) {
        if (!"OPENAI_ADVISORY".equals(result.path("assessmentType").asText())) return result;
        boolean current;
        try {
            Snapshot snapshot = load(result.path("applicationId").asText());
            current = AiUnderwritingPolicy.VERSION.equals(result.path("policyVersion").asText())
                    && result.path("organisation").isBoolean() && result.path("organisation").asBoolean() == snapshot.organisation()
                    && snapshot.applicationFingerprint().equals(result.path("applicationFingerprint").asText())
                    && snapshot.productFingerprint().equals(result.path("productFingerprint").asText());
        } catch (OriginationException e) { current = false; }
        result.put("current", current);
        if (!current) {
            result.withArray("flags").add("This saved assessment is historical: the application or product changed. Run a new assessment before using it.");
            result.put("explanation", "Historical assessment — do not use for a current decision. " + result.path("explanation").asText());
        }
        return result;
    }

    private Snapshot snapshot(LoanApplication a, LoanProduct p, boolean organisation) {
        return new Snapshot(a.getId(), a.getCustomerId(), p.getId(), a.getConfigJson(), p.getConfigJson(), a.getAmount(),
                applicationFingerprint(a), productFingerprint(p), a.getVersion(), p.getVersion(), organisation);
    }
    private boolean isOrganisation(String type) {
        if ("Individual".equalsIgnoreCase(type)) return false;
        if ("Organisation".equalsIgnoreCase(type) || "Organization".equalsIgnoreCase(type)) return true;
        throw conflict("Customer type is not supported for underwriting");
    }
    private String applicationFingerprint(LoanApplication a) {
        return hash(mapper.createArrayNode().add(a.getId()).add(a.getCustomerId()).add(a.getProductId()).add(a.getBranch())
                .add(a.getStatus()).add(a.getAmount()).add(String.valueOf(a.getVersion())).add(String.valueOf(a.getUpdatedAt())).add(a.getConfigJson()).toString());
    }
    private String productFingerprint(LoanProduct p) {
        return hash(mapper.createArrayNode().add(p.getId()).add(p.getStatus()).add(String.valueOf(p.getVersion()))
                .add(String.valueOf(p.getUpdatedAt())).add(p.getConfigJson()).toString());
    }
    static String hash(String value) {
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8))); }
        catch (NoSuchAlgorithmException e) { throw new IllegalStateException("SHA-256 is unavailable", e); }
    }
    ObjectNode json(String value) {
        try { if (mapper.readTree(value) instanceof ObjectNode object) return object; }
        catch (Exception ignored) { }
        throw conflict("Saved underwriting source data is unreadable");
    }
    private OriginationException conflict(String message) { return new OriginationException(HttpStatus.CONFLICT, message); }
}
