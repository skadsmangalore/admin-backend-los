package com.los.kycProvider;

import com.fasterxml.jackson.databind.JsonNode;
import com.los.kycException.KycProviderUnavailableException;
import com.los.kycException.KycWorkflowException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;

public final class SandboxDigilockerProvider implements DigilockerProvider {
    private static final Logger log = LoggerFactory.getLogger(SandboxDigilockerProvider.class);
    private final RestClient client;
    private final String apiKey;
    private final String apiSecret;
    private final String redirectUrl;
    private final boolean enabled;

    public SandboxDigilockerProvider(RestClient.Builder builder, String baseUrl, String apiKey,
                                      String apiSecret, String redirectUrl, boolean enabled) {
        if (!List.of("https://test-api.sandbox.co.in", "https://api.sandbox.co.in").contains(baseUrl)) {
            throw new IllegalArgumentException("Unsupported Sandbox API host");
        }
        this.client = builder.clone().baseUrl(baseUrl).build();
        this.apiKey = apiKey == null ? "" : apiKey.trim();
        this.apiSecret = apiSecret == null ? "" : apiSecret.trim();
        if (("https://api.sandbox.co.in".equals(baseUrl)
                && (this.apiKey.startsWith("key_test") || this.apiSecret.startsWith("secret_test")))
            || ("https://test-api.sandbox.co.in".equals(baseUrl)
                && (this.apiKey.startsWith("key_live") || this.apiSecret.startsWith("secret_live")))) {
            throw new IllegalArgumentException("Sandbox DigiLocker credentials do not match the selected API host");
        }
        this.redirectUrl = redirectUrl == null ? "" : redirectUrl.trim();
        this.enabled = enabled;
        if (enabled && (!this.redirectUrl.startsWith("https://") || URI.create(this.redirectUrl).getHost() == null)) {
            throw new IllegalArgumentException("DigiLocker redirect URL must be HTTPS");
        }
    }

    @Override
    public Session initiate() {
        requireConfigured();
        try {
            JsonNode data = data(client.post().uri("/kyc/digilocker/sessions/init")
                .header("Authorization", authenticate()).header("x-api-key", apiKey)
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("@entity", "in.co.sandbox.kyc.digilocker.session.request",
                    "flow", "signin", "redirect_url", redirectUrl,
                    "doc_types", List.of("aadhaar"),
                    "consent_expiry", Instant.now().plus(Duration.ofHours(3)).toEpochMilli(),
                    "options", Map.of("pinless", true, "force_login", true)))
                .retrieve().body(JsonNode.class));
            String id = value(data, "session_id");
            String url = value(data, "authorization_url");
            URI authorization = URI.create(url);
            if (id.isBlank() || !id.matches("[A-Za-z0-9-]{1,100}") || !"https".equals(authorization.getScheme())
                || !"digilocker.meripehchaan.gov.in".equals(authorization.getHost())) {
                throw new KycWorkflowException("Sandbox returned an invalid DigiLocker session");
            }
            return new Session(id, url);
        } catch (RestClientException exception) {
            throw failed("initiate", exception);
        }
    }

    @Override
    public Status status(String sessionId) {
        requireConfigured();
        validateSessionId(sessionId);
        try {
            JsonNode data = data(client.get().uri("/kyc/digilocker/sessions/{id}/status", sessionId)
                .header("Authorization", authenticate()).header("x-api-key", apiKey)
                .retrieve().body(JsonNode.class));
            String status = value(data, "status");
            if (!List.of("created", "succeeded", "failed", "expired").contains(status)) {
                throw new KycWorkflowException("Sandbox returned an invalid DigiLocker status");
            }
            JsonNode consented = data.path("documents_consented");
            boolean aadhaar = consented.isArray() &&
                java.util.stream.StreamSupport.stream(consented.spliterator(), false)
                    .anyMatch(item -> "aadhaar".equalsIgnoreCase(item.asText()));
            return new Status(status, aadhaar);
        } catch (RestClientException exception) {
            throw failed("status", exception);
        }
    }

    @Override
    public AadhaarDocument aadhaarDocument(String sessionId) {
        requireConfigured();
        validateSessionId(sessionId);
        try {
            JsonNode data = data(client.get().uri("/kyc/digilocker/sessions/{id}/documents/aadhaar", sessionId)
                .header("Authorization", authenticate()).header("x-api-key", apiKey)
                .retrieve().body(JsonNode.class));
            JsonNode files = data.path("files");
            if (!files.isArray() || files.isEmpty()) {
                throw new KycWorkflowException("No issued Aadhaar document was returned by DigiLocker");
            }
            for (JsonNode file : files) {
                if ("in.gov.uidai".equals(value(file.path("metadata"), "issuer_id"))
                    && "application/xml".equalsIgnoreCase(value(file.path("metadata"), "ContentType"))) {
                    return new AadhaarDocument("in.gov.uidai", "application/xml", value(file, "url"));
                }
            }
            throw new KycWorkflowException("No UIDAI issued Aadhaar XML was returned by DigiLocker");
        } catch (RestClientException exception) {
            throw failed("document", exception);
        }
    }

    @Override
    public byte[] downloadAadhaarXml(String url) {
        URI uri = URI.create(url);
        String host = uri.getHost();
        if (!"https".equals(uri.getScheme()) || host == null
            || !host.matches("in-co-sandbox-kyc-digilocker-[a-z0-9-]+\\.s3\\.[a-z0-9-]+\\.amazonaws\\.com")
            || uri.getUserInfo() != null || uri.getPort() != -1) {
            throw new KycWorkflowException("Sandbox returned an invalid Aadhaar document URL");
        }
        try (HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10))
                .followRedirects(HttpClient.Redirect.NEVER).build()) {
            HttpResponse<java.io.InputStream> response = http.send(HttpRequest.newBuilder(uri)
                .timeout(Duration.ofSeconds(20)).GET().build(), HttpResponse.BodyHandlers.ofInputStream());
            try (var stream = response.body()) {
                if (response.statusCode() != 200) throw new KycWorkflowException("Aadhaar document is unavailable");
                byte[] bytes = stream.readNBytes(100_001);
                if (bytes.length > 100_000) throw new KycWorkflowException("Aadhaar XML exceeds the allowed size");
                return bytes;
            }
        } catch (java.io.IOException exception) {
            throw new KycWorkflowException("Aadhaar document could not be retrieved");
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new KycWorkflowException("Aadhaar document retrieval was interrupted");
        }
    }

    private String authenticate() {
        try {
            JsonNode data = data(client.post().uri("/authenticate")
                .header("x-api-key", apiKey).header("x-api-secret", apiSecret)
                .retrieve().body(JsonNode.class));
            String token = value(data, "access_token");
            if (token.isBlank() || token.chars().anyMatch(Character::isWhitespace)) {
                throw new KycWorkflowException("Sandbox authentication returned an invalid token");
            }
            return token;
        } catch (RestClientException exception) {
            throw failed("authenticate", exception);
        }
    }

    private JsonNode data(JsonNode response) {
        if (response == null || response.path("code").asInt() != 200 || !response.path("data").isObject()) {
            throw new KycWorkflowException("Sandbox returned an invalid DigiLocker response");
        }
        return response.path("data");
    }

    private static String value(JsonNode node, String key) {
        JsonNode value = node.path(key);
        return value.isValueNode() && !value.isNull() ? value.asText() : "";
    }

    private void requireConfigured() {
        if (!enabled || apiKey.isBlank() || apiSecret.isBlank()) {
            throw new KycProviderUnavailableException("Sandbox DigiLocker");
        }
    }

    private void validateSessionId(String sessionId) {
        if (sessionId == null || !sessionId.matches("[A-Za-z0-9-]{1,100}")) {
            throw new KycWorkflowException("Invalid DigiLocker session ID");
        }
    }

    private KycWorkflowException failed(String operation, RestClientException exception) {
        int status = exception instanceof RestClientResponseException response ? response.getStatusCode().value() : -1;
        log.warn("Sandbox DigiLocker operation={} httpStatus={} exception={}", operation, status,
            exception.getClass().getSimpleName());
        return new KycWorkflowException("Sandbox DigiLocker is unavailable (HTTP " + status + "). Try again later.");
    }
}
