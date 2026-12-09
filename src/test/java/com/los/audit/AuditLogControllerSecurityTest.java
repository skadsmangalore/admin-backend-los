package com.los.audit;

import com.los.authEntity.AdminAccount;
import com.los.authRepository.AdminAccountRepository;
import com.los.config.SecurityConfig;
import com.los.security.JwtAuthenticationFilter;
import com.los.security.JwtService;
import io.jsonwebtoken.Jwts;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.Optional;
import org.mockito.ArgumentCaptor;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(AuditLogController.class)
@Import({SecurityConfig.class, JwtAuthenticationFilter.class})
class AuditLogControllerSecurityTest {
    @Autowired private MockMvc mvc;
    @MockitoBean private AuditLogService service;
    @MockitoBean private JwtService jwtService;
    @MockitoBean private AdminAccountRepository admins;

    @Test void unauthenticatedUsersCannotReadAuditHistory() throws Exception {
        mvc.perform(get("/api/audit-logs")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/audit-logs/export")).andExpect(status().isUnauthorized());
        verifyNoInteractions(service);
    }

    @Test void authenticatedAdminCanReadAuditHistory() throws Exception {
        when(jwtService.isValid("admin-token")).thenReturn(true);
        when(jwtService.parseClaims("admin-token")).thenReturn(
                Jwts.claims().subject("ADMIN-1").add("userType", "ADMIN").build());
        when(admins.findById("ADMIN-1")).thenReturn(Optional.of(new AdminAccount()));
        when(service.all(any())).thenReturn(List.of());
        mvc.perform(get("/api/audit-logs").header("Authorization", "Bearer admin-token"))
                .andExpect(status().isOk()).andExpect(jsonPath("$").isArray());
        when(service.search(any())).thenReturn(new AuditLogPage(List.of(), 1, 100, 0, 0));
        mvc.perform(get("/api/audit-logs?all=false").header("Authorization", "Bearer admin-token"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.items").isArray());
        mvc.perform(get("/api/audit-logs?all=false&status=FAILED&recordType=Txn&search=C000007")
                        .header("Authorization", "Bearer admin-token"))
                .andExpect(status().isOk());
        ArgumentCaptor<AuditLogQuery> query = ArgumentCaptor.forClass(AuditLogQuery.class);
        verify(service, times(2)).search(query.capture());
        var filtered = query.getAllValues().get(1);
        org.junit.jupiter.api.Assertions.assertEquals("FAILED", filtered.status());
        org.junit.jupiter.api.Assertions.assertEquals("Txn", filtered.recordType());
        org.junit.jupiter.api.Assertions.assertEquals("C000007", filtered.search());
    }
}
