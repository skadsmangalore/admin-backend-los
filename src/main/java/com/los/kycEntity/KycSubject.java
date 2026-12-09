package com.los.kycEntity;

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
@Table(name = "LOS_KYC_SUBJECT")
@Getter
@Setter
@NoArgsConstructor
public class KycSubject {
	@Id
	@Column(name = "SUBJECT_ID", length = 40)
	private String id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "KYC_CASE_ID", nullable = false)
	private KycCase kycCase;

	@Enumerated(EnumType.STRING)
	@Column(name = "SUBJECT_TYPE", nullable = false, length = 30)
	private KycSubjectType subjectType;

	@Column(name = "SOURCE_ENTITY_ID", nullable = false, length = 40)
	private String sourceEntityId;

	@Column(name = "DISPLAY_NAME", nullable = false, length = 200)
	private String displayName;

	@Column(name = "DESIGNATION", length = 100)
	private String designation;

	@Enumerated(EnumType.STRING)
	@Column(name = "STATUS", nullable = false, length = 30)
	private KycSubjectStatus status;

	@Column(name = "CREATED_AT", nullable = false)
	private LocalDateTime createdAt;

	@Column(name = "UPDATED_AT")
	private LocalDateTime updatedAt;

	@Version
	@Column(name = "VERSION", nullable = false)
	private Long version;
}
