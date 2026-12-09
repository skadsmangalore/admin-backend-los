package com.los.customerPortalException;

public class InvalidPasswordSetupLinkException extends RuntimeException {
	public InvalidPasswordSetupLinkException() {
		super("The password setup link is invalid, expired, already used or revoked");
	}
}
