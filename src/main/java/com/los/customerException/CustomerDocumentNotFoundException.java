package com.los.customerException;

public class CustomerDocumentNotFoundException extends RuntimeException {

	public CustomerDocumentNotFoundException(String documentId) {
		super("Customer document not found: " + documentId);
	}
}
