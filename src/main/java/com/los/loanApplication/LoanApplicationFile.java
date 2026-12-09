package com.los.loanApplication;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import java.time.LocalDateTime;

@Entity @Table(name="LOS_LOAN_APPLICATION_FILE") @Getter @Setter
public class LoanApplicationFile {
    @Id @Column(name="FILE_ID",length=40) private String id;
    @Column(name="APPLICATION_ID",nullable=false,length=40) private String applicationId;
    @Column(name="DOCUMENT_MASTER_ID",length=40) private String documentMasterId;
    @Column(name="DOCUMENT_TYPE",nullable=false,length=200) private String documentType;
    @Column(name="PERSON_REFERENCE",length=80) private String personReference;
    @Column(name="ORIGINAL_FILE_NAME",nullable=false,length=255) private String originalFileName;
    @Column(name="CONTENT_TYPE",nullable=false,length=100) private String contentType;
    @Column(name="FILE_SIZE",nullable=false) private Long fileSize;
    @Column(name="STORAGE_OBJECT_NAME",nullable=false,length=200) private String storageObjectName;
    @Column(name="STORAGE_VERSION",length=100) private String storageVersion;
    @Column(name="UPLOADED_AT",nullable=false) private LocalDateTime uploadedAt;
    @Column(name="UPLOADED_BY",nullable=false,length=100) private String uploadedBy;
}
