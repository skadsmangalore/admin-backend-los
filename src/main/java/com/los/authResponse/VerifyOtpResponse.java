package com.los.authResponse;

public record VerifyOtpResponse(
        String message,
        boolean verified
) {
}