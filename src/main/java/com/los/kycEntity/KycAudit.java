package com.los.kycEntity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Lob;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

@Entity
@Table(name = "LOS_KYC_AUDIT")
@Getter
@Setter
@NoArgsConstructor
public class KycAudit {
	@Id
	@Column(name = "AUDIT_ID", length = 40)
	private String id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "KYC_CASE_ID", nullable = false)
	private KycCase kycCase;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "SUBJECT_ID")
	private KycSubject subject;

	@Column(name = "EVENT_TYPE", nullable = false, length = 50)
	private String eventType;

	@Column(name = "OLD_STATUS", length = 30)
	private String oldStatus;

	@Column(name = "NEW_STATUS", length = 30)
	private String newStatus;

	@Column(name = "ACTOR_ID", nullable = false, length = 100)
	private String actorId;

	@Column(name = "EVENT_AT", nullable = false)
	private LocalDateTime eventAt;

	@Column(name = "PROVIDER_REFERENCE", length = 100)
	private String providerReference;

	@Column(name = "REQUEST_ID", length = 100)
	private String requestId;

	@Lob
	@Column(name = "DETAILS_JSON")
	private String detailsJson;

	@Column(name = "IP_ADDRESS", length = 64)
	private String ipAddress;
}
