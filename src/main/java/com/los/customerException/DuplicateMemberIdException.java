package com.los.customerException;

public class DuplicateMemberIdException extends RuntimeException {
    public DuplicateMemberIdException() {
        super("A customer already exists with this Member ID");
    }
}
