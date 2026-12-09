package com.los.branchEntity;

import jakarta.persistence.*;
import java.time.LocalDate;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

@Entity
@Table(name = "LOS_BRANCHES")
public class Branch {
	@Id
	@GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "los_branch_seq")
	@SequenceGenerator(name = "los_branch_seq", sequenceName = "LOS_BRANCH_SEQ", allocationSize = 1)
	private Long id;
	@Column(name = "BRANCH_TYPE", nullable = false, length = 30)
	private String type;
	@Column(name = "BRANCH_ID", nullable = false, unique = true, length = 50)
	private String branchId;
	@Column(name = "BANK_NAME", nullable = false, length = 200)
	private String bankName;

	@Column(name = "BRANCH_NAME", length = 200)
	private String branchName;

	@Column(name = "IFSC_CODE", nullable = false, unique = true, length = 11)
	@NotBlank(message = "IFSC Code is required")
	@Pattern(regexp = "^[A-Z]{4}0[A-Z0-9]{6}$", message = "Invalid IFSC Code. Format must be 4 letters, followed by 0, and 6 alphanumeric characters")
	private String ifscCode;
	@Column(nullable = false, length = 300)
	private String location;
	@Column(name = "BRANCH_CONTACT", nullable = false, length = 20)
	private String branchContact;
	@Column(name = "BRANCH_EMAIL", nullable = false, length = 254)
	private String branchEmail;
	@Column(name = "MANAGER_NAME", nullable = false, length = 200)
	private String managerName;
	@Column(name = "MANAGER_EMAIL", nullable = false, length = 254)
	private String managerEmail;
	@Column(name = "MANAGER_PASSWORD_HASH", length = 255)
	private String managerPasswordHash;
	@Column(name = "CONTACT_NUMBER", nullable = false, length = 20)
	private String contactNumber;
	@Column(name = "OPERATING_HOURS", nullable = false, length = 100)
	private String operatingHours;
	@Column(name = "DATE_OPENED", nullable = false)
	private LocalDate dateOpened;
	@Column(nullable = false, length = 20)
	private String status;

	public String getBranchName() {
		return branchName;
	}

	public void setBranchName(String branchName) {
		this.branchName = branchName;
	}

	@Column(name = "FULL_ADDRESS")
	private String fullAddress;

	@Column(name = "CITY")
	private String city;

	@Column(name = "STATE")
	private String state;

	@Column(name = "PINCODE")
	private String pincode;

	@Column(name = "COUNTRY")
	private String country;

	public Long getId() {
		return id;
	}

	public String getType() {
		return type;
	}

	public void setType(String v) {
		type = v;
	}

	public String getBranchId() {
		return branchId;
	}

	public void setBranchId(String v) {
		branchId = v;
	}

	public String getBankName() {
		return bankName;
	}

	public void setBankName(String v) {
		bankName = v;
	}

	public String getIfscCode() {
		return ifscCode;
	}

	public void setIfscCode(String v) {
		ifscCode = v;
	}

	public String getLocation() {
		return location;
	}

	public void setLocation(String v) {
		location = v;
	}

	public String getBranchContact() {
		return branchContact;
	}

	public void setBranchContact(String v) {
		branchContact = v;
	}

	public String getBranchEmail() {
		return branchEmail;
	}

	public void setBranchEmail(String v) {
		branchEmail = v;
	}

	public String getManagerName() {
		return managerName;
	}

	public void setManagerName(String v) {
		managerName = v;
	}

	public String getManagerEmail() {
		return managerEmail;
	}

	public void setManagerEmail(String v) {
		managerEmail = v;
	}

	public String getManagerPasswordHash() {
		return managerPasswordHash;
	}

	public void setManagerPasswordHash(String v) {
		managerPasswordHash = v;
	}

	public String getContactNumber() {
		return contactNumber;
	}

	public void setContactNumber(String v) {
		contactNumber = v;
	}

	public String getOperatingHours() {
		return operatingHours;
	}

	public void setOperatingHours(String v) {
		operatingHours = v;
	}

	public LocalDate getDateOpened() {
		return dateOpened;
	}

	public void setDateOpened(LocalDate v) {
		dateOpened = v;
	}

	public String getStatus() {
		return status;
	}

	public void setStatus(String v) {
		status = v;
	}

	public String getFullAddress() {
		return fullAddress;
	}

	public void setFullAddress(String fullAddress) {
		this.fullAddress = fullAddress;
	}

	public String getCity() {
		return city;
	}

	public void setCity(String city) {
		this.city = city;
	}

	public String getPincode() {
		return pincode;
	}

	public void setPincode(String pincode) {
		this.pincode = pincode;
	}

	public String getCountry() {
		return country;
	}

	public void setCountry(String country) {
		this.country = country;
	}

	public String getState() {
		return state;
	}

	public void setState(String state) {
		this.state = state;
	}
	
	
}
