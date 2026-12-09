package com.los.audit;

import com.los.authRepository.AdminAccountRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;

import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

@Service
public class AuditLogService {
    private static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Kolkata");
    private static final Sort NEWEST_FIRST = Sort.by(Sort.Order.desc("id"));
    private final AuditEventRepository repository;
    private final AdminAccountRepository admins;

    public AuditLogService(AuditEventRepository repository, AdminAccountRepository admins) {
        this.repository = repository;
        this.admins = admins;
    }

    public AuditLogPage search(AuditLogQuery query) {
        int page = Math.max(1, query.page());
        int pageSize = Math.max(1, Math.min(100, query.pageSize()));
        var result = repository.findAll(specification(query), PageRequest.of(page - 1, pageSize, NEWEST_FIRST));
        return new AuditLogPage(records(result.getContent()), page,
                pageSize, result.getTotalElements(), result.getTotalPages());
    }

    public List<AuditRecord> all(AuditLogQuery query) {
        var result = repository.findAll(specification(query), PageRequest.of(0, 10001, NEWEST_FIRST));
        if (result.getTotalElements() > 10000) {
            throw new IllegalArgumentException("More than 10,000 audit records match; narrow the filters or use CSV export");
        }
        return records(result.getContent());
    }

    public StreamingResponseBody export(AuditLogQuery query) {
        Specification<AuditEvent> base = specification(query);
        return output -> {
            var writer = new OutputStreamWriter(output, StandardCharsets.UTF_8);
            writer.write('\uFEFF');
            AuditCsv.row(writer, "Type", "Portal", "Reference", "Actor ID", "Actor Name", "Role",
                    "Customer ID", "Customer Name", "Account Number", "Module", "Action", "HTTP Method",
                    "API Endpoint", "Status", "Status Code", "IP Address", "User Agent", "Details", "UTC Date & Time");
            Long beforeId = null;
            while (true) {
                Long cursor = beforeId;
                Specification<AuditEvent> window = cursor == null ? base : base.and((root, ignored, cb) -> cb.lessThan(root.get("id"), cursor));
                var batch = repository.findAll(window, PageRequest.of(0, 500, NEWEST_FIRST)).getContent();
                if (batch.isEmpty()) break;
                for (var record : records(batch)) AuditCsv.record(writer, record);
                writer.flush();
                beforeId = batch.get(batch.size() - 1).getId();
                if (batch.size() < 500) break;
            }
        };
    }

    private List<AuditRecord> records(List<AuditEvent> events) {
        var ids = events.stream()
                .filter(event -> event.getActorName() == null || event.getActorName().isBlank())
                .map(AuditEvent::getActorId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        Map<String, String> emails = new HashMap<>();
        if (!ids.isEmpty()) {
            admins.findAllById(ids).forEach(account -> emails.put(account.getId(), account.getEmail()));
        }
        return events.stream().map(event -> AuditRecord.from(event, emails.get(event.getActorId()))).toList();
    }

    Specification<AuditEvent> specification(AuditLogQuery query) {
        LocalDate from = date(query.fromDate());
        LocalDate to = date(query.toDate());
        if (from != null && to != null && from.isAfter(to)) throw new IllegalArgumentException("fromDate must not exceed toDate");
        LocalDateTime fromUtc = from == null ? null : LocalDateTime.ofInstant(from.atStartOfDay(BUSINESS_ZONE).toInstant(), ZoneOffset.UTC);
        LocalDateTime toExclusiveUtc = to == null ? null : LocalDateTime.ofInstant(to.plusDays(1).atStartOfDay(BUSINESS_ZONE).toInstant(), ZoneOffset.UTC);
        String status = query.status() == null || query.status().isBlank() ? null : query.status().trim().toUpperCase(java.util.Locale.ROOT);
        if (status != null && !java.util.Set.of("SUCCESS", "FAILED", "PENDING").contains(status))
            throw new IllegalArgumentException("status must be SUCCESS, FAILED or PENDING");
        String recordType = query.recordType() == null || query.recordType().isBlank() ? null : query.recordType().trim();
        if (recordType != null && !java.util.Set.of("Portal", "Txn").contains(recordType))
            throw new IllegalArgumentException("recordType must be Portal or Txn");
        String search = query.search() == null ? null : query.search().trim().toLowerCase(java.util.Locale.ROOT);
        if (search != null && search.length() > 100) throw new IllegalArgumentException("search must be at most 100 characters");
        String pattern = search == null || search.isBlank() ? null : "%" + search.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
        return (root, ignored, cb) -> {
            var conditions = new java.util.ArrayList<jakarta.persistence.criteria.Predicate>();
            if (query.customerId() != null && !query.customerId().isBlank()) conditions.add(cb.equal(root.get("customerId"), query.customerId().trim()));
            if (query.moduleName() != null && !query.moduleName().isBlank()) conditions.add(cb.equal(root.get("moduleName"), query.moduleName().trim()));
            if (status != null) conditions.add(cb.equal(root.get("status"), status));
            if (recordType != null) conditions.add(cb.equal(root.get("recordType"), recordType));
            if (pattern != null) conditions.add(cb.or(
                    cb.like(cb.lower(root.get("actorId")), pattern, '\\'),
                    cb.like(cb.lower(root.get("actorName")), pattern, '\\'),
                    cb.like(cb.lower(root.get("customerId")), pattern, '\\'),
                    cb.like(cb.lower(root.get("customerName")), pattern, '\\'),
                    cb.like(cb.lower(root.get("accountNumber")), pattern, '\\'),
                    cb.like(cb.lower(root.get("actionName")), pattern, '\\'),
                    cb.like(cb.lower(root.get("requestPath")), pattern, '\\')));
            if (fromUtc != null) conditions.add(cb.greaterThanOrEqualTo(root.get("createdAt"), fromUtc));
            if (toExclusiveUtc != null) conditions.add(cb.lessThan(root.get("createdAt"), toExclusiveUtc));
            return cb.and(conditions.toArray(new jakarta.persistence.criteria.Predicate[0]));
        };
    }

    private LocalDate date(String value) {
        if (value == null || value.isBlank()) return null;
        try { return LocalDate.parse(value); }
        catch (java.time.format.DateTimeParseException invalid) { throw new IllegalArgumentException("Dates must use YYYY-MM-DD"); }
    }
}
