package com.los.audit;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class AuditSecurityRejectionFilterTest {
    private final AuditRecorder recorder = mock(AuditRecorder.class);
    private final AuditSecurityRejectionFilter filter = new AuditSecurityRejectionFilter(new AuditActionClassifier(), recorder);

    @Test void recordsWriteRejectedBeforeMvcWithoutReadingAuthorizationHeader() throws Exception {
        var request = new MockHttpServletRequest("POST", "/api/loan-applications");
        request.addHeader("Authorization", "Bearer secret-token");
        var response = new MockHttpServletResponse();
        filter.doFilter(request, response, (req, res) -> ((jakarta.servlet.http.HttpServletResponse) res).setStatus(403));
        var captured = org.mockito.ArgumentCaptor.forClass(AuditEvent.class);
        verify(recorder).record(captured.capture());
        assertEquals("FAILED", captured.getValue().getStatus());
        assertEquals("Loan Application Creation Attempt", captured.getValue().getActionName());
        assertEquals(403, captured.getValue().getStatusCode());
        assertNull(captured.getValue().getActorId());
        assertFalse(captured.getValue().toString().contains("secret-token"));
    }

    @Test void doesNotDuplicateMvcAuditRowsOrAuditReadRequests() throws Exception {
        var request = new MockHttpServletRequest("POST", "/api/loan-applications");
        request.setAttribute(AuditRequestInterceptor.RECORDED, true);
        filter.doFilter(request, new MockHttpServletResponse(), (req, res) -> ((jakarta.servlet.http.HttpServletResponse) res).setStatus(403));
        filter.doFilter(new MockHttpServletRequest("GET", "/api/audit-logs"), new MockHttpServletResponse(),
                (req, res) -> ((jakarta.servlet.http.HttpServletResponse) res).setStatus(401));
        verifyNoInteractions(recorder);
    }
}
