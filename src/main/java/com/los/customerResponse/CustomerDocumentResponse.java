package com.los.customerResponse;

import com.los.customerEntity.CustomerDocument;

import java.time.LocalDateTime;

public record CustomerDocumentResponse(
		String id,
		String customerId,
		String customerName,
		String type,
		String reference,
		String status,
		LocalDateTime uploadedDate,
		LocalDateTime verifiedDate,
		String verifiedBy,
		String remarks,
		String originalFileName,
		String contentType,
		Long fileSize,
		String kycCaseId,
		String subjectId,
		String subjectType,
		Long reviewVersion,
		String rejectionCode,
		String documentName
) {
	public static CustomerDocumentResponse from(CustomerDocument document) {
		return from(document, null);
	}

	public static CustomerDocumentResponse from(CustomerDocument document, String documentName) {
		return new CustomerDocumentResponse(
				document.getId(),
				document.getCustomer().getId(),
				document.getCustomer().getDisplayName(),
				document.getType(),
				document.getReference(),
				document.getStatus(),
				document.getUploadedAt(),
				document.getVerifiedAt(),
				document.getVerifiedBy(),
				document.getRemarks(),
				document.getOriginalFileName(),
				document.getContentType(),
				document.getFileSize(),
				document.getKycCase() == null ? null : document.getKycCase().getId(),
				document.getKycSubject() == null ? null : document.getKycSubject().getId(),
				document.getSubjectType(),
				document.getReviewVersion(),
				document.getRejectionCode(),
				documentName
		);
	}
}
