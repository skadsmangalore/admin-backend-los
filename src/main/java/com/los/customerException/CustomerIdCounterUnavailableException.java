package com.los.customerException;

public class CustomerIdCounterUnavailableException extends RuntimeException {
    public CustomerIdCounterUnavailableException(String message) {
        super(message);
    }
}
