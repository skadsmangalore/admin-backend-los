package com.los.audit;

import jakarta.persistence.*;

import java.time.LocalDateTime;

@Entity
@Table(name = "LOS_AUDIT_EVENT")
public class AuditEvent {
    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "auditEventSequence")
    @SequenceGenerator(name = "auditEventSequence", sequenceName = "LOS_AUDIT_EVENT_SEQ", allocationSize = 1)
    @Column(name = "ID")
    private Long id;
    @Column(name = "RECORD_TYPE", nullable = false, length = 10)
    private String recordType;
    @Column(name = "PORTAL_NAME", nullable = false, length = 40)
    private String portalName;
    @Column(name = "ACTOR_ID", length = 100)
    private String actorId;
    @Column(name = "ACTOR_NAME", length = 200)
    private String actorName;
    @Column(name = "ACTOR_ROLE", length = 80)
    private String actorRole;
    @Column(name = "CUSTOMER_ID", length = 100)
    private String customerId;
    @Column(name = "CUSTOMER_NAME", length = 200)
    private String customerName;
    @Column(name = "ACCOUNT_NUMBER", length = 100)
    private String accountNumber;
    @Column(name = "MODULE_NAME", nullable = false, length = 100)
    private String moduleName;
    @Column(name = "ACTION_NAME", nullable = false, length = 120)
    private String actionName;
    @Column(name = "HTTP_METHOD", nullable = false, length = 10)
    private String httpMethod;
    @Column(name = "REQUEST_PATH", nullable = false, length = 500)
    private String requestPath;
    @Column(name = "STATUS", nullable = false, length = 20)
    private String status;
    @Column(name = "STATUS_CODE", nullable = false)
    private int statusCode;
    @Column(name = "IP_ADDRESS", length = 45)
    private String ipAddress;
    @Column(name = "USER_AGENT", length = 500)
    private String userAgent;
    @Column(name = "REMARKS", length = 500)
    private String remarks;
    @Column(name = "CREATED_AT", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    protected AuditEvent() {}

    public AuditEvent(String recordType, String portalName, String actorId, String actorName,
                      String actorRole, String customerId, String moduleName, String actionName,
                      String httpMethod, String requestPath, String status, int statusCode,
                      String ipAddress, String userAgent, String remarks, LocalDateTime createdAt) {
        this.recordType = recordType;
        this.portalName = portalName;
        this.actorId = actorId;
        this.actorName = actorName;
        this.actorRole = actorRole;
        this.customerId = customerId;
        this.moduleName = moduleName;
        this.actionName = actionName;
        this.httpMethod = httpMethod;
        this.requestPath = requestPath;
        this.status = status;
        this.statusCode = statusCode;
        this.ipAddress = ipAddress;
        this.userAgent = userAgent;
        this.remarks = remarks;
        this.createdAt = createdAt;
    }

    public Long getId() { return id; }
    public String getRecordType() { return recordType; }
    public String getPortalName() { return portalName; }
    public String getActorId() { return actorId; }
    public String getActorName() { return actorName; }
    public String getActorRole() { return actorRole; }
    public String getCustomerId() { return customerId; }
    public String getCustomerName() { return customerName; }
    public String getAccountNumber() { return accountNumber; }
    public String getModuleName() { return moduleName; }
    public String getActionName() { return actionName; }
    public String getHttpMethod() { return httpMethod; }
    public String getRequestPath() { return requestPath; }
    public String getStatus() { return status; }
    public int getStatusCode() { return statusCode; }
    public String getIpAddress() { return ipAddress; }
    public String getUserAgent() { return userAgent; }
    public String getRemarks() { return remarks; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}
