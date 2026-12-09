package com.los.audit;

import java.time.ZoneOffset;

/** JSON shape consumed by the Audit Trail screen. */
public record AuditRecord(Long id, String auditReference, String recordType, String portalName,
                          String actorId, String actorName, String actorRole, String customerId,
                          String customerName, String accountNumber, String moduleName,
                          String actionName, String httpMethod, String requestPath, String status,
                          int statusCode, String ipAddress, String userAgent, String remarks,
                          String createdAt) {
    public static AuditRecord from(AuditEvent event) {
        return from(event, null);
    }

    public static AuditRecord from(AuditEvent event, String resolvedEmail) {
        Long id = event.getId();
        String actorName = event.getActorName();
        if (actorName == null || actorName.isBlank()) actorName = resolvedEmail;
        return new AuditRecord(id, id == null ? null : "AUD-" + String.format("%08d", id),
                event.getRecordType(), event.getPortalName(), event.getActorId(), actorName,
                event.getActorRole(), event.getCustomerId(), event.getCustomerName(), event.getAccountNumber(),
                event.getModuleName(), AuditActionClassifier.outcomeName(event.getModuleName(), event.getActionName(), event.getStatus()),
                event.getHttpMethod(), event.getRequestPath(),
                event.getStatus(), event.getStatusCode(), event.getIpAddress(), event.getUserAgent(),
                event.getRemarks(), event.getCreatedAt().toInstant(ZoneOffset.UTC).toString());
    }
}
