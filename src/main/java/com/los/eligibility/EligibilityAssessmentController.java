package com.los.eligibility;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.los.audit.AuditRequestInterceptor;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.security.Principal;

@RestController
@RequestMapping(value = "/api/loan-applications/{applicationId}/eligibility-assessment", produces = MediaType.APPLICATION_JSON_VALUE)
public class EligibilityAssessmentController {
    private final EligibilityAssessmentService service;

    public EligibilityAssessmentController(EligibilityAssessmentService service) {
        this.service = service;
    }

    @GetMapping
    public ObjectNode latest(@PathVariable String applicationId) {
        return service.latest(applicationId);
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.OK)
    public ObjectNode save(@PathVariable String applicationId, @RequestBody JsonNode request,
                           Principal actor, HttpServletRequest servletRequest) {
        ObjectNode saved = service.save(applicationId, request, actor.getName());
        servletRequest.setAttribute(AuditRequestInterceptor.CUSTOMER_ID, service.customerId(applicationId));
        return saved;
    }
}
