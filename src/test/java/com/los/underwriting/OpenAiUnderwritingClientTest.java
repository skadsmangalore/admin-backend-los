package com.los.underwriting;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.mock.env.MockEnvironment;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

class OpenAiUnderwritingClientTest {
    private final ObjectMapper mapper = new ObjectMapper();

    @Test void defaultsToSelectedMiniModelButHonorsExplicitDeploymentOverride() {
        for (String override : new String[]{"", "gpt-5.4"}) {
            try (var context = new AnnotationConfigApplicationContext()) {
                var environment = new MockEnvironment();
                if (!override.isEmpty()) environment.setProperty("OPENAI_MODEL", override);
                context.setEnvironment(environment);
                context.registerBean(ObjectMapper.class, () -> mapper);
                context.register(OpenAiUnderwritingClient.class);
                context.refresh();
                assertEquals(override.isEmpty() ? "gpt-5.4-mini" : override,
                        context.getBean(OpenAiUnderwritingClient.class).configuredModel());
            }
        }
    }

    @Test void sendsServerOnlyStructuredRequestAndReadsCompletedOutput() throws Exception {
        var builder = RestClient.builder();
        var server = MockRestServiceServer.bindTo(builder).build();
        var client = new OpenAiUnderwritingClient(mapper, builder.build(), true, "test-secret", "gpt-5.4-mini");
        server.expect(requestTo("https://api.openai.com/v1/responses"))
            .andExpect(header("Authorization", "Bearer test-secret"))
            .andExpect(jsonPath("$.model").value("gpt-5.4-mini"))
            .andExpect(content().string(org.hamcrest.Matchers.allOf(
                org.hamcrest.Matchers.containsString("\"store\":false"),
                org.hamcrest.Matchers.containsString("\"strict\":true"),
                org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("test-secret")))))
            .andRespond(withSuccess("""
                {"id":"resp_test","model":"test-model","status":"completed","output":[
                 {"type":"message","role":"assistant","content":[{"type":"output_text","text":"{\\\"comparison\\\":\\\"INSUFFICIENT_DATA\\\"}"}]}]}
                """, MediaType.APPLICATION_JSON));
        assertEquals("INSUFFICIENT_DATA", client.assess(mapper.createObjectNode()).result().path("comparison").asText());
        server.verify();
    }

    @Test void missingConfigurationDoesNotMakeNetworkCall() {
        var builder = RestClient.builder();
        var server = MockRestServiceServer.bindTo(builder).build();
        var client = new OpenAiUnderwritingClient(mapper, builder.build(), false, "", "");
        assertThrows(RuntimeException.class, () -> client.assess(mapper.createObjectNode()));
        server.verify();
    }

    @Test void providerFailureNeverLeaksProviderBodyOrKey() {
        var builder = RestClient.builder();
        var server = MockRestServiceServer.bindTo(builder).build();
        var client = new OpenAiUnderwritingClient(mapper, builder.build(), true, "test-secret", "test-model");
        server.expect(anything()).andRespond(withStatus(HttpStatus.UNAUTHORIZED).body("test-secret private-provider-body"));
        var error = assertThrows(RuntimeException.class, () -> client.assess(mapper.createObjectNode()));
        assertFalse(error.getMessage().contains("test-secret"));
        assertFalse(error.getMessage().contains("private-provider-body"));
        server.verify();
    }

    @Test void refusesIncompleteAndRefusalResponses() {
        for (String response : new String[]{"{\"status\":\"incomplete\",\"output\":[]}",
            "{\"status\":\"completed\",\"output\":[{\"type\":\"message\",\"content\":[{\"type\":\"refusal\",\"refusal\":\"No\"}]}]}"}) {
            var builder = RestClient.builder();
            var server = MockRestServiceServer.bindTo(builder).build();
            var client = new OpenAiUnderwritingClient(mapper, builder.build(), true, "test-secret", "test-model");
            server.expect(anything()).andRespond(withSuccess(response, MediaType.APPLICATION_JSON));
            assertThrows(RuntimeException.class, () -> client.assess(mapper.createObjectNode()));
            server.verify();
        }
    }
}
