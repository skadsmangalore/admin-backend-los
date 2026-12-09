package com.los.loanApplication;

import com.fasterxml.jackson.databind.node.ObjectNode;
import com.los.audit.AuditRequestInterceptor;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.security.Principal;

@RestController
@RequestMapping(value = "/api/loan-applications/{applicationId}/approval-actions", produces = MediaType.APPLICATION_JSON_VALUE)
public class LoanApprovalController {
    private final LoanApprovalService service;

    public LoanApprovalController(LoanApprovalService service) {
        this.service = service;
    }

    @GetMapping
    public ObjectNode history(@PathVariable String applicationId) {
        return service.history(applicationId);
    }

    @PostMapping("/start-review")
    public ObjectNode startReview(@PathVariable String applicationId, Principal actor, HttpServletRequest request) {
        ObjectNode response = service.startReview(applicationId, actor.getName());
        request.setAttribute(AuditRequestInterceptor.CUSTOMER_ID, response.path("customerId").asText(null));
        return response;
    }
}
