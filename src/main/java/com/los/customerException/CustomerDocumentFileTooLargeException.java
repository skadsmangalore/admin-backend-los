package com.los.customerException;

public class CustomerDocumentFileTooLargeException extends RuntimeException {

	public CustomerDocumentFileTooLargeException() {
		super("Customer documents cannot exceed 5 MB");
	}
}
