package com.los.customerException;

public class DocumentStorageUnavailableException extends RuntimeException {

	public DocumentStorageUnavailableException() {
		this("Customer document storage is not configured");
	}

	public DocumentStorageUnavailableException(String message) {
		super(message);
	}
}
