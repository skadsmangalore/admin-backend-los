package com.los.audit;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.lang.NonNull;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.LocalDateTime;
import java.time.ZoneOffset;

/** Runs outside Spring Security so rejected write attempts are still visible. */
public class AuditSecurityRejectionFilter extends OncePerRequestFilter {
    private static final Logger log = LoggerFactory.getLogger(AuditSecurityRejectionFilter.class);
    private final AuditActionClassifier classifier;
    private final AuditRecorder recorder;

    public AuditSecurityRejectionFilter(AuditActionClassifier classifier, AuditRecorder recorder) {
        this.classifier = classifier;
        this.recorder = recorder;
    }

    @Override
    protected void doFilterInternal(@NonNull HttpServletRequest request, @NonNull HttpServletResponse response,
                                    @NonNull FilterChain chain) throws ServletException, IOException {
        chain.doFilter(request, response);
        if (response.getStatus() != 401 && response.getStatus() != 403) return;
        if (Boolean.TRUE.equals(request.getAttribute(AuditRequestInterceptor.RECORDED))) return;
        var action = classifier.classify(request.getMethod(), request.getRequestURI());
        if (action == null) return;
        var event = new AuditEvent(action.recordType(), "Admin Portal", null, null, null,
                action.entityId(), action.moduleName(), AuditActionClassifier.outcomeName(action.moduleName(), action.actionName(), "FAILED"), request.getMethod(),
                bounded(request.getRequestURI(), 500), "FAILED", response.getStatus(),
                bounded(request.getRemoteAddr(), 45), bounded(request.getHeader("User-Agent"), 500),
                null, LocalDateTime.now(ZoneOffset.UTC));
        try { recorder.record(event); }
        catch (RuntimeException failure) {
            log.error("Rejected write could not be audited for module={}", action.moduleName(), failure);
        }
    }

    private String bounded(String value, int limit) {
        return value == null || value.isBlank() ? null : value.substring(0, Math.min(value.length(), limit));
    }
}
