package com.los.customerException;

public class DuplicateMembershipNumberException extends RuntimeException {
    public DuplicateMembershipNumberException() {
        super("A customer already exists with this Membership Number");
    }
}
