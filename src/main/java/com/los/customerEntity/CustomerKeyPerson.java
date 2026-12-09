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
@Table(name = "LOS_CUSTOMER_KEY_PERSON")
public class CustomerKeyPerson {
    @Id @Column(name = "PERSON_ID", length = 60)
    private String personId;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "CUSTOMER_ID", nullable = false)
    private Customer customer;
    @Column(name = "EXISTING_CUSTOMER_ID", length = 30)
    private String existingCustomerId;
    @Column(name = "SORT_ORDER", nullable = false)
    private Integer sortOrder;
    @Column(name = "PERSON_NAME", nullable = false, length = 200)
    private String name;
    @Column(name = "PERSON_ROLE", nullable = false, length = 100)
    private String role;
    @Column(name = "DESIGNATION", length = 100)
    private String designation;
    @Column(name = "PAN", length = 10)
    private String pan;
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
    @Column(name = "MOBILE", length = 10)
    private String mobile;
    @Column(name = "EMAIL", length = 254)
    private String email;
    @Column(name = "DIN", length = 30)
    private String din;
    @Column(name = "OWNERSHIP_PERCENTAGE", precision = 5, scale = 2)
    private BigDecimal ownershipPercentage;
    @Column(name = "DATE_OF_APPOINTMENT")
    private LocalDate dateOfAppointment;
    @Column(name = "KYC_STATUS", nullable = false, length = 30)
    private String kycStatus = "PENDING";

    public String getPersonId() { return personId; }
    public void setPersonId(String value) { personId = value; }
    public Customer getCustomer() { return customer; }
    public void setCustomer(Customer value) { customer = value; }
    public String getExistingCustomerId() { return existingCustomerId; }
    public void setExistingCustomerId(String value) { existingCustomerId = value; }
    public Integer getSortOrder() { return sortOrder; }
    public void setSortOrder(Integer value) { sortOrder = value; }
    public String getName() { return name; }
    public void setName(String value) { name = value; }
    public String getRole() { return role; }
    public void setRole(String value) { role = value; }
    public String getDesignation() { return designation; }
    public void setDesignation(String value) { designation = value; }
    public String getPan() { return pan; }
    public void setPan(String value) { pan = value; }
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
    public String getDin() { return din; }
    public void setDin(String value) { din = value; }
    public BigDecimal getOwnershipPercentage() { return ownershipPercentage; }
    public void setOwnershipPercentage(BigDecimal value) { ownershipPercentage = value; }
    public LocalDate getDateOfAppointment() { return dateOfAppointment; }
    public void setDateOfAppointment(LocalDate value) { dateOfAppointment = value; }
    public String getKycStatus() { return kycStatus; }
    public void setKycStatus(String value) { kycStatus = value; }
}
