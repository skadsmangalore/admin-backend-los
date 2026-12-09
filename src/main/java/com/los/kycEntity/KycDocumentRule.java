package com.los.kycEntity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;

@Entity
@Table(name = "LOS_KYC_DOCUMENT_RULE")
@Getter
@Setter
@NoArgsConstructor
public class KycDocumentRule {
	@Id
	@Column(name = "RULE_ID", length = 40)
	private String id;

	@Column(name = "CUSTOMER_TYPE", nullable = false, length = 30)
	private String customerType;

	@Enumerated(EnumType.STRING)
	@Column(name = "SUBJECT_TYPE", nullable = false, length = 30)
	private KycSubjectType subjectType;

	@Column(name = "DOC_TYPE", nullable = false, length = 100)
	private String documentType;

	@Column(name = "MANDATORY", nullable = false)
	private Boolean mandatory;

	@Column(name = "ACTIVE", nullable = false)
	private Boolean active;

	@Column(name = "EFFECTIVE_FROM", nullable = false)
	private LocalDate effectiveFrom;

	@Column(name = "EFFECTIVE_TO")
	private LocalDate effectiveTo;
}
