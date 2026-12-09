package com.los.authException;

public class OtpExpiredException extends RuntimeException {

    public OtpExpiredException() {
        super("OTP has expired. Please request a new OTP.");
    }
}