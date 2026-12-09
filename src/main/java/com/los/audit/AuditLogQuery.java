package com.los.audit;

public record AuditLogQuery(String customerId, String moduleName, String fromDate, String toDate,
                            Boolean all, int page, int pageSize, String status, String recordType,
                            String search) {
    public AuditLogQuery(String customerId, String moduleName, String fromDate, String toDate,
                         Boolean all, int page, int pageSize) {
        this(customerId, moduleName, fromDate, toDate, all, page, pageSize, null, null, null);
    }
}
