package com.los.kycEntity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

@Entity
@Table(name = "LOS_KYC_CONSENT")
@Getter
@Setter
@NoArgsConstructor
public class KycConsent {
	@Id
	@Column(name = "CONSENT_ID", length = 40)
	private String id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "KYC_CASE_ID", nullable = false)
	private KycCase kycCase;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "SUBJECT_ID", nullable = false)
	private KycSubject subject;

	@Column(name = "CONSENT_TYPE", nullable = false, length = 30)
	private String consentType;

	@Column(name = "CONSENT_TEXT_VERSION", nullable = false, length = 20)
	private String consentTextVersion;

	@Column(name = "CONSENT_EVIDENCE_HASH", length = 128)
	private String consentEvidenceHash;

	@Column(name = "GRANTED", nullable = false)
	private Boolean granted;

	@Column(name = "GRANTED_AT", nullable = false)
	private LocalDateTime grantedAt;

	@Column(name = "CAPTURED_BY", nullable = false, length = 100)
	private String capturedBy;

	@Column(name = "IP_ADDRESS", length = 64)
	private String ipAddress;

	@Column(name = "USER_AGENT", length = 500)
	private String userAgent;

	@Column(name = "EXPIRES_AT")
	private LocalDateTime expiresAt;

	@Column(name = "REVOKED_AT")
	private LocalDateTime revokedAt;
}
