package com.los.authException;

public class EmailDeliveryException extends RuntimeException {

    public EmailDeliveryException(Throwable cause) {
        super("The verification email could not be sent. Please try again later.", cause);
    }
}
