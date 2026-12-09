package com.los.customerPortalEntity;

import com.los.customerEntity.Customer;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

@Entity
@Table(name = "LOS_CUSTOMER_PORTAL_ACCOUNT")
@Getter
@Setter
@NoArgsConstructor
public class CustomerPortalAccount {
	@Id
	@Column(name = "PORTAL_ACCOUNT_ID", length = 40)
	private String id;

	@OneToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "CUSTOMER_ID", nullable = false, unique = true)
	private Customer customer;

	@Column(name = "CBS_CUSTOMER_ID", nullable = false, unique = true, length = 100)
	private String cbsCustomerId;

	@Column(name = "ACCOUNT_NUMBER", unique = true, length = 30)
	private String accountNumber;

	@Column(name = "LOGIN_EMAIL", nullable = false, length = 254)
	private String loginEmail;

	@Column(name = "PASSWORD_HASH", length = 255)
	private String passwordHash;

	@Enumerated(EnumType.STRING)
	@Column(name = "ACCOUNT_STATUS", nullable = false, length = 30)
	private CustomerPortalAccountStatus status;

	@Column(name = "PASSWORD_SET_AT")
	private LocalDateTime passwordSetAt;

	@Column(name = "CREATED_AT", nullable = false)
	private LocalDateTime createdAt;

	@Column(name = "UPDATED_AT")
	private LocalDateTime updatedAt;

	@Version
	@Column(name = "VERSION", nullable = false)
	private Long version;
}
