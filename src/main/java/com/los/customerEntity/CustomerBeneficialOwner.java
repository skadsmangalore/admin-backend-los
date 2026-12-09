package com.los.customerEntity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.LocalDate;

@Entity
@Table(name = "LOS_CUSTOMER_BENEFICIAL_OWNER")
public class CustomerBeneficialOwner {

	@Id
	@Column(name = "ID", length = 40)
	private String id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "CUSTOMER_ID", nullable = false)
	private Customer customer;

	@Column(name = "OWNER_NAME", nullable = false, length = 200)
	private String name;

	@Column(name = "PAN_OR_ID", length = 50)
	private String panOrId;

	@Column(name = "SHARE_PERCENTAGE", precision = 5, scale = 2)
	private BigDecimal sharePercentage;
	@Column(name = "EXISTING_CUSTOMER_ID", length = 30)
	private String existingCustomerId;
	@Column(name = "SORT_ORDER")
	private Integer sortOrder;
	@Column(name = "AADHAAR_LAST4", length = 4)
	private String aadhaarLast4;
	@Column(name = "AADHAAR", length = 12)
	private String aadhaar;
	@Column(name = "DATE_OF_BIRTH")
	private LocalDate dob;
	@Column(name = "GENDER", length = 20)
	private String gender;
	@Column(name = "NATIONALITY", length = 100)
	private String nationality;
	@Column(name = "RESIDENTIAL_ADDRESS", length = 500)
	private String address;
	@Column(name = "MOBILE", length = 15)
	private String mobile;
	@Column(name = "EMAIL", length = 254)
	private String email;
	@Column(name = "CONTROL_PERCENTAGE", precision = 5, scale = 2)
	private BigDecimal controlPercentage;
	@Column(name = "NATURE_OF_CONTROL", length = 30)
	private String natureOfControl;
	@Column(name = "CERSAI_REGISTRATION_NO", length = 100)
	private String cersaiRegistrationNo;
	@Column(name = "KYC_STATUS", nullable = false, length = 30)
	private String kycStatus = "PENDING";
	@Column(name = "IS_PEP", nullable = false)
	private Boolean isPep = Boolean.FALSE;

	public CustomerBeneficialOwner() {
	}

	public String getId() { return id; }
	public void setId(String value) { id = value; }
	public Customer getCustomer() { return customer; }
	public void setCustomer(Customer value) { customer = value; }
	public String getName() { return name; }
	public void setName(String value) { name = value; }
	public String getPanOrId() { return panOrId; }
	public void setPanOrId(String value) { panOrId = value; }
	public BigDecimal getSharePercentage() { return sharePercentage; }
	public void setSharePercentage(BigDecimal value) { sharePercentage = value; }
	public String getExistingCustomerId() { return existingCustomerId; }
	public void setExistingCustomerId(String value) { existingCustomerId = value; }
	public Integer getSortOrder() { return sortOrder; }
	public void setSortOrder(Integer value) { sortOrder = value; }
	public String getAadhaarLast4() { return aadhaarLast4; }
	public void setAadhaarLast4(String value) { aadhaarLast4 = value; }
	@JsonIgnore
	public String getAadhaar() { return aadhaar; }
	public void setAadhaar(String value) { aadhaar = value; }
	public LocalDate getDob() { return dob; }
	public void setDob(LocalDate value) { dob = value; }
	public String getGender() { return gender; }
	public void setGender(String value) { gender = value; }
	public String getNationality() { return nationality; }
	public void setNationality(String value) { nationality = value; }
	public String getAddress() { return address; }
	public void setAddress(String value) { address = value; }
	public String getMobile() { return mobile; }
	public void setMobile(String value) { mobile = value; }
	public String getEmail() { return email; }
	public void setEmail(String value) { email = value; }
	public BigDecimal getControlPercentage() { return controlPercentage; }
	public void setControlPercentage(BigDecimal value) { controlPercentage = value; }
	public String getNatureOfControl() { return natureOfControl; }
	public void setNatureOfControl(String value) { natureOfControl = value; }
	public String getCersaiRegistrationNo() { return cersaiRegistrationNo; }
	public void setCersaiRegistrationNo(String value) { cersaiRegistrationNo = value; }
	public String getKycStatus() { return kycStatus; }
	public void setKycStatus(String value) { kycStatus = value; }
	public Boolean getIsPep() { return isPep; }
	public void setIsPep(Boolean value) { isPep = value; }
}
