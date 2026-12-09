package com.los.customerException;
public class CustomerNotFoundException extends RuntimeException { public CustomerNotFoundException(String id) { super("Customer not found: " + id); } }
