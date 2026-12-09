package com.los.kycEntity;

import com.los.customerEntity.Customer;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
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
@Table(name = "LOS_KYC_CASE")
@Getter
@Setter
@NoArgsConstructor
public class KycCase {
	@Id
	@Column(name = "KYC_CASE_ID", length = 40)
	private String id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "CUSTOMER_ID", nullable = false)
	private Customer customer;

	@Column(name = "CUSTOMER_TYPE", nullable = false, length = 30)
	private String customerType;

	@Enumerated(EnumType.STRING)
	@Column(name = "STATUS", nullable = false, length = 30)
	private KycCaseStatus status;

	@Enumerated(EnumType.STRING)
	@Column(name = "VERIFICATION_MODE", nullable = false, length = 30)
	private KycVerificationMode verificationMode;

	@Column(name = "CURRENT_STAGE", nullable = false, length = 50)
	private String currentStage;

	@Column(name = "ACTIVE_FLAG", nullable = false)
	private Boolean active = true;

	@Column(name = "REVIEWER_NOTES", length = 2000)
	private String reviewerNotes;

	@Column(name = "SUBMITTED_AT")
	private LocalDateTime submittedAt;

	@Column(name = "SUBMITTED_BY", length = 100)
	private String submittedBy;

	@Column(name = "VERIFIED_AT")
	private LocalDateTime verifiedAt;

	@Column(name = "VERIFIED_BY", length = 100)
	private String verifiedBy;

	@Column(name = "REJECTED_AT")
	private LocalDateTime rejectedAt;

	@Column(name = "REJECTED_BY", length = 100)
	private String rejectedBy;

	@Column(name = "REJECTION_CODE", length = 50)
	private String rejectionCode;

	@Column(name = "REJECTION_REASON", length = 1000)
	private String rejectionReason;

	@Column(name = "CREATED_AT", nullable = false)
	private LocalDateTime createdAt;

	@Column(name = "CREATED_BY", nullable = false, length = 100)
	private String createdBy;

	@Column(name = "UPDATED_AT")
	private LocalDateTime updatedAt;

	@Column(name = "UPDATED_BY", length = 100)
	private String updatedBy;

	@Version
	@Column(name = "VERSION", nullable = false)
	private Long version;
}
