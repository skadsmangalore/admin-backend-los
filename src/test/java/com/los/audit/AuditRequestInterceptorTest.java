package com.los.audit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class AuditRequestInterceptorTest {
    private final AuditRecorder recorder = mock(AuditRecorder.class);
    private final AuditCustomerResolver resolver = mock(AuditCustomerResolver.class);
    private final AuditRequestInterceptor interceptor = new AuditRequestInterceptor(new AuditActionClassifier(), recorder, resolver);

    @AfterEach void clearSecurity() { SecurityContextHolder.clearContext(); }

    @Test void recordsSuccessfulBusinessWriteWithAuthenticatedActorButNoSecrets() throws Exception {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("admin-123", null,
                        java.util.List.of(new org.springframework.security.core.authority.SimpleGrantedAuthority("ROLE_ADMIN"))));
        var request = new MockHttpServletRequest("PATCH", "/api/customers/C000007");
        request.setQueryString("password=secret&otp=123456");
        request.addHeader("Authorization", "Bearer secret-token");
        request.addHeader("User-Agent", "Browser");
        var response = new MockHttpServletResponse();
        response.setStatus(200);
        interceptor.afterCompletion(request, response, new Object(), null);
        var captured = org.mockito.ArgumentCaptor.forClass(AuditEvent.class);
        verify(recorder).record(captured.capture());
        var event = captured.getValue();
        assertEquals("admin-123", event.getActorId());
        assertEquals("C000007", event.getCustomerId());
        assertEquals("SUCCESS", event.getStatus());
        assertEquals("/api/customers/C000007", event.getRequestPath());
        assertFalse(event.toString().contains("secret"));
    }

    @Test void recordsFailedSigninWithoutInventingActor() throws Exception {
        var request = new MockHttpServletRequest("POST", "/api/auth/admin/signin");
        var response = new MockHttpServletResponse();
        response.setStatus(401);
        interceptor.afterCompletion(request, response, new Object(), null);
        var captured = org.mockito.ArgumentCaptor.forClass(AuditEvent.class);
        verify(recorder).record(captured.capture());
        assertNull(captured.getValue().getActorId());
        assertEquals("FAILED", captured.getValue().getStatus());
    }

    @Test void skipsUnimplementedAndReadEndpoints() throws Exception {
        interceptor.afterCompletion(new MockHttpServletRequest("GET", "/api/customers"), new MockHttpServletResponse(), new Object(), null);
        verifyNoInteractions(recorder);
    }

    @Test void usesVerifiedCustomerIdSetAfterLoanApplicationCreation() throws Exception {
        var request = new MockHttpServletRequest("POST", "/api/loan-applications");
        request.setAttribute(AuditRequestInterceptor.CUSTOMER_ID, "C000007");
        var response = new MockHttpServletResponse();
        response.setStatus(201);
        interceptor.afterCompletion(request, response, new Object(), null);
        var captured = org.mockito.ArgumentCaptor.forClass(AuditEvent.class);
        verify(recorder).record(captured.capture());
        assertEquals("C000007", captured.getValue().getCustomerId());
        assertEquals("Loan Application Created", captured.getValue().getActionName());
    }

    @Test void namesFailedLoanCreationAsAnAttempt() {
        var request = new MockHttpServletRequest("POST", "/api/loan-applications");
        var response = new MockHttpServletResponse();
        response.setStatus(400);
        interceptor.afterCompletion(request, response, new Object(), null);
        var captured = org.mockito.ArgumentCaptor.forClass(AuditEvent.class);
        verify(recorder).record(captured.capture());
        assertEquals("FAILED", captured.getValue().getStatus());
        assertEquals("Loan Application Creation Attempt", captured.getValue().getActionName());
    }
}
