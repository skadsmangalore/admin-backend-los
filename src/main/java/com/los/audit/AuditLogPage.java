package com.los.audit;

import java.util.List;

public record AuditLogPage(List<AuditRecord> items, int page, int pageSize,
                           long totalItems, int totalPages) {}
