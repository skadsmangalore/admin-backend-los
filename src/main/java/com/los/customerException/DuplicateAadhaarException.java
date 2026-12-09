package com.los.customerException;

public class DuplicateAadhaarException extends RuntimeException {
    public DuplicateAadhaarException() {
        super("A customer already exists with this Aadhaar number");
    }
}
