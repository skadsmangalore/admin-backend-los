package com.los.kycEntity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Lob;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

@Entity
@Table(name = "LOS_KYC_CKYC")
@Getter
@Setter
@NoArgsConstructor
public class KycCkycRecord {
	@Id
	@Column(name = "CKYC_RECORD_ID", length = 40)
	private String id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "KYC_CASE_ID", nullable = false)
	private KycCase kycCase;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "SUBJECT_ID", nullable = false)
	private KycSubject subject;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "CONSENT_ID")
	private KycConsent consent;

	@Column(name = "CKYC_NUMBER", length = 14)
	private String ckycNumber;

	@Column(name = "RECORD_TYPE", nullable = false, length = 30)
	private String recordType;

	@Column(name = "SEARCH_ID_TYPE", length = 30)
	private String searchIdType;

	@Column(name = "SEARCH_ID_MASKED", length = 100)
	private String searchIdMasked;

	@Column(name = "SEARCH_STATUS", nullable = false, length = 30)
	private String searchStatus;

	@Column(name = "DOWNLOAD_STATUS", nullable = false, length = 30)
	private String downloadStatus;

	@Column(name = "UPLOAD_STATUS", nullable = false, length = 30)
	private String uploadStatus;

	@Column(name = "MATCH_STATUS", nullable = false, length = 30)
	private String matchStatus;

	@Lob
	@Column(name = "MATCH_DETAILS_JSON")
	private String matchDetailsJson;

	@Column(name = "PROVIDER_REFERENCE", length = 100)
	private String providerReference;

	@Column(name = "PROVIDER_RESPONSE_CODE", length = 50)
	private String providerResponseCode;

	@Column(name = "RAW_RESPONSE_OBJECT_ID", length = 500)
	private String rawResponseObjectId;

	@Column(name = "SEARCHED_AT")
	private LocalDateTime searchedAt;

	@Column(name = "DOWNLOADED_AT")
	private LocalDateTime downloadedAt;

	@Column(name = "UPLOAD_SUBMITTED_AT")
	private LocalDateTime uploadSubmittedAt;

	@Column(name = "CKYC_GENERATED_AT")
	private LocalDateTime ckycGeneratedAt;

	@Column(name = "CREATED_AT", nullable = false)
	private LocalDateTime createdAt;

	@Column(name = "UPDATED_AT")
	private LocalDateTime updatedAt;

	@Version
	@Column(name = "VERSION", nullable = false)
	private Long version;
}
