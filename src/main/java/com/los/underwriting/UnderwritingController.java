package com.los.underwriting;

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
@RequestMapping(value = "/api/underwriting/applications", produces = MediaType.APPLICATION_JSON_VALUE)
public class UnderwritingController {
    private final UnderwritingService service;
    private final AiUnderwritingService ai;
    private final AiUnderwritingRecords records;

    public UnderwritingController(UnderwritingService service, AiUnderwritingService ai, AiUnderwritingRecords records) {
        this.service = service;
        this.ai = ai;
        this.records = records;
    }

    @PostMapping(value = "/{applicationId}/assessments", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public ObjectNode assess(@PathVariable String applicationId, @RequestBody(required = false) JsonNode request,
                             Principal actor, HttpServletRequest servletRequest) {
        ObjectNode result = request != null && "AI".equals(request.path("reviewPath").asText())
                ? ai.assess(applicationId, request, actor.getName())
                : service.assess(applicationId, request, actor.getName());
        servletRequest.setAttribute(AuditRequestInterceptor.CUSTOMER_ID,
                result.path("customerId").asText(null));
        return result;
    }

    @GetMapping("/{applicationId}/assessments/latest")
    public ObjectNode latest(@PathVariable String applicationId) {
        return records.annotateFreshness(service.latest(applicationId));
    }
}
