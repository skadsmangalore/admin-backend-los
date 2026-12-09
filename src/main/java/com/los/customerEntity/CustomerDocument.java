package com.los.customerEntity;

import com.los.kycEntity.KycCase;
import com.los.kycEntity.KycSubject;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.time.LocalDateTime;

@Entity
@Table(name = "LOS_CUSTOMER_DOCUMENT")
public class CustomerDocument {

	@Id
	@Column(name = "DOCUMENT_ID", length = 50)
	private String id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "CUSTOMER_ID", nullable = false)
	private Customer customer;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "KYC_CASE_ID")
	private KycCase kycCase;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "SUBJECT_ID")
	private KycSubject kycSubject;

	@Column(name = "SUBJECT_TYPE", nullable = false, length = 30)
	private String subjectType = "CUSTOMER";

	@Column(name = "DOC_TYPE", nullable = false, length = 100)
	private String type;

	@Column(name = "ORIGINAL_FILE_NAME", nullable = false, length = 255)
	private String originalFileName;

	@Column(name = "CONTENT_TYPE", nullable = false, length = 100)
	private String contentType;

	@Column(name = "FILE_SIZE", nullable = false)
	private Long fileSize;

	@Column(name = "REFERENCE", length = 200)
	private String reference;

	@Column(name = "STATUS", nullable = false, length = 30)
	private String status;

	@Column(name = "UPLOADED_AT", nullable = false)
	private LocalDateTime uploadedAt;

	@Column(name = "UPLOADED_BY", nullable = false, length = 100)
	private String uploadedBy;

	@Column(name = "VERIFIED_AT")
	private LocalDateTime verifiedAt;

	@Column(name = "VERIFIED_BY", length = 100)
	private String verifiedBy;

	@Column(name = "REMARKS", length = 1000)
	private String remarks;

	@Column(name = "DMS_DOCUMENT_ID", nullable = false, unique = true, length = 200)
	private String storageObjectName;

	@Column(name = "DMS_DOCUMENT_VERSION", length = 100)
	private String storageVersion;

	@Version
	@Column(name = "REVIEW_VERSION", nullable = false)
	private Long reviewVersion;

	@Column(name = "REJECTION_CODE", length = 50)
	private String rejectionCode;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "SUPERSEDED_BY_DOCUMENT_ID")
	private CustomerDocument supersededBy;

	public CustomerDocument() {
	}

	public String getId() {
		return id;
	}

	public void setId(String id) {
		this.id = id;
	}

	public Customer getCustomer() {
		return customer;
	}

	public void setCustomer(Customer customer) {
		this.customer = customer;
	}

	public KycCase getKycCase() {
		return kycCase;
	}

	public void setKycCase(KycCase kycCase) {
		this.kycCase = kycCase;
	}

	public KycSubject getKycSubject() {
		return kycSubject;
	}

	public void setKycSubject(KycSubject kycSubject) {
		this.kycSubject = kycSubject;
	}

	public String getSubjectType() {
		return subjectType;
	}

	public void setSubjectType(String subjectType) {
		this.subjectType = subjectType;
	}

	public String getType() {
		return type;
	}

	public void setType(String type) {
		this.type = type;
	}

	public String getOriginalFileName() {
		return originalFileName;
	}

	public void setOriginalFileName(String originalFileName) {
		this.originalFileName = originalFileName;
	}

	public String getContentType() {
		return contentType;
	}

	public void setContentType(String contentType) {
		this.contentType = contentType;
	}

	public Long getFileSize() {
		return fileSize;
	}

	public void setFileSize(Long fileSize) {
		this.fileSize = fileSize;
	}

	public String getReference() {
		return reference;
	}

	public void setReference(String reference) {
		this.reference = reference;
	}

	public String getStatus() {
		return status;
	}

	public void setStatus(String status) {
		this.status = status;
	}

	public LocalDateTime getUploadedAt() {
		return uploadedAt;
	}

	public void setUploadedAt(LocalDateTime uploadedAt) {
		this.uploadedAt = uploadedAt;
	}

	public String getUploadedBy() {
		return uploadedBy;
	}

	public void setUploadedBy(String uploadedBy) {
		this.uploadedBy = uploadedBy;
	}

	public LocalDateTime getVerifiedAt() {
		return verifiedAt;
	}

	public void setVerifiedAt(LocalDateTime verifiedAt) {
		this.verifiedAt = verifiedAt;
	}

	public String getVerifiedBy() {
		return verifiedBy;
	}

	public void setVerifiedBy(String verifiedBy) {
		this.verifiedBy = verifiedBy;
	}

	public String getRemarks() {
		return remarks;
	}

	public void setRemarks(String remarks) {
		this.remarks = remarks;
	}

	public String getStorageObjectName() {
		return storageObjectName;
	}

	public void setStorageObjectName(String storageObjectName) {
		this.storageObjectName = storageObjectName;
	}

	public String getStorageVersion() {
		return storageVersion;
	}

	public void setStorageVersion(String storageVersion) {
		this.storageVersion = storageVersion;
	}

	public Long getReviewVersion() {
		return reviewVersion;
	}

	public void setReviewVersion(Long reviewVersion) {
		this.reviewVersion = reviewVersion;
	}

	public String getRejectionCode() {
		return rejectionCode;
	}

	public void setRejectionCode(String rejectionCode) {
		this.rejectionCode = rejectionCode;
	}

	public CustomerDocument getSupersededBy() {
		return supersededBy;
	}

	public void setSupersededBy(CustomerDocument supersededBy) {
		this.supersededBy = supersededBy;
	}
}
