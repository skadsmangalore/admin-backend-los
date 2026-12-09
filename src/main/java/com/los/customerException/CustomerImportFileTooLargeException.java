package com.los.customerException;

public class CustomerImportFileTooLargeException extends RuntimeException {
	public CustomerImportFileTooLargeException() {
		super("CSV file must not exceed 5 MB");
	}
}
