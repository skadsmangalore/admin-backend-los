package com.los.kycProvider;

import com.fasterxml.jackson.databind.JsonNode;
import com.los.kycException.KycProviderRequestException;
import com.los.kycException.KycProviderRequestException.FailureReason;
import com.los.kycException.KycProviderUnavailableException;
import com.los.kycException.KycWorkflowException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import java.time.LocalDateTime;
import java.util.Map;

/** Sandbox.co.in direct Aadhaar OTP adapter; never exposes provider credentials or identity data. */
public final class SandboxAadhaarEkycProvider implements AadhaarEkycProvider {
    private static final Logger log = LoggerFactory.getLogger(SandboxAadhaarEkycProvider.class);
    private static final String TEST_URL = "https://test-api.sandbox.co.in";
    private static final String LIVE_URL = "https://api.sandbox.co.in";
    private static final String PROVIDER_NAME = "Sandbox Aadhaar OTP";
    private final RestClient client;
    private final String apiKey;
    private final String apiSecret;

    public SandboxAadhaarEkycProvider(RestClient.Builder builder, String baseUrl, String apiKey, String apiSecret) {
        if (!TEST_URL.equals(baseUrl) && !LIVE_URL.equals(baseUrl)) {
            throw new IllegalArgumentException("Unsupported Sandbox Aadhaar API host");
        }
        String key = apiKey == null ? "" : apiKey.trim();
        String secret = apiSecret == null ? "" : apiSecret.trim();
        if ((LIVE_URL.equals(baseUrl) && (key.startsWith("key_test") || secret.startsWith("secret_test")))
                || (TEST_URL.equals(baseUrl) && (key.startsWith("key_live") || secret.startsWith("secret_live")))) {
            throw new IllegalArgumentException("Sandbox Aadhaar credentials do not match the selected API host");
        }
        this.client = builder.clone().baseUrl(baseUrl).build();
        this.apiKey = key;
        this.apiSecret = secret;
    }

    @Override
    public OtpRequestResult requestOtp(OtpRequestCommand command) {
        requireConfigured();
        if (command == null || command.aadhaarReference() == null
                || !command.aadhaarReference().matches("[0-9]{12}")) {
            throw new KycWorkflowException("A full 12-digit Aadhaar number is required for direct OTP verification");
        }
        try {
            JsonNode response = client.post()
                    .uri("/kyc/aadhaar/okyc/otp")
                    .header("Authorization", authenticate())
                    .header("x-api-key", apiKey)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("@entity", "in.co.sandbox.kyc.aadhaar.okyc.otp.request",
                            "aadhaar_number", command.aadhaarReference(), "consent", "y", "reason", "For KYC"))
                    .retrieve().body(JsonNode.class);
            JsonNode data = successfulData(response, "request_otp");
            String reference = value(data, "reference_id");
            if (reference.isBlank()) {
                throw providerRequestException("request_otp", "MISSING_REFERENCE", FailureReason.MISSING_REFERENCE);
            }
            // Sandbox does not publish an OTP expiry in this response. Keep the local
            // verification window conservative; the provider remains authoritative.
            return new OtpRequestResult(reference, null, LocalDateTime.now().plusMinutes(5), "200");
        } catch (RestClientException exception) {
            throw providerRequestException("request_otp", exception);
        }
    }

    @Override
    public OtpVerifyResult verifyOtp(OtpVerifyCommand command) {
        requireConfigured();
        if (command == null || command.providerTransactionId() == null
                || command.providerTransactionId().isBlank() || command.otp() == null
                || !command.otp().matches("[0-9]{6}")) {
            throw new KycWorkflowException("A valid Aadhaar OTP transaction and six-digit OTP are required");
        }
        try {
            JsonNode response = client.post()
                    .uri("/kyc/aadhaar/okyc/otp/verify")
                    .header("Authorization", authenticate())
                    .header("x-api-key", apiKey)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("@entity", "in.co.sandbox.kyc.aadhaar.okyc.request",
                            "reference_id", command.providerTransactionId(), "otp", command.otp()))
                    .retrieve().body(JsonNode.class);
            JsonNode data = successfulData(response, "verify_otp");
            String reference = value(data, "reference_id");
            if (!reference.isBlank() && !command.providerTransactionId().equals(reference)) {
                throw providerRequestException("verify_otp", "REFERENCE_MISMATCH");
            }
            String status = value(data, "status");
            if (status.isBlank()) {
                switch (value(data, "message")) {
                    case "Invalid OTP":
                        return new OtpVerifyResult(false, null, "INVALID_OTP");
                    case "OTP Expired":
                        return new OtpVerifyResult(false, null, "OTP_EXPIRED");
                    case "Request under process, please try after 30 seconds":
                        throw new KycWorkflowException("Sandbox is still processing this OTP verification. Wait 30 seconds, then click Verify Aadhaar OTP again. No successful verification was recorded.");
                    default:
                        throw providerRequestException("verify_otp", "MISSING_STATUS");
                }
            }
            if (reference.isBlank()) {
                throw providerRequestException("verify_otp", "MISSING_REFERENCE");
            }
            boolean verified = "VALID".equals(status);
            return new OtpVerifyResult(verified, verified ? command.providerTransactionId() : null, status);
        } catch (RestClientException exception) {
            throw providerRequestException("verify_otp", exception);
        }
    }

    private String authenticate() {
        try {
            JsonNode response = client.post()
                    .uri("/authenticate")
                    .header("x-api-key", apiKey)
                    .header("x-api-secret", apiSecret)
                    .retrieve().body(JsonNode.class);
            String token = value(successfulData(response, "authenticate"), "access_token");
            if (token.isBlank() || token.chars().anyMatch(Character::isWhitespace)) {
                throw providerRequestException("authenticate", "INVALID_ACCESS_TOKEN_RESPONSE");
            }
            return token;
        } catch (RestClientException exception) {
            throw providerRequestException("authenticate", exception);
        }
    }

    private void requireConfigured() {
        if (apiKey.isBlank() || apiSecret.isBlank()
                || apiKey.chars().anyMatch(Character::isWhitespace)
                || apiSecret.chars().anyMatch(Character::isWhitespace)) {
            throw new KycProviderUnavailableException("Sandbox Aadhaar OTP");
        }
    }

    private JsonNode successfulData(JsonNode response, String operation) {
        if (response == null || response.path("code").asInt() != 200 || !response.path("data").isObject()) {
            log.warn("Sandbox Aadhaar failure operation={} reason=INVALID_RESPONSE_ENVELOPE providerCode={} dataIsObject={}",
                    operation, response == null ? -1 : response.path("code").asInt(-1),
                    response != null && response.path("data").isObject());
            throw new KycProviderRequestException(PROVIDER_NAME);
        }
        return response.path("data");
    }

    private String value(JsonNode data, String key) {
        JsonNode node = data.path(key);
        return node.isValueNode() && !node.isNull() ? node.asText() : "";
    }

    private KycProviderRequestException providerRequestException(String operation, String reason) {
        return providerRequestException(operation, reason, FailureReason.GENERIC);
    }

    private KycProviderRequestException providerRequestException(String operation, String reason,
            FailureReason publicReason) {
        log.warn("Sandbox Aadhaar failure operation={} reason={}", operation, reason);
        return new KycProviderRequestException(PROVIDER_NAME, publicReason);
    }

    private KycProviderRequestException providerRequestException(String operation, RestClientException exception) {
        // Exception messages and response bodies can contain credentials or Aadhaar data.
        // Log only status numbers and exception class names.
        int httpStatus = exception instanceof RestClientResponseException responseException
                ? responseException.getStatusCode().value() : -1;
        log.warn("Sandbox Aadhaar failure operation={} reason=HTTP_OR_DECODE_FAILURE httpStatus={} exception={} cause={}",
                operation, httpStatus, exception.getClass().getSimpleName(),
                exception.getMostSpecificCause().getClass().getSimpleName());
        FailureReason reason = httpStatus == 503 ? switch (operation) {
            case "verify_otp" -> FailureReason.OTP_VERIFICATION_UNAVAILABLE;
            case "authenticate" -> FailureReason.AUTHENTICATION_UNAVAILABLE;
            default -> FailureReason.SOURCE_UNAVAILABLE;
        } : FailureReason.GENERIC;
        return new KycProviderRequestException(PROVIDER_NAME, reason);
    }
}
