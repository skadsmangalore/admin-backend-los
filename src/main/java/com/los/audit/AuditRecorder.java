package com.los.audit;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuditRecorder {
    private final AuditEventRepository repository;

    public AuditRecorder(AuditEventRepository repository) { this.repository = repository; }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void record(AuditEvent event) { repository.saveAndFlush(event); }
}
