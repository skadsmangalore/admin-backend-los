package com.los.kycProvider;

import com.los.kycException.KycProviderRequestException;
import com.los.kycException.KycWorkflowException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class SandboxAadhaarResponseTest {
    private MockRestServiceServer server;
    private SandboxAadhaarEkycProvider provider;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        provider = new SandboxAadhaarEkycProvider(builder, "https://test-api.sandbox.co.in",
                "key_test_dummy", "secret_test_dummy");
        server.expect(requestTo("https://test-api.sandbox.co.in/authenticate"))
                .andRespond(withSuccess("""
                        {"code":200,"data":{"access_token":"test-token"}}
                        """, MediaType.APPLICATION_JSON));
    }

    @ParameterizedTest
    @CsvSource({"Invalid OTP,INVALID_OTP", "OTP Expired,OTP_EXPIRED"})
    void documentedFailureWithoutReferenceIsNotAProviderOutage(String message, String expectedCode) {
        expectVerification("""
                {"code":200,"timestamp":1000000000000,
                 "transaction_id":"93589946-3cbd-4a3d-863d-0157e8572047",
                 "data":{"@entity":"in.co.sandbox.kyc.aadhaar.okyc","message":"%s"}}
                """.formatted(message));

        var result = provider.verifyOtp(new AadhaarEkycProvider.OtpVerifyCommand("1234567", "012345"));

        assertFalse(result.verified());
        assertNull(result.uidReference());
        assertEquals(expectedCode, result.providerResponseCode());
        server.verify();
    }

    @Test
    void processingReplyAsksForAnotherVerificationAttemptWithoutClaimingSuccess() {
        expectVerification("""
                {"code":200,"timestamp":1000000000000,
                 "transaction_id":"d51b4e29-0388-4bfb-9daf-aae713e95438",
                 "data":{"@entity":"in.co.sandbox.kyc.aadhaar.okyc",
                         "message":"Request under process, please try after 30 seconds"}}
                """);

        var error = assertThrows(KycWorkflowException.class,
                () -> provider.verifyOtp(new AadhaarEkycProvider.OtpVerifyCommand("1234567", "012345")));

        assertTrue(error.getMessage().contains("30 seconds"));
        assertTrue(error.getMessage().contains("Verify Aadhaar OTP"));
        server.verify();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{\"status\":\"VALID\"}",
            "{\"reference_id\":7654321,\"status\":\"VALID\"}",
            "{\"reference_id\":7654321,\"message\":\"Invalid OTP\"}",
            "{\"reference_id\":1234567,\"message\":\"Aadhaar Card Exists\"}",
            "{\"message\":\"private unknown provider response\"}"
    })
    void missingOrConflictingVerificationEvidenceStillFailsClosed(String data) {
        expectVerification("{\"code\":200,\"data\":" + data + "}");

        var error = assertThrows(KycProviderRequestException.class,
                () -> provider.verifyOtp(new AadhaarEkycProvider.OtpVerifyCommand("1234567", "012345")));

        assertFalse(error.getMessage().contains("private unknown provider response"));
        server.verify();
    }

    @Test
    void matchingValidResponseStillVerifies() {
        expectVerification("""
                {"code":200,"data":{"reference_id":1234567,"status":"VALID",
                 "message":"Aadhaar Card Exists"}}
                """);

        var result = provider.verifyOtp(new AadhaarEkycProvider.OtpVerifyCommand("1234567", "012345"));

        assertTrue(result.verified());
        assertEquals("1234567", result.uidReference());
        server.verify();
    }

    private void expectVerification(String response) {
        server.expect(requestTo("https://test-api.sandbox.co.in/kyc/aadhaar/okyc/otp/verify"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("Authorization", "test-token"))
                .andExpect(content().json("""
                        {"@entity":"in.co.sandbox.kyc.aadhaar.okyc.request",
                         "reference_id":"1234567","otp":"012345"}
                        """, true))
                .andRespond(withSuccess(response, MediaType.APPLICATION_JSON));
    }
}
