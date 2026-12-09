package com.los.origination;

import org.springframework.http.HttpStatus;

public class OriginationException extends RuntimeException {
    private final HttpStatus status;
    public OriginationException(HttpStatus status, String message) { super(message); this.status = status; }
    public HttpStatus status() { return status; }
}
