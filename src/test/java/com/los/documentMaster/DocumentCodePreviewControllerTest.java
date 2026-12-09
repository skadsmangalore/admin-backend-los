package com.los.documentMaster;

import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class DocumentCodePreviewControllerTest {
    @Test void returnsPreviewAsJsonWithoutSaving() throws Exception {
        var service=mock(DocumentMasterService.class);
        when(service.previewDocumentCode("KYC")).thenReturn("KYC00007");
        var mvc=MockMvcBuilders.standaloneSetup(new DocumentMasterController(service,mock(DocumentApprovalService.class))).build();
        mvc.perform(get("/api/document-master/next-code").param("category","KYC"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.code").value("KYC00007"));
        verify(service).previewDocumentCode("KYC");
        verifyNoMoreInteractions(service);
    }
}
