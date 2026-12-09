package com.los.kycEntity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "LOS_KYC_FACE_TXN")
@Getter
@Setter
@NoArgsConstructor
public class KycFaceTransaction {
	@Id
	@Column(name = "FACE_TXN_ID", length = 40)
	private String id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "KYC_CASE_ID", nullable = false)
	private KycCase kycCase;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "SUBJECT_ID", nullable = false)
	private KycSubject subject;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "CONSENT_ID", nullable = false)
	private KycConsent consent;

	@Column(name = "PROVIDER_TXN_ID", unique = true, length = 100)
	private String providerTransactionId;

	@Column(name = "STATUS", nullable = false, length = 30)
	private String status;

	@Column(name = "LIVENESS_SCORE", precision = 7, scale = 4)
	private BigDecimal livenessScore;

	@Column(name = "MATCH_SCORE", precision = 7, scale = 4)
	private BigDecimal matchScore;

	@Column(name = "EVIDENCE_OBJECT_ID", length = 500)
	private String evidenceObjectId;

	@Column(name = "PROVIDER_RESPONSE_CODE", length = 50)
	private String providerResponseCode;

	@Column(name = "LAST_ERROR_CODE", length = 50)
	private String lastErrorCode;

	@Column(name = "CAPTURED_AT")
	private LocalDateTime capturedAt;

	@Column(name = "VERIFIED_AT")
	private LocalDateTime verifiedAt;

	@Column(name = "CREATED_AT", nullable = false)
	private LocalDateTime createdAt;

	@Column(name = "UPDATED_AT")
	private LocalDateTime updatedAt;

	@Version
	@Column(name = "VERSION", nullable = false)
	private Long version;
}
