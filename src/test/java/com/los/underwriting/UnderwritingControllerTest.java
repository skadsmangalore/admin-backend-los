package com.los.underwriting;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class UnderwritingControllerTest {
    private final UnderwritingService service = mock(UnderwritingService.class);
    private final AiUnderwritingService ai = mock(AiUnderwritingService.class);
    private final AiUnderwritingRecords records = mock(AiUnderwritingRecords.class);
    private final ObjectMapper mapper = new ObjectMapper();
    private final String applicationId = "APP-PL-20261022-00001";

    @Test
    void createsAssessmentUsingAuthenticatedActorAndJsonBody() throws Exception {
        when(service.assess(eq(applicationId), any(), eq("reviewer"))).thenReturn(
                mapper.createObjectNode().put("assessmentId", "UW-TEST").put("customerId", "C000001")
                        .put("modelDecision", "Manual Review"));
        var mvc = MockMvcBuilders.standaloneSetup(new UnderwritingController(service, ai, records)).build();

        mvc.perform(post("/api/underwriting/applications/{id}/assessments", applicationId)
                        .principal(() -> "reviewer")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reviewPath\":\"MANUAL\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.assessmentId").value("UW-TEST"))
                .andExpect(jsonPath("$.modelDecision").value("Manual Review"));
        verify(service).assess(eq(applicationId), any(), eq("reviewer"));
    }

    @Test
    void readsLatestAssessmentByApplicationId() throws Exception {
        when(service.latest(applicationId)).thenReturn(mapper.createObjectNode().put("assessmentId", "UW-TEST"));
        when(records.annotateFreshness(any())).thenAnswer(call -> call.getArgument(0));
        var mvc = MockMvcBuilders.standaloneSetup(new UnderwritingController(service, ai, records)).build();

        mvc.perform(get("/api/underwriting/applications/{id}/assessments/latest", applicationId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.assessmentId").value("UW-TEST"));
    }

    @Test
    void aiRequestUsesProviderPathAndAuthenticatedActorNotManualStub() throws Exception {
        when(ai.assess(eq(applicationId), any(), eq("reviewer"))).thenReturn(mapper.createObjectNode()
                .put("assessmentType", "OPENAI_ADVISORY").put("customerId", "C-1"));
        var mvc = MockMvcBuilders.standaloneSetup(new UnderwritingController(service, ai, records)).build();
        mvc.perform(post("/api/underwriting/applications/{id}/assessments", applicationId)
                        .principal(() -> "reviewer").contentType(MediaType.APPLICATION_JSON).content("{\"reviewPath\":\"AI\"}"))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.assessmentType").value("OPENAI_ADVISORY"));
        verify(service, never()).assess(any(), any(), any());
    }
}
