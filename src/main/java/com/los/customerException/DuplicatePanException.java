package com.los.customerException;
public class DuplicatePanException extends RuntimeException { public DuplicatePanException(String pan) { super("A customer already exists with PAN " + pan); } }
