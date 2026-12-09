package com.los.loanProductException;

public class DuplicateLoanProductCodeException extends RuntimeException {
    public DuplicateLoanProductCodeException(String productCode) {
        super("Loan product code " + productCode + " already exists");
    }
}
