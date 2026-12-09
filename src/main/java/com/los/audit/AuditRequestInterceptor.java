package com.los.audit;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.servlet.HandlerInterceptor;

import java.time.LocalDateTime;
import java.time.ZoneOffset;

public class AuditRequestInterceptor implements HandlerInterceptor {
    public static final String AUTH_ACTOR_ID = "audit.auth.actorId";
    public static final String AUTH_ACTOR_NAME = "audit.auth.actorName";
    public static final String CUSTOMER_ID = "audit.customerId";
    public static final String RECORDED = "audit.recorded";
    private static final Logger log = LoggerFactory.getLogger(AuditRequestInterceptor.class);
    private final AuditActionClassifier classifier;
    private final AuditRecorder recorder;
    private final AuditCustomerResolver customerResolver;

    public AuditRequestInterceptor(AuditActionClassifier classifier, AuditRecorder recorder, AuditCustomerResolver customerResolver) {
        this.classifier = classifier;
        this.recorder = recorder;
        this.customerResolver = customerResolver;
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response, Object handler, Exception exception) {
        String path = request.getRequestURI();
        var action = classifier.classify(request.getMethod(), path);
        if (action == null) return;
        int code = response.getStatus();
        if (exception != null && code < 400) code = 500;
        String actorId = safe((String) request.getAttribute(AUTH_ACTOR_ID), 100);
        String actorName = safe((String) request.getAttribute(AUTH_ACTOR_NAME), 200);
        String actorRole = null;
        if (actorId == null) {
            var auth = SecurityContextHolder.getContext().getAuthentication();
            if (auth != null && auth.isAuthenticated() && !"anonymousUser".equals(auth.getName())) {
                actorId = safe(auth.getName(), 100);
                actorRole = auth.getAuthorities().stream().findFirst().map(a -> a.getAuthority().replace("ROLE_", "")).orElse(null);
            }
        } else {
            actorRole = "Admin";
        }
        String status = code >= 400 ? "FAILED" : code == 202 ? "PENDING" : "SUCCESS";
        String customerId = safe((String) request.getAttribute(CUSTOMER_ID), 100);
        if (customerId == null) customerId = action.entityId();
        if (customerId == null) {
            try { customerId = customerResolver.resolve(path); }
            catch (RuntimeException lookupFailure) {
                log.warn("Audit customer lookup failed for module={}", action.moduleName(), lookupFailure);
            }
        }
        String portalName = "Customer Onboarding".equals(action.moduleName()) ? "Customer Portal" : "Admin Portal";
        var event = new AuditEvent(action.recordType(), portalName, actorId, actorName, actorRole,
                customerId, action.moduleName(), AuditActionClassifier.outcomeName(action.moduleName(), action.actionName(), status), request.getMethod(),
                safe(path, 500), status, code, safe(request.getRemoteAddr(), 45),
                safe(request.getHeader("User-Agent"), 500), null, LocalDateTime.now(ZoneOffset.UTC));
        try {
            recorder.record(event);
        } catch (RuntimeException auditFailure) {
            // The business response may already be committed. Surface the audit-write failure operationally.
            log.error("Audit event could not be persisted for module={} action={} status={}",
                    action.moduleName(), action.actionName(), code, auditFailure);
        } finally {
            request.setAttribute(RECORDED, true);
        }
    }

    private String safe(String value, int maxLength) {
        return value == null || value.isBlank() ? null : value.substring(0, Math.min(value.length(), maxLength));
    }
}
