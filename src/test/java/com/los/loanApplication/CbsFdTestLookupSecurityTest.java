package com.los.loanApplication;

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
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(CbsFdTestLookupController.class)
@Import({SecurityConfig.class, JwtAuthenticationFilter.class})
class CbsFdTestLookupSecurityTest {
    @Autowired MockMvc mvc;
    @MockitoBean CbsFdTestLookupService service;
    @MockitoBean JwtService jwtService;
    @MockitoBean AdminAccountRepository admins;

    @Test void lookupRequiresAnAuthenticatedAdmin() throws Exception {
        String uri = "/api/loan-applications/fd-test-lookup?customerId=LOS-1&fdAccountNo=FD-0001";
        mvc.perform(get(uri)).andExpect(status().isUnauthorized());
        verifyNoInteractions(service);
        when(jwtService.isValid("test-admin-token")).thenReturn(true);
        when(jwtService.parseClaims("test-admin-token")).thenReturn(Jwts.claims().subject("ADMIN-1").add("userType", "ADMIN").build());
        when(admins.findById("ADMIN-1")).thenReturn(Optional.of(new AdminAccount()));
        when(service.lookup("LOS-1", "FD-0001")).thenReturn(new CbsFdTestLookupService.Result("Test Holder", BigDecimal.ONE, BigDecimal.ONE, LocalDate.parse("2028-01-01"), "ACTIVE", "UNVERIFIED", "UNKNOWN", false));
        mvc.perform(get(uri).header("Authorization", "Bearer test-admin-token"))
                .andExpect(status().isOk()).andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.ownershipStatus").value("UNVERIFIED"))
                .andExpect(jsonPath("$.lienStatus").value("UNKNOWN"))
                .andExpect(jsonPath("$.verifiedForLending").value(false));
    }
}
