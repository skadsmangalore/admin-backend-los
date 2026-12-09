package com.los.kycEntity;

import com.los.customerEntity.Customer;
import com.fasterxml.jackson.annotation.JsonIgnore;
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
import java.time.LocalDate;

@Entity
@Table(name = "LOS_CUSTOMER_AUTH_SIGNATORY")
@Getter
@Setter
@NoArgsConstructor
public class CustomerAuthSignatory {
	@Id
	@Column(name = "SIGNATORY_ID", length = 40)
	private String id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "CUSTOMER_ID", nullable = false)
	private Customer customer;

	@Column(name = "FULL_NAME", nullable = false, length = 200)
	private String fullName;

	@Column(name = "DESIGNATION", length = 100)
	private String designation;

	@Column(name = "PAN", length = 10)
	private String pan;

	@Column(name = "AADHAAR_LAST4", length = 4)
	private String aadhaarLast4;

	@JsonIgnore
	@Column(name = "AADHAAR", length = 12)
	private String aadhaar;

	@Column(name = "AADHAAR_REFERENCE", length = 100)
	private String aadhaarReference;

	@Column(name = "MOBILE", length = 15)
	private String mobile;

	@Column(name = "EMAIL", length = 254)
	private String email;

	@Column(name = "EXISTING_CUSTOMER_ID", length = 30)
	private String existingCustomerId;

	@Column(name = "AUTHORITY_TYPE", length = 100)
	private String authorityType;

	@Column(name = "SIGNING_AUTHORITY", length = 100)
	private String signingAuthority;

	@Column(name = "SCOPE_OF_AUTHORITY", length = 500)
	private String scopeOfAuthority;

	@Column(name = "BOARD_RESOLUTION_REF", length = 200)
	private String boardResolutionRef;

	@Column(name = "EFFECTIVE_DATE")
	private LocalDate effectiveDate;

	@Column(name = "EXPIRY_DATE")
	private LocalDate expiryDate;

	@Column(name = "KYC_STATUS", nullable = false, length = 30)
	private String kycStatus;

	@Column(name = "ACTIVE", nullable = false)
	private Boolean active;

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
