package com.los.kycEntity;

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

@Entity
@Table(name = "LOS_KYC_DIGILOCKER_SESSION")
@Getter
@Setter
@NoArgsConstructor
public class KycDigilockerSession {
    @Id
    @Column(name = "SESSION_ID", length = 40)
    private String id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "KYC_CASE_ID", nullable = false)
    private KycCase kycCase;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "SUBJECT_ID", nullable = false)
    private KycSubject subject;

    @Column(name = "PROVIDER_SESSION_ID", nullable = false, unique = true, length = 100)
    private String providerSessionId;

    @Column(name = "STATUS", nullable = false, length = 30)
    private String status;

    @Column(name = "AADHAAR_LAST4", length = 4)
    private String aadhaarLast4;

    @Column(name = "ISSUER_ID", length = 40)
    private String issuerId;

    @Column(name = "DOCUMENT_SHA256", length = 64)
    private String documentSha256;

    @Column(name = "CREATED_AT", nullable = false)
    private LocalDateTime createdAt;

    @Column(name = "UPDATED_AT")
    private LocalDateTime updatedAt;

    @Column(name = "VERIFIED_AT")
    private LocalDateTime verifiedAt;

    @Column(name = "CREATED_BY", nullable = false, length = 100)
    private String createdBy;

    @Version
    @Column(name = "VERSION", nullable = false)
    private Long version;
}
