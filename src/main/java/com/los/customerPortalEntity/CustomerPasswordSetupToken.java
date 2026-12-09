package com.los.customerPortalEntity;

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
@Table(name = "LOS_CUSTOMER_PASSWORD_TOKEN")
@Getter
@Setter
@NoArgsConstructor
public class CustomerPasswordSetupToken {
	@Id
	@Column(name = "TOKEN_ID", length = 40)
	private String id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "PORTAL_ACCOUNT_ID", nullable = false)
	private CustomerPortalAccount portalAccount;

	@Column(name = "TOKEN_HASH", nullable = false, unique = true, length = 64)
	private String tokenHash;

	@Column(name = "EXPIRES_AT", nullable = false)
	private LocalDateTime expiresAt;

	@Column(name = "USED_AT")
	private LocalDateTime usedAt;

	@Column(name = "REVOKED_AT")
	private LocalDateTime revokedAt;

	@Column(name = "CREATED_AT", nullable = false)
	private LocalDateTime createdAt;

	@Column(name = "CREATED_BY", length = 100)
	private String createdBy;

	@Column(name = "EMAIL_STATUS", nullable = false, length = 20)
	private String emailStatus;

	@Column(name = "EMAIL_ATTEMPTED_AT")
	private LocalDateTime emailAttemptedAt;

	@Column(name = "EMAIL_SENT_AT")
	private LocalDateTime emailSentAt;
}
