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

import java.time.LocalDateTime;

@Entity
@Table(name = "LOS_KYC_AADHAAR_TXN")
@Getter
@Setter
@NoArgsConstructor
public class KycAadhaarTransaction {
	@Id
	@Column(name = "AADHAAR_TXN_ID", length = 40)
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

	@Column(name = "AADHAAR_LAST4", length = 4)
	private String aadhaarLast4;

	@Column(name = "UID_REFERENCE", length = 100)
	private String uidReference;

	@Column(name = "STATUS", nullable = false, length = 30)
	private String status;

	@Column(name = "REQUESTED_AT", nullable = false)
	private LocalDateTime requestedAt;

	@Column(name = "EXPIRES_AT", nullable = false)
	private LocalDateTime expiresAt;

	@Column(name = "VERIFIED_AT")
	private LocalDateTime verifiedAt;

	@Column(name = "ATTEMPT_COUNT", nullable = false)
	private Integer attemptCount;

	@Column(name = "RESEND_COUNT", nullable = false)
	private Integer resendCount;

	@Column(name = "PROVIDER_RESPONSE_CODE", length = 50)
	private String providerResponseCode;

	@Column(name = "LAST_ERROR_CODE", length = 50)
	private String lastErrorCode;

	@Column(name = "CREATED_AT", nullable = false)
	private LocalDateTime createdAt;

	@Column(name = "UPDATED_AT")
	private LocalDateTime updatedAt;

	@Version
	@Column(name = "VERSION", nullable = false)
	private Long version;
}
