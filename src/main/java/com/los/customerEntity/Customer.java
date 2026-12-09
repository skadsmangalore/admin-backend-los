package com.los.customerEntity;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;

@Entity
@Table(name = "LOS_CUSTOMERS")
public class Customer {
	@Id
	@Column(name = "ID", length = 30)
	private String id;
	@Column(name = "CUSTOMER_TYPE", nullable = false)
	private String type;
	@Column(name = "ACTIVE_STATUS", nullable = false)
	private String status;
	private String statusReason;
	private LocalDate statusChangedAt;
	private String statusChangedBy;
	@Column(nullable = false)
	private String source;
	private String consumerAppCustomerId;
	private String registeredBranch;
	// Persistence-only compatibility value for deployed schemas. It is derived
	// from name parts (or organisation.entityName) and is not exposed by the API.
	@Column(name = "FULL_NAME", nullable = false)
	private String displayName;
	@Column(name = "FIRST_NAME", length = 100)
	private String firstName;
	@Column(name = "MIDDLE_NAME", length = 100)
	private String middleName;
	@Column(name = "LAST_NAME", length = 100)
	private String lastName;
	@Column(nullable = false)
	private LocalDate dob;
	private String gender;
	@Column(nullable = false, unique = true, length = 10)
	private String pan;
	@Column(nullable = false)
	private String aadhaar;
	@Column(nullable = false)
	private String mobile;
	@Column(nullable = false)
	private String email;
	@Column(name = "ALTERNATE_MOBILE", length = 15)
	private String alternateMobile;
	@Column(name = "ALTERNATE_EMAIL", length = 254)
	private String alternateEmail;
	@Column(name = "MEMBER_ID", length = 100)
	private String memberId;
	@Column(name = "MEMBERSHIP_NUMBER", length = 100)
	private String membershipNumber;
	@Column(name = "MARITAL_STATUS", length = 30)
	private String maritalStatus;
	@Column(name = "FATHER_OR_SPOUSE_NAME", length = 200)
	private String fatherOrSpouseName;
	@Column(name = "NATIONALITY", length = 100)
	private String nationality;
	@Column(name = "RESIDENTIAL_STATUS", length = 50)
	private String residentialStatus;
	@Column(name = "NUMBER_OF_DEPENDENTS", precision = 2)
	private Integer numberOfDependents;
	private String addressType;
	private String addressLine1;
	private String addressLine2;
	private String city;
	private String district;
	private String state;
	private String country;
	private String pincode;
	@Column(name = "PERMANENT_ADDRESS_LINE1", length = 300)
	private String permanentAddressLine1;
	@Column(name = "PERMANENT_ADDRESS_LINE2", length = 300)
	private String permanentAddressLine2;
	@Column(name = "PERMANENT_CITY", length = 100)
	private String permanentCity;
	@Column(name = "PERMANENT_DISTRICT", length = 100)
	private String permanentDistrict;
	@Column(name = "PERMANENT_STATE", length = 100)
	private String permanentState;
	@Column(name = "PERMANENT_COUNTRY", length = 100)
	private String permanentCountry;
	@Column(name = "PERMANENT_PINCODE", length = 10)
	private String permanentPincode;
	private String employmentType;
	private String employerName;
	private String designation;
	@Column(name = "EMPLOYMENT_START_DATE")
	private LocalDate employmentStartDate;
	@Column(name = "EMPLOYEE_ID", length = 100)
	private String employeeId;
	@Column(name = "DEPARTMENT", length = 100)
	private String department;
	@Column(name = "EXISTING_EMPLOYER_LOANS", precision = 19, scale = 2)
	private BigDecimal existingEmployerLoans;
	@Column(name = "HAS_EXISTING_LOANS", length = 3)
	private String hasExistingLoans;
	private BigDecimal monthlyNetIncome = BigDecimal.ZERO;
	private BigDecimal otherMonthlyIncome = BigDecimal.ZERO;
	private BigDecimal existingMonthlyObligations = BigDecimal.ZERO;
	@Column(name = "OCCUPATION_TYPE", length = 50)
	private String occupationType;
	@Column(name = "PRACTICE_NAME", length = 200)
	private String practiceName;
	@Column(name = "NATURE_OF_WORK", length = 200)
	private String natureOfWork;
	@Column(name = "SELF_EMPLOYED_START_DATE")
	private LocalDate selfEmployedStartDate;
	@Column(name = "PROFESSION", length = 50)
	private String profession;
	@Column(name = "PRACTICE_ORG_NAME", length = 200)
	private String practiceOrgName;
	@Column(name = "YEARS_IN_PROFESSION")
	private Integer yearsInProfession;
	@Column(name = "AGRICULTURE_TYPE", length = 50)
	private String agricultureType;
	@Column(name = "LAND_OWNERSHIP_TYPE", length = 30)
	private String landOwnershipType;
	@Column(name = "LAND_AREA", precision = 12, scale = 4)
	private BigDecimal landArea;
	@Column(name = "LAND_AREA_UNIT", length = 20)
	private String landAreaUnit;
	@Column(name = "YEARS_IN_AGRICULTURE")
	private Integer yearsInAgriculture;
	@Column(name = "INSTITUTION_NAME", length = 200)
	private String institutionName;
	@Column(name = "COURSE_PROGRAM", length = 200)
	private String courseProgram;
	@Column(name = "EXPECTED_GRADUATION_YEAR", length = 4)
	private String expectedGraduationYear;
	@Column(name = "PREVIOUS_OCCUPATION", length = 200)
	private String previousOccupation;
	@Column(name = "PREVIOUS_EMPLOYER", length = 200)
	private String previousEmployer;
	@Column(name = "PENSION_TYPE", length = 50)
	private String pensionType;
	@Column(name = "OCCUPATION_DESCRIPTION", length = 500)
	private String occupationDescription;
	@Column(name = "SOURCE_OF_INCOME", length = 50)
	private String sourceOfIncome;
	@Column(name = "ANNUAL_INCOME", precision = 19, scale = 2)
	private BigDecimal annualIncome;
	@Column(name = "ORG_OPERATION_TYPE", length = 50)
	private String organisationOperationType;
	@Column(name = "ORG_CONSTITUTION", length = 50)
	private String organisationConstitution;
	@Column(name = "MCA_REGISTRATION_NO", length = 21)
	private String mcaRegistrationNumber;
	@Column(name = "INDUSTRY_TYPE", length = 100)
	private String industryType;
	@Column(name = "ANNUAL_TURNOVER", precision = 19, scale = 2)
	private BigDecimal annualTurnover;
	@Column(name = "GSTIN", length = 15)
	private String gstin;
	@Column(name = "ORG_TRADE_NAME", length = 200)
	private String organisationTradeName;
	@Column(name = "ORG_INCORPORATION_COUNTRY", length = 100)
	private String organisationCountryOfIncorporation;
	@Column(name = "ORG_REGISTRATION_STATE", length = 100)
	private String organisationStateOfRegistration;
	@Column(name = "ORG_YEARS_IN_BUSINESS")
	private Integer organisationYearsInBusiness;
	@Column(name = "ORG_NUMBER_OF_EMPLOYEES")
	private Integer organisationNumberOfEmployees;
	@Column(name = "ORG_CIN", length = 21)
	private String organisationCin;
	@Column(name = "ORG_LLPIN", length = 20)
	private String organisationLlpin;
	@Column(name = "ORG_TAN_NUMBER", length = 10)
	private String organisationTanNumber;
	@Column(name = "ORG_UDYAM_REGISTRATION_NO", length = 30)
	private String organisationUdyamRegistrationNo;
	@Column(name = "ORG_SUB_INDUSTRY", length = 100)
	private String organisationSubIndustry;
	@Column(name = "ORG_PRODUCTS_SERVICES", length = 500)
	private String organisationProductsServices;
	@Column(name = "ORG_OPERATING_LOCATIONS", length = 500)
	private String organisationOperatingLocations;
	@Column(name = "ORG_BUSINESS_DESCRIPTION", length = 2000)
	private String organisationBusinessDescription;
	@Column(name = "ORG_ANNUAL_REVENUE", precision = 19, scale = 2)
	private BigDecimal organisationAnnualRevenue;
	@Column(name = "ORG_ANNUAL_PROFIT", precision = 19, scale = 2)
	private BigDecimal organisationAnnualProfit;
	@Column(name = "ORG_NET_WORTH", precision = 19, scale = 2)
	private BigDecimal organisationNetWorth;
	@Column(name = "ORG_EXISTING_DEBT", precision = 19, scale = 2)
	private BigDecimal organisationExistingDebt;
	@Column(name = "ORG_PRIMARY_CONTACT_NAME", length = 200)
	private String organisationPrimaryContactName;
	@Column(name = "ORG_PRIMARY_CONTACT_DESIGNATION", length = 100)
	private String organisationPrimaryContactDesignation;
	@Column(name = "ORG_AUTHORISED_SIGNATORY", length = 3)
	private String organisationAuthorisedSignatory;
	@Column(name = "ACCOUNT_BRANCH_NAME", length = 100)
	private String accountBranchName;
	@Column(name = "ACCOUNT_BRANCH_ID", length = 50)
	private String accountBranchId;
	@Column(name = "ACCOUNT_IFSC_CODE", length = 11)
	private String accountIfscCode;
	@Column(name = "ACCOUNT_TYPE", length = 30)
	private String accountType;
	@Column(name = "ACCOUNT_HOLDING_TYPE", length = 30)
	private String accountHoldingType;
	@Column(name = "NOMINEE_NAME", length = 200)
	private String nomineeName;
	@Column(name = "NOMINEE_RELATIONSHIP", length = 50)
	private String nomineeRelationship;
	@Column(name = "ESIGN_STATUS", length = 30)
	private String eSignStatus;
	@Column(name = "LOCATION_VERIFIED", nullable = false)
	private Boolean locationVerified = false;
	@Column(name = "LOCATION_LATITUDE", precision = 10, scale = 7)
	private BigDecimal locationLatitude;
	@Column(name = "LOCATION_LONGITUDE", precision = 10, scale = 7)
	private BigDecimal locationLongitude;
	@Column(name = "LOCATION_CHECKED_AT")
	private LocalDateTime locationCheckedAt;
	@Column(name = "LOCATION_NOTE", length = 1000)
	private String locationNote;
	@Column(nullable = false)
	private String kycStatus;
	private LocalDate kycVerificationDate;
	private String kycVerificationSource;
	@Column(name = "KYC_REFERENCE_NUMBER", length = 100)
	private String kycReferenceNumber;
	private String kycRemarks;
	@Column(nullable = false)
	private LocalDateTime createdAt;
	@Column(nullable = false)
	private String createdBy;
	private LocalDateTime updatedAt;
	private String updatedBy;
	@Version
	private Long version;
	@OneToMany(mappedBy = "customer", cascade = CascadeType.ALL, orphanRemoval = true)
	@OrderBy("activityDate DESC")
	private List<CustomerActivity> activity = new ArrayList<>();
	@OneToMany(mappedBy = "customer", cascade = CascadeType.ALL, orphanRemoval = true)
	@OrderBy("sortOrder ASC")
	private List<CustomerBeneficialOwner> beneficialOwners = new ArrayList<>();
	@OneToMany(mappedBy = "customer", cascade = CascadeType.ALL, orphanRemoval = true)
	@OrderBy("sortOrder ASC")
	private List<CustomerKeyPerson> keyPersons = new ArrayList<>();
	@OneToMany(mappedBy = "customer", cascade = CascadeType.ALL, orphanRemoval = true)
	@OrderBy("uploadedAt DESC")
	private List<CustomerDocument> documents = new ArrayList<>();

	public Customer() { }
	public String getId() { return id; } public void setId(String value) { id = value; }
	public String getType() { return type; } public void setType(String value) { type = value; }
	public String getStatus() { return status; } public void setStatus(String value) { status = value; }
	public String getStatusReason() { return statusReason; } public void setStatusReason(String value) { statusReason = value; }
	public LocalDate getStatusChangedAt() { return statusChangedAt; } public void setStatusChangedAt(LocalDate value) { statusChangedAt = value; }
	public String getStatusChangedBy() { return statusChangedBy; } public void setStatusChangedBy(String value) { statusChangedBy = value; }
	public String getSource() { return source; } public void setSource(String value) { source = value; }
	public String getConsumerAppCustomerId() { return consumerAppCustomerId; } public void setConsumerAppCustomerId(String value) { consumerAppCustomerId = value; }
	public String getRegisteredBranch() { return registeredBranch; } public void setRegisteredBranch(String value) { registeredBranch = value; }
	public String getDisplayName() { return displayName; } public void setDisplayName(String value) { displayName = value; }
	public String getFirstName() { return firstName; } public void setFirstName(String value) { firstName = value; }
	public String getMiddleName() { return middleName; } public void setMiddleName(String value) { middleName = value; }
	public String getLastName() { return lastName; } public void setLastName(String value) { lastName = value; }
	public LocalDate getDob() { return dob; } public void setDob(LocalDate value) { dob = value; }
	public String getGender() { return gender; } public void setGender(String value) { gender = value; }
	public String getPan() { return pan; } public void setPan(String value) { pan = value; }
	public String getAadhaar() { return aadhaar; } public void setAadhaar(String value) { aadhaar = value; }
	public String getMobile() { return mobile; } public void setMobile(String value) { mobile = value; }
	public String getEmail() { return email; } public void setEmail(String value) { email = value; }
	public String getAlternateMobile() { return alternateMobile; } public void setAlternateMobile(String value) { alternateMobile = value; }
	public String getAlternateEmail() { return alternateEmail; } public void setAlternateEmail(String value) { alternateEmail = value; }
	public String getMemberId() { return memberId; } public void setMemberId(String value) { memberId = value; }
	public String getMembershipNumber() { return membershipNumber; } public void setMembershipNumber(String value) { membershipNumber = value; }
	public String getMaritalStatus() { return maritalStatus; } public void setMaritalStatus(String value) { maritalStatus = value; }
	public String getFatherOrSpouseName() { return fatherOrSpouseName; } public void setFatherOrSpouseName(String value) { fatherOrSpouseName = value; }
	public String getNationality() { return nationality; } public void setNationality(String value) { nationality = value; }
	public String getResidentialStatus() { return residentialStatus; } public void setResidentialStatus(String value) { residentialStatus = value; }
	public Integer getNumberOfDependents() { return numberOfDependents; } public void setNumberOfDependents(Integer value) { numberOfDependents = value; }
	public String getAddressType() { return addressType; } public void setAddressType(String value) { addressType = value; }
	public String getAddressLine1() { return addressLine1; } public void setAddressLine1(String value) { addressLine1 = value; }
	public String getAddressLine2() { return addressLine2; } public void setAddressLine2(String value) { addressLine2 = value; }
	public String getCity() { return city; } public void setCity(String value) { city = value; }
	public String getDistrict() { return district; } public void setDistrict(String value) { district = value; }
	public String getState() { return state; } public void setState(String value) { state = value; }
	public String getCountry() { return country; } public void setCountry(String value) { country = value; }
	public String getPincode() { return pincode; } public void setPincode(String value) { pincode = value; }
	public String getPermanentAddressLine1() { return permanentAddressLine1; } public void setPermanentAddressLine1(String value) { permanentAddressLine1 = value; }
	public String getPermanentAddressLine2() { return permanentAddressLine2; } public void setPermanentAddressLine2(String value) { permanentAddressLine2 = value; }
	public String getPermanentCity() { return permanentCity; } public void setPermanentCity(String value) { permanentCity = value; }
	public String getPermanentDistrict() { return permanentDistrict; } public void setPermanentDistrict(String value) { permanentDistrict = value; }
	public String getPermanentState() { return permanentState; } public void setPermanentState(String value) { permanentState = value; }
	public String getPermanentCountry() { return permanentCountry; } public void setPermanentCountry(String value) { permanentCountry = value; }
	public String getPermanentPincode() { return permanentPincode; } public void setPermanentPincode(String value) { permanentPincode = value; }
	public String getEmploymentType() { return employmentType; } public void setEmploymentType(String value) { employmentType = value; }
	public String getEmployerName() { return employerName; } public void setEmployerName(String value) { employerName = value; }
	public String getDesignation() { return designation; } public void setDesignation(String value) { designation = value; }
	public LocalDate getEmploymentStartDate() { return employmentStartDate; } public void setEmploymentStartDate(LocalDate value) { employmentStartDate = value; }
	public String getEmployeeId() { return employeeId; } public void setEmployeeId(String value) { employeeId = value; }
	public String getDepartment() { return department; } public void setDepartment(String value) { department = value; }
	public BigDecimal getExistingEmployerLoans() { return existingEmployerLoans; } public void setExistingEmployerLoans(BigDecimal value) { existingEmployerLoans = value; }
	public String getHasExistingLoans() { return hasExistingLoans; } public void setHasExistingLoans(String value) { hasExistingLoans = value; }
	public BigDecimal getMonthlyNetIncome() { return monthlyNetIncome; } public void setMonthlyNetIncome(BigDecimal value) { monthlyNetIncome = value; }
	public BigDecimal getOtherMonthlyIncome() { return otherMonthlyIncome; } public void setOtherMonthlyIncome(BigDecimal value) { otherMonthlyIncome = value; }
	public BigDecimal getExistingMonthlyObligations() { return existingMonthlyObligations; } public void setExistingMonthlyObligations(BigDecimal value) { existingMonthlyObligations = value; }
	public String getOccupationType() { return occupationType; } public void setOccupationType(String value) { occupationType = value; }
	public String getPracticeName() { return practiceName; } public void setPracticeName(String value) { practiceName = value; }
	public String getNatureOfWork() { return natureOfWork; } public void setNatureOfWork(String value) { natureOfWork = value; }
	public LocalDate getSelfEmployedStartDate() { return selfEmployedStartDate; } public void setSelfEmployedStartDate(LocalDate value) { selfEmployedStartDate = value; }
	public String getProfession() { return profession; } public void setProfession(String value) { profession = value; }
	public String getPracticeOrgName() { return practiceOrgName; } public void setPracticeOrgName(String value) { practiceOrgName = value; }
	public Integer getYearsInProfession() { return yearsInProfession; } public void setYearsInProfession(Integer value) { yearsInProfession = value; }
	public String getAgricultureType() { return agricultureType; } public void setAgricultureType(String value) { agricultureType = value; }
	public String getLandOwnershipType() { return landOwnershipType; } public void setLandOwnershipType(String value) { landOwnershipType = value; }
	public BigDecimal getLandArea() { return landArea; } public void setLandArea(BigDecimal value) { landArea = value; }
	public String getLandAreaUnit() { return landAreaUnit; } public void setLandAreaUnit(String value) { landAreaUnit = value; }
	public Integer getYearsInAgriculture() { return yearsInAgriculture; } public void setYearsInAgriculture(Integer value) { yearsInAgriculture = value; }
	public String getInstitutionName() { return institutionName; } public void setInstitutionName(String value) { institutionName = value; }
	public String getCourseProgram() { return courseProgram; } public void setCourseProgram(String value) { courseProgram = value; }
	public String getExpectedGraduationYear() { return expectedGraduationYear; } public void setExpectedGraduationYear(String value) { expectedGraduationYear = value; }
	public String getPreviousOccupation() { return previousOccupation; } public void setPreviousOccupation(String value) { previousOccupation = value; }
	public String getPreviousEmployer() { return previousEmployer; } public void setPreviousEmployer(String value) { previousEmployer = value; }
	public String getPensionType() { return pensionType; } public void setPensionType(String value) { pensionType = value; }
	public String getOccupationDescription() { return occupationDescription; } public void setOccupationDescription(String value) { occupationDescription = value; }
	public String getSourceOfIncome() { return sourceOfIncome; } public void setSourceOfIncome(String value) { sourceOfIncome = value; }
	public BigDecimal getAnnualIncome() { return annualIncome; } public void setAnnualIncome(BigDecimal value) { annualIncome = value; }
	public String getOrganisationOperationType() { return organisationOperationType; } public void setOrganisationOperationType(String value) { organisationOperationType = value; }
	public String getOrganisationConstitution() { return organisationConstitution; } public void setOrganisationConstitution(String value) { organisationConstitution = value; }
	public String getMcaRegistrationNumber() { return mcaRegistrationNumber; } public void setMcaRegistrationNumber(String value) { mcaRegistrationNumber = value; }
	public String getIndustryType() { return industryType; } public void setIndustryType(String value) { industryType = value; }
	public BigDecimal getAnnualTurnover() { return annualTurnover; } public void setAnnualTurnover(BigDecimal value) { annualTurnover = value; }
	public String getGstin() { return gstin; } public void setGstin(String value) { gstin = value; }
	public String getOrganisationTradeName() { return organisationTradeName; } public void setOrganisationTradeName(String value) { organisationTradeName = value; }
	public String getOrganisationCountryOfIncorporation() { return organisationCountryOfIncorporation; } public void setOrganisationCountryOfIncorporation(String value) { organisationCountryOfIncorporation = value; }
	public String getOrganisationStateOfRegistration() { return organisationStateOfRegistration; } public void setOrganisationStateOfRegistration(String value) { organisationStateOfRegistration = value; }
	public Integer getOrganisationYearsInBusiness() { return organisationYearsInBusiness; } public void setOrganisationYearsInBusiness(Integer value) { organisationYearsInBusiness = value; }
	public Integer getOrganisationNumberOfEmployees() { return organisationNumberOfEmployees; } public void setOrganisationNumberOfEmployees(Integer value) { organisationNumberOfEmployees = value; }
	public String getOrganisationCin() { return organisationCin; } public void setOrganisationCin(String value) { organisationCin = value; }
	public String getOrganisationLlpin() { return organisationLlpin; } public void setOrganisationLlpin(String value) { organisationLlpin = value; }
	public String getOrganisationTanNumber() { return organisationTanNumber; } public void setOrganisationTanNumber(String value) { organisationTanNumber = value; }
	public String getOrganisationUdyamRegistrationNo() { return organisationUdyamRegistrationNo; } public void setOrganisationUdyamRegistrationNo(String value) { organisationUdyamRegistrationNo = value; }
	public String getOrganisationSubIndustry() { return organisationSubIndustry; } public void setOrganisationSubIndustry(String value) { organisationSubIndustry = value; }
	public String getOrganisationProductsServices() { return organisationProductsServices; } public void setOrganisationProductsServices(String value) { organisationProductsServices = value; }
	public String getOrganisationOperatingLocations() { return organisationOperatingLocations; } public void setOrganisationOperatingLocations(String value) { organisationOperatingLocations = value; }
	public String getOrganisationBusinessDescription() { return organisationBusinessDescription; } public void setOrganisationBusinessDescription(String value) { organisationBusinessDescription = value; }
	public BigDecimal getOrganisationAnnualRevenue() { return organisationAnnualRevenue; } public void setOrganisationAnnualRevenue(BigDecimal value) { organisationAnnualRevenue = value; }
	public BigDecimal getOrganisationAnnualProfit() { return organisationAnnualProfit; } public void setOrganisationAnnualProfit(BigDecimal value) { organisationAnnualProfit = value; }
	public BigDecimal getOrganisationNetWorth() { return organisationNetWorth; } public void setOrganisationNetWorth(BigDecimal value) { organisationNetWorth = value; }
	public BigDecimal getOrganisationExistingDebt() { return organisationExistingDebt; } public void setOrganisationExistingDebt(BigDecimal value) { organisationExistingDebt = value; }
	public String getOrganisationPrimaryContactName() { return organisationPrimaryContactName; } public void setOrganisationPrimaryContactName(String value) { organisationPrimaryContactName = value; }
	public String getOrganisationPrimaryContactDesignation() { return organisationPrimaryContactDesignation; } public void setOrganisationPrimaryContactDesignation(String value) { organisationPrimaryContactDesignation = value; }
	public String getOrganisationAuthorisedSignatory() { return organisationAuthorisedSignatory; } public void setOrganisationAuthorisedSignatory(String value) { organisationAuthorisedSignatory = value; }
	public String getAccountBranchName() { return accountBranchName; } public void setAccountBranchName(String value) { accountBranchName = value; }
	public String getAccountBranchId() { return accountBranchId; } public void setAccountBranchId(String value) { accountBranchId = value; }
	public String getAccountIfscCode() { return accountIfscCode; } public void setAccountIfscCode(String value) { accountIfscCode = value; }
	public String getAccountType() { return accountType; } public void setAccountType(String value) { accountType = value; }
	public String getAccountHoldingType() { return accountHoldingType; } public void setAccountHoldingType(String value) { accountHoldingType = value; }
	public String getNomineeName() { return nomineeName; } public void setNomineeName(String value) { nomineeName = value; }
	public String getNomineeRelationship() { return nomineeRelationship; } public void setNomineeRelationship(String value) { nomineeRelationship = value; }
	public String getESignStatus() { return eSignStatus; } public void setESignStatus(String value) { eSignStatus = value; }
	public Boolean getLocationVerified() { return locationVerified; } public void setLocationVerified(Boolean value) { locationVerified = value; }
	public BigDecimal getLocationLatitude() { return locationLatitude; } public void setLocationLatitude(BigDecimal value) { locationLatitude = value; }
	public BigDecimal getLocationLongitude() { return locationLongitude; } public void setLocationLongitude(BigDecimal value) { locationLongitude = value; }
	public LocalDateTime getLocationCheckedAt() { return locationCheckedAt; } public void setLocationCheckedAt(LocalDateTime value) { locationCheckedAt = value; }
	public String getLocationNote() { return locationNote; } public void setLocationNote(String value) { locationNote = value; }
	public String getKycStatus() { return kycStatus; } public void setKycStatus(String value) { kycStatus = value; }
	public LocalDate getKycVerificationDate() { return kycVerificationDate; } public void setKycVerificationDate(LocalDate value) { kycVerificationDate = value; }
	public String getKycVerificationSource() { return kycVerificationSource; } public void setKycVerificationSource(String value) { kycVerificationSource = value; }
	public String getKycReferenceNumber() { return kycReferenceNumber; } public void setKycReferenceNumber(String value) { kycReferenceNumber = value; }
	public String getKycRemarks() { return kycRemarks; } public void setKycRemarks(String value) { kycRemarks = value; }
	public LocalDateTime getCreatedAt() { return createdAt; } public void setCreatedAt(LocalDateTime value) { createdAt = value; }
	public String getCreatedBy() { return createdBy; } public void setCreatedBy(String value) { createdBy = value; }
	public LocalDateTime getUpdatedAt() { return updatedAt; } public void setUpdatedAt(LocalDateTime value) { updatedAt = value; }
	public String getUpdatedBy() { return updatedBy; } public void setUpdatedBy(String value) { updatedBy = value; }
	public Long getVersion() { return version; } public void setVersion(Long value) { version = value; }
	public List<CustomerActivity> getActivity() { return activity; } public void setActivity(List<CustomerActivity> value) { activity = value; }
	public List<CustomerBeneficialOwner> getBeneficialOwners() { return beneficialOwners; }
	public void setBeneficialOwners(List<CustomerBeneficialOwner> value) { beneficialOwners = value; }
	public List<CustomerKeyPerson> getKeyPersons() { return keyPersons; }
	public void setKeyPersons(List<CustomerKeyPerson> value) { keyPersons = value; }
	public List<CustomerDocument> getDocuments() { return documents; }
	public void setDocuments(List<CustomerDocument> value) { documents = value; }
}
