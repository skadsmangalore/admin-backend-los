package com.los.kycException;

public class KycSubjectNotFoundException extends RuntimeException {
	public KycSubjectNotFoundException(String subjectId) {
		super("KYC subject not found: " + subjectId);
	}
}
