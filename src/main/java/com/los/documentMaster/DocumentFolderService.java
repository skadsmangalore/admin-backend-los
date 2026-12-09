package com.los.documentMaster;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.los.customerEntity.CustomerDocument;
import com.los.customerRepository.CustomerDocumentRepository;
import com.los.customerRepository.CustomerRepository;
import com.los.loanApplication.LoanApplicationFile;
import com.los.loanApplication.LoanApplicationFileRepository;
import com.los.loanApplication.LoanApplicationRepository;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

@Service
@Transactional(readOnly = true)
public class DocumentFolderService {
    static final List<String> CATEGORIES = List.of("KYC", "Financial", "Legal", "Security", "Other", "Uncategorised");
    private static final String PREFIX = "DOCUMENT_MASTER:";
    /** Explicit legacy customer document types; unknown types must not be guessed. */
    private static final Map<String, List<String>> LEGACY_CUSTOMER_TYPES = Map.of(
        "KYC", List.of("IDENTITY PROOF", "ID PROOF", "ADDRESS PROOF", "PAN", "PAN CARD", "ENTITY PAN",
            "AADHAAR CARD", "IDENTITY PROOF (PAN CARD)", "IDENTITY PROOF (AADHAAR CARD)",
            "DRIVING LICENCE", "PASSPORT", "VOTER ID", "PHOTOGRAPH", "DIRECTOR / PARTNER KYC",
            "BENEFICIAL OWNER KYC", "BUSINESS ADDRESS PROOF", "REGISTERED OFFICE PROOF"),
        "Financial", List.of("INCOME PROOF", "SALARY SLIP", "BANK STATEMENT", "ITR / INCOME TAX RETURN",
            "INCOME TAX RETURN", "FINANCIAL STATEMENTS")
    );
    /** Product-required or older loan files without a master link, by their saved document name. */
    private static final Map<String, List<String>> UNLINKED_LOAN_TYPES = Map.of(
        "KYC", List.of("PAN", "PAN CARD", "AADHAAR CARD", "IDENTITY PROOF", "ADDRESS PROOF", "PASSPORT", "VOTER ID"),
        "Financial", List.of("ITR", "INCOME TAX RETURN", "ITR / INCOME TAX RETURN", "FINANCIAL STATEMENT",
            "FINANCIAL STATEMENTS", "BANK STATEMENT", "SALARY SLIP", "INCOME PROOF"),
        "Security", List.of("STOCK STATEMENT", "STOCK AUDIT REPORT", "INVENTORY STATEMENT", "RECEIVABLES STATEMENT")
    );
    private final DocumentMasterRepository masters;
    private final CustomerDocumentRepository customerFiles;
    private final CustomerRepository customers;
    private final LoanApplicationFileRepository loanFiles;
    private final LoanApplicationRepository applications;
    private final ObjectMapper mapper;

    public DocumentFolderService(DocumentMasterRepository masters, CustomerDocumentRepository customerFiles, CustomerRepository customers,
            LoanApplicationFileRepository loanFiles, LoanApplicationRepository applications, ObjectMapper mapper) {
        this.masters = masters; this.customerFiles = customerFiles; this.customers = customers; this.loanFiles = loanFiles;
        this.applications = applications; this.mapper = mapper;
    }

    public record Folder(String category, long customerFiles, long loanFiles) {}
    public record Item(String id, String filename, String documentName, String customerId, String customerName,
                       String applicationId, String uploadedAt, String status) {}
    public record Items(List<Item> items, long total, int page, int pageSize) {}

    private Map<String, List<String>> masterIdsByCategory() {
        Map<String, List<String>> index = new LinkedHashMap<>();
        for (String category : CATEGORIES) index.put(category, new ArrayList<>());
        for (DocumentMaster master : masters.findAllByOrderByDocumentNameAsc()) {
            String category = "Uncategorised";
            try {
                String configured = mapper.readTree(master.getConfigJson()).path("documentCategory").asText("");
                if (CATEGORIES.subList(0, 5).contains(configured)) category = configured;
            } catch (Exception ignored) { /* Historical invalid configuration is not guessed. */ }
            index.get(category).add(master.getId());
        }
        return index;
    }

    private List<String> classifiedIds(Map<String, List<String>> index) {
        return CATEGORIES.subList(0, 5).stream().flatMap(category -> index.get(category).stream()).toList();
    }

    /** Split IN clauses for Oracle's 1000-expression limit. */
    private static Predicate inChunks(jakarta.persistence.criteria.CriteriaBuilder cb, Expression<String> field, List<String> values) {
        if (values.isEmpty()) return cb.disjunction();
        List<Predicate> chunks = new ArrayList<>();
        for (int i = 0; i < values.size(); i += 900) chunks.add(field.in(values.subList(i, Math.min(i + 900, values.size()))));
        return cb.or(chunks.toArray(Predicate[]::new));
    }

    private Specification<CustomerDocument> customerSpec(String category, Map<String, List<String>> index) {
        return (root, query, cb) -> {
            List<String> ids = category.equals("Uncategorised") ? classifiedIds(index) : index.get(category);
            List<String> references = ids.stream().map(id -> PREFIX + id).toList();
            Predicate matched = inChunks(cb, root.get("reference"), references);
            // A Document Master reference always takes precedence, including missing or uncategorised masters.
            var reference = root.<String>get("reference");
            Predicate unlinked = cb.or(cb.isNull(reference), cb.notLike(cb.upper(reference), PREFIX + "%"));
            var type = cb.upper(cb.trim(root.<String>get("type")));
            if (category.equals("Uncategorised")) {
                Predicate notMasterClassified = cb.or(cb.isNull(reference), cb.not(matched));
                List<String> allKnown = LEGACY_CUSTOMER_TYPES.values().stream().flatMap(List::stream).toList();
                Predicate knownUnlinked = cb.and(unlinked, inChunks(cb, type, allKnown));
                return cb.and(notMasterClassified, cb.not(knownUnlinked));
            }
            Predicate legacy = cb.and(unlinked, inChunks(cb, type, LEGACY_CUSTOMER_TYPES.getOrDefault(category, List.of())));
            return cb.or(matched, legacy);
        };
    }
    private Specification<LoanApplicationFile> loanSpec(String category, Map<String, List<String>> index) {
        return (root, query, cb) -> {
            List<String> ids = category.equals("Uncategorised") ? classifiedIds(index) : index.get(category);
            var masterId = root.<String>get("documentMasterId");
            Predicate matched = inChunks(cb, masterId, ids);
            // COALESCE also handles Oracle's treatment of an empty string as NULL.
            Predicate unlinked = cb.equal(cb.coalesce(cb.length(cb.trim(masterId)), 0), 0);
            var type = cb.upper(cb.trim(root.<String>get("documentType")));
            if (category.equals("Uncategorised")) {
                Predicate notMasterClassified = cb.or(unlinked, cb.not(matched));
                List<String> allKnown = UNLINKED_LOAN_TYPES.values().stream().flatMap(List::stream).toList();
                Predicate knownUnlinked = cb.and(unlinked, inChunks(cb, type, allKnown));
                return cb.and(notMasterClassified, cb.not(knownUnlinked));
            }
            Predicate legacy = cb.and(unlinked, inChunks(cb, type, UNLINKED_LOAN_TYPES.getOrDefault(category, List.of())));
            return cb.or(matched, legacy);
        };
    }

    public List<Folder> folders() {
        var index = masterIdsByCategory();
        return CATEGORIES.stream().map(category -> new Folder(category,
            customerFiles.count(customerSpec(category, index)), loanFiles.count(loanSpec(category, index)))).toList();
    }

    public Items files(String category, String source, int page, int pageSize) {
        if (!CATEGORIES.contains(category) || !Set.of("CUSTOMER", "LOAN").contains(source) || page < 1 || pageSize < 1 || pageSize > 50)
            throw new IllegalArgumentException("Select a valid category, source and page (maximum 50 files)");
        var index = masterIdsByCategory();
        var request = PageRequest.of(page - 1, pageSize, Sort.by(Sort.Order.desc("uploadedAt"), Sort.Order.desc("id")));
        if (source.equals("CUSTOMER")) {
            var result = customerFiles.findAll(customerSpec(category, index), request);
            Set<String> ids = new HashSet<>();
            result.getContent().stream().map(CustomerDocument::getReference).filter(Objects::nonNull)
                .filter(reference -> reference.startsWith(PREFIX)).map(reference -> reference.substring(PREFIX.length())).forEach(ids::add);
            Map<String, String> names = new HashMap<>();
            masters.findAllById(ids).forEach(master -> names.put(master.getId(), master.getDocumentName()));
            List<String> customerIds = result.getContent().stream().map(f -> f.getCustomer().getId()).distinct().toList();
            Map<String, String> customerNames = new HashMap<>();
            if (!customerIds.isEmpty()) customers.findFolderDetails(customerIds).forEach(c -> customerNames.put(c.getId(), c.getDisplayName()));
            return new Items(result.getContent().stream().map(f -> new Item(f.getId(), f.getOriginalFileName(),
                f.getReference() != null && f.getReference().startsWith(PREFIX) ? names.getOrDefault(f.getReference().substring(PREFIX.length()), f.getType()) : f.getType(),
                f.getCustomer().getId(), customerNames.get(f.getCustomer().getId()), null, f.getUploadedAt().toString(), f.getStatus())).toList(), result.getTotalElements(), page, pageSize);
        }
        var result = loanFiles.findAll(loanSpec(category, index), request);
        Map<String, LoanApplicationRepository.FolderDetails> parents = new HashMap<>();
        List<String> appIds = result.getContent().stream().map(LoanApplicationFile::getApplicationId).distinct().toList();
        (appIds.isEmpty() ? List.<LoanApplicationRepository.FolderDetails>of() : applications.findFolderDetails(appIds))
            .forEach(a -> parents.put(a.getId(), a));
        return new Items(result.getContent().stream().map(f -> {
            LoanApplicationRepository.FolderDetails a = parents.get(f.getApplicationId());
            return new Item(f.getId(), f.getOriginalFileName(), f.getDocumentType(), a == null ? null : a.getCustomerId(),
                a == null ? null : a.getCustomerName(), f.getApplicationId(), f.getUploadedAt().toString(), null);
        }).toList(), result.getTotalElements(), page, pageSize);
    }
}
