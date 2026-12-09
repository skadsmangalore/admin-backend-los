package com.los.documentMaster;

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
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(DocumentFolderController.class)
@Import({SecurityConfig.class, JwtAuthenticationFilter.class})
class DocumentFolderSecurityTest {
    @Autowired MockMvc mvc;
    @MockitoBean DocumentFolderService service;
    @MockitoBean JwtService jwtService;
    @MockitoBean AdminAccountRepository admins;
    @Test void foldersRequireAdminAndAreNotCached() throws Exception {
        mvc.perform(get("/api/document-folders")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/document-folders/Financial").param("source","CUSTOMER")).andExpect(status().isUnauthorized());
        verifyNoInteractions(service);
        when(jwtService.isValid("test-token")).thenReturn(true);
        when(jwtService.parseClaims("test-token")).thenReturn(Jwts.claims().subject("ADMIN-1").add("userType","ADMIN").build());
        when(admins.findById("ADMIN-1")).thenReturn(Optional.of(new AdminAccount()));
        when(service.folders()).thenReturn(List.of(new DocumentFolderService.Folder("Financial",1,2)));
        mvc.perform(get("/api/document-folders").header("Authorization","Bearer test-token"))
            .andExpect(status().isOk()).andExpect(header().string("Cache-Control","no-store"))
            .andExpect(jsonPath("$[0].customerFiles").value(1)).andExpect(jsonPath("$[0].loanFiles").value(2));
    }
}
