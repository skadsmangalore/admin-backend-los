package com.los.kycException;

public class KycCaseNotFoundException extends RuntimeException {
	public KycCaseNotFoundException(String caseId) {
		super("KYC case not found: " + caseId);
	}
}
