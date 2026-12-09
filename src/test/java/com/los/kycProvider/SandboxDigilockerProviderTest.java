package com.los.kycProvider;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.mock.http.client.MockClientHttpRequest;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.time.Duration;
import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class SandboxDigilockerProviderTest {
    @Test
    void startsAadhaarOnlySessionWithConfiguredReturnUrl() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo("https://test-api.sandbox.co.in/authenticate"))
            .andRespond(withSuccess("{\"code\":200,\"data\":{\"access_token\":\"provider-token\"}}", MediaType.APPLICATION_JSON));
        server.expect(requestTo("https://test-api.sandbox.co.in/kyc/digilocker/sessions/init"))
            .andExpect(method(HttpMethod.POST))
            .andExpect(header("Authorization", "provider-token"))
            .andExpect(header("x-api-key", "key_test_dummy"))
            .andExpect(content().json("""
                {"@entity":"in.co.sandbox.kyc.digilocker.session.request",
                 "flow":"signin","redirect_url":"https://develop.skadsmangalore.com/",
                 "doc_types":["aadhaar"],"options":{"pinless":true,"force_login":true}}
                """, false))
            .andExpect(request -> {
                var body = new ObjectMapper().readTree(((MockClientHttpRequest) request).getBodyAsBytes());
                long consentExpiry = body.path("consent_expiry").asLong();
                long now = Instant.now().toEpochMilli();
                assertTrue(consentExpiry >= now + Duration.ofHours(2).toMillis());
                assertTrue(consentExpiry <= now + Duration.ofHours(3).plusMinutes(1).toMillis());
            })
            .andRespond(withSuccess("""
                {"code":200,"data":{"session_id":"f1bd0342-cc1d-4051-8301-e8ee17e3a3c3",
                 "authorization_url":"https://digilocker.meripehchaan.gov.in/public/oauth2/1/authorize"}}
                """, MediaType.APPLICATION_JSON));

        SandboxDigilockerProvider provider = new SandboxDigilockerProvider(builder,
            "https://test-api.sandbox.co.in", "key_test_dummy", "secret_test_dummy",
            "https://develop.skadsmangalore.com/", true);
        assertEquals("f1bd0342-cc1d-4051-8301-e8ee17e3a3c3", provider.initiate().id());
        server.verify();
    }

    @Test
    void rejectsTestCredentialsOnLiveHost() {
        assertThrows(IllegalArgumentException.class, () -> new SandboxDigilockerProvider(RestClient.builder(),
            "https://api.sandbox.co.in", "key_test_dummy", "secret_test_dummy",
            "https://develop.skadsmangalore.com/", true));
    }
}
