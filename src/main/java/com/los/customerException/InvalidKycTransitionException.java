package com.los.customerException;
public class InvalidKycTransitionException extends RuntimeException { public InvalidKycTransitionException(String status) { super("KYC status cannot advance from " + status); } }
