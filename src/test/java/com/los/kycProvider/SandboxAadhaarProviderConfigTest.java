package com.los.kycProvider;

import com.los.config.KycProviderConfig;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import com.los.kycException.KycProviderRequestException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;

class SandboxAadhaarProviderConfigTest {
    private ApplicationContextRunner configured(RestClient.Builder builder) {
        return new ApplicationContextRunner()
                .withBean(RestClient.Builder.class, () -> builder)
                .withUserConfiguration(KycProviderConfig.class)
                .withPropertyValues("SANDBOX_AADHAAR_ENABLED=true",
                        "SANDBOX_AADHAAR_BASE_URL=https://test-api.sandbox.co.in",
                        "SANDBOX_AADHAAR_API_KEY=key_test_dummy",
                        "SANDBOX_AADHAAR_API_SECRET=secret_test_dummy");
    }

    @Test
    void configuredProviderAuthenticatesAndRequestsOtpWithoutBearerPrefix() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo("https://test-api.sandbox.co.in/authenticate"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("x-api-key", "key_test_dummy"))
                .andExpect(header("x-api-secret", "secret_test_dummy"))
                .andRespond(withSuccess("""
                        {"code":200,"data":{"access_token":"provider-access-token"}}
                        """, MediaType.APPLICATION_JSON));
        server.expect(requestTo("https://test-api.sandbox.co.in/kyc/aadhaar/okyc/otp"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("Authorization", "provider-access-token"))
                .andExpect(header("x-api-key", "key_test_dummy"))
                .andExpect(content().json("""
                        {"@entity":"in.co.sandbox.kyc.aadhaar.okyc.otp.request",
                         "aadhaar_number":"123456789012","consent":"y","reason":"For KYC"}
                        """, true))
                .andRespond(withSuccess("""
                        {"code":200,"data":{"reference_id":1234567,"message":"OTP sent successfully"}}
                        """, MediaType.APPLICATION_JSON));

        configured(builder).run(context -> {
                    var result = context.getBean(AadhaarEkycProvider.class).requestOtp(
                            new AadhaarEkycProvider.OtpRequestCommand("CASE-1", "SUB-1", "123456789012", "CON-1"));
                    assertEquals("1234567", result.providerTransactionId());
                });
        server.verify();
    }

    @Test
    void onlyMatchingValidOtpResponseIsVerified() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo("https://test-api.sandbox.co.in/authenticate"))
                .andRespond(withSuccess("{\"code\":200,\"data\":{\"access_token\":\"provider-access-token\"}}",
                        MediaType.APPLICATION_JSON));
        server.expect(requestTo("https://test-api.sandbox.co.in/kyc/aadhaar/okyc/otp/verify"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("Authorization", "provider-access-token"))
                .andExpect(content().json("""
                        {"@entity":"in.co.sandbox.kyc.aadhaar.okyc.request",
                         "reference_id":"1234567","otp":"121212"}
                        """, true))
                .andRespond(withSuccess("""
                        {"code":200,"data":{"reference_id":1234567,"status":"VALID",
                         "name":"John Doe","date_of_birth":"21-04-1985","gender":"M"}}
                        """, MediaType.APPLICATION_JSON));
        configured(builder).run(context -> {
            var result = context.getBean(AadhaarEkycProvider.class).verifyOtp(
                    new AadhaarEkycProvider.OtpVerifyCommand("1234567", "121212"));
            assertTrue(result.verified());
            assertEquals("1234567", result.uidReference());
        });
        server.verify();
    }

    @Test
    void disabledProviderCannotRequestOtp() {
        new ApplicationContextRunner()
                .withBean(RestClient.Builder.class, RestClient::builder)
                .withUserConfiguration(KycProviderConfig.class)
                .run(context -> {
                    try {
                        context.getBean(AadhaarEkycProvider.class).requestOtp(
                                new AadhaarEkycProvider.OtpRequestCommand("CASE-1", "SUB-1", "123456789012", "CON-1"));
                    } catch (com.los.kycException.KycProviderUnavailableException expected) {
                        assertFalse(expected.getMessage().isBlank());
                        return;
                    }
                    throw new AssertionError("Disabled provider must reject OTP requests");
                });
    }

    @Test
    void liveHostRejectsTestCredentialsBeforeAnyRequest() {
        assertThrows(IllegalArgumentException.class, () ->
                new SandboxAadhaarEkycProvider(RestClient.builder(), "https://api.sandbox.co.in",
                        "key_test_dummy", "secret_test_dummy"));
    }

    @Test
    void providerErrorUsesAadhaarMessageWithoutLeakingResponse() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo("https://test-api.sandbox.co.in/authenticate"))
                .andRespond(withSuccess("{\"code\":500,\"data\":{\"access_token\":\"private-value\"}}",
                        MediaType.APPLICATION_JSON));
        configured(builder).run(context -> {
            var error = assertThrows(KycProviderRequestException.class, () ->
                    context.getBean(AadhaarEkycProvider.class).requestOtp(
                            new AadhaarEkycProvider.OtpRequestCommand("CASE-1", "SUB-1", "123456789012", "CON-1")));
            assertTrue(error.getMessage().contains("Aadhaar"));
            assertFalse(error.getMessage().contains("private-value"));
        });
        server.verify();
    }

    @Test
    void sourceUnavailableExplainsWhyOtpCannotBeConfirmed() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo("https://test-api.sandbox.co.in/authenticate"))
                .andRespond(withSuccess("{\"code\":200,\"data\":{\"access_token\":\"provider-access-token\"}}",
                        MediaType.APPLICATION_JSON));
        server.expect(requestTo("https://test-api.sandbox.co.in/kyc/aadhaar/okyc/otp"))
                .andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body("{\"code\":503,\"message\":\"private provider details\"}"));

        configured(builder).run(context -> {
            var error = assertThrows(KycProviderRequestException.class, () ->
                    context.getBean(AadhaarEkycProvider.class).requestOtp(
                            new AadhaarEkycProvider.OtpRequestCommand("CASE-1", "SUB-1", "123456789012", "CON-1")));
            assertTrue(error.getMessage().contains("unavailable"));
            assertTrue(error.getMessage().contains("could not be confirmed"));
            assertFalse(error.getMessage().contains("private provider details"));
        });
        server.verify();
    }

    @Test
    void missingReferenceDoesNotClaimOtpWasSent() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo("https://test-api.sandbox.co.in/authenticate"))
                .andRespond(withSuccess("{\"code\":200,\"data\":{\"access_token\":\"provider-access-token\"}}",
                        MediaType.APPLICATION_JSON));
        server.expect(requestTo("https://test-api.sandbox.co.in/kyc/aadhaar/okyc/otp"))
                .andRespond(withSuccess("{\"code\":200,\"data\":{\"message\":\"private provider details\"}}",
                        MediaType.APPLICATION_JSON));

        configured(builder).run(context -> {
            var error = assertThrows(KycProviderRequestException.class, () ->
                    context.getBean(AadhaarEkycProvider.class).requestOtp(
                            new AadhaarEkycProvider.OtpRequestCommand("CASE-1", "SUB-1", "123456789012", "CON-1")));
            assertTrue(error.getMessage().contains("reference"));
            assertTrue(error.getMessage().contains("cannot be verified"));
            assertFalse(error.getMessage().contains("private provider details"));
        });
        server.verify();
    }
}
