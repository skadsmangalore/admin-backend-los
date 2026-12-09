package com.los.kycProvider;

public interface DigilockerProvider {
    record Session(String id, String authorizationUrl) {}
    record Status(String value, boolean aadhaarConsented) {}
    record AadhaarDocument(String issuerId, String contentType, String url) {}

    Session initiate();
    Status status(String sessionId);
    AadhaarDocument aadhaarDocument(String sessionId);
    byte[] downloadAadhaarXml(String url);
}
