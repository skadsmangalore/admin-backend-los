package com.los.loanProductException;

public class LoanProductNotFoundException extends RuntimeException {
    public LoanProductNotFoundException(String id) {
        super("Loan product " + id + " was not found");
    }
}
