package com.los.kycResponse;

public record KycDigilockerResponse(
    String sessionId,
    String subjectId,
    String status,
    String authorizationUrl,
    String reviewReason
) {
    public KycDigilockerResponse(String sessionId, String subjectId, String status, String authorizationUrl) {
        this(sessionId, subjectId, status, authorizationUrl, null);
    }
}
