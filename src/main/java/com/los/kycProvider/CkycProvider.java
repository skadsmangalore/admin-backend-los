package com.los.kycProvider;

public interface CkycProvider {
	SearchResult search(SearchCommand command);
	DownloadResult download(DownloadCommand command);
	UploadResult upload(UploadCommand command);

	record SearchCommand(
			String caseId,
			String subjectId,
			String recordType,
			String idType,
			String identifier,
			String consentId
	) {
	}

	record SearchResult(
			String status,
			String ckycNumber,
			String providerReference,
			String providerResponseCode
	) {
	}

	record DownloadCommand(
			String caseId,
			String subjectId,
			String ckycNumber,
			String consentId
	) {
	}

	record DownloadResult(
			String status,
			String matchStatus,
			String matchDetailsJson,
			String providerReference,
			String providerResponseCode,
			String rawResponseObjectId
	) {
	}

	record UploadCommand(
			String caseId,
			String subjectId,
			String recordType,
			String consentId
	) {
	}

	record UploadResult(
			String status,
			String ckycNumber,
			String providerReference,
			String providerResponseCode
	) {
	}
}
