package com.los.kycProvider;

import com.los.kycException.KycProviderRequestException;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

class SandboxAadhaarFailureTest {
    @Test
    void verification503DoesNotClaimOtpDeliveryFailed() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo("https://test-api.sandbox.co.in/authenticate"))
                .andRespond(withSuccess("{\"code\":200,\"data\":{\"access_token\":\"test-token\"}}",
                        MediaType.APPLICATION_JSON));
        server.expect(requestTo("https://test-api.sandbox.co.in/kyc/aadhaar/okyc/otp/verify"))
                .andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE)
                        .body("private provider details"));
        var provider = new SandboxAadhaarEkycProvider(builder, "https://test-api.sandbox.co.in",
                "key_test_dummy", "secret_test_dummy");

        var error = assertThrows(KycProviderRequestException.class,
                () -> provider.verifyOtp(new AadhaarEkycProvider.OtpVerifyCommand("ref-1", "123456")));

        assertTrue(error.getMessage().contains("verification is unavailable"));
        assertTrue(error.getMessage().contains("provider HTTP 503"));
        assertFalse(error.getMessage().contains("OTP delivery"));
        assertFalse(error.getMessage().contains("private provider details"));
        server.verify();
    }

    @Test
    void authentication503IsNotReportedAsOtpDeliveryFailure() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo("https://test-api.sandbox.co.in/authenticate"))
                .andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE).body("private provider details"));
        var provider = new SandboxAadhaarEkycProvider(builder, "https://test-api.sandbox.co.in",
                "key_test_dummy", "secret_test_dummy");

        var error = assertThrows(KycProviderRequestException.class,
                () -> provider.verifyOtp(new AadhaarEkycProvider.OtpVerifyCommand("ref-1", "123456")));

        assertTrue(error.getMessage().contains("authentication service is unavailable"));
        assertFalse(error.getMessage().contains("OTP delivery"));
        assertFalse(error.getMessage().contains("private provider details"));
        server.verify();
    }
}
