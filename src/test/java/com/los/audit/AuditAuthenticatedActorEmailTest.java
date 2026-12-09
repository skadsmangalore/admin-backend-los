package com.los.audit;

import com.los.authEntity.AdminAccount;
import com.los.authRepository.AdminAccountRepository;
import com.los.security.JwtAuthenticationFilter;
import com.los.security.JwtService;
import io.jsonwebtoken.Jwts;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.*;

class AuditAuthenticatedActorEmailTest {
    @AfterEach void clearSecurity() { SecurityContextHolder.clearContext(); }

    @Test void recordsVerifiedAdminEmailForAuthenticatedBusinessWrite() throws Exception {
        var jwt = mock(JwtService.class);
        var admins = mock(AdminAccountRepository.class);
        var recorder = mock(AuditRecorder.class);
        var account = new AdminAccount();
        account.setId("admin-1");
        account.setEmail("admin@example.test");
        when(jwt.isValid("valid-token")).thenReturn(true);
        when(jwt.parseClaims("valid-token")).thenReturn(Jwts.claims().subject("admin-1").add("userType", "ADMIN").build());
        when(admins.findById("admin-1")).thenReturn(Optional.of(account));
        var filter = new JwtAuthenticationFilter(jwt, admins);
        var interceptor = new AuditRequestInterceptor(new AuditActionClassifier(), recorder, mock(AuditCustomerResolver.class));
        var request = new MockHttpServletRequest("PATCH", "/api/customers/C000007");
        request.addHeader("Authorization", "Bearer valid-token");
        var response = new MockHttpServletResponse();
        filter.doFilter(request, response, (req, res) -> interceptor.afterCompletion(request, response, new Object(), null));
        var captured = org.mockito.ArgumentCaptor.forClass(AuditEvent.class);
        verify(recorder).record(captured.capture());
        assertEquals("admin-1", captured.getValue().getActorId());
        assertEquals("admin@example.test", captured.getValue().getActorName());
    }
}
