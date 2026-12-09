package com.los.customerException;

public class DuplicateMobileException extends RuntimeException {
    public DuplicateMobileException() {
        super("A customer already exists with this mobile number");
    }
}
