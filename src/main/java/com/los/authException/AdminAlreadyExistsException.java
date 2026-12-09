package com.los.authException;

public class AdminAlreadyExistsException extends RuntimeException {
    public AdminAlreadyExistsException() { super("An admin account already exists for this email."); }
}