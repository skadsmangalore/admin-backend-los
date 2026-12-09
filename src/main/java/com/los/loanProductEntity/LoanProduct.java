package com.los.loanProductEntity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Lob;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

@Entity
@Table(name = "LOS_LOAN_PRODUCT_CONFIG")
@Getter
@Setter
@NoArgsConstructor
public class LoanProduct {
    @Id
    @Column(name = "PRODUCT_ID", length = 40)
    private String id;

    @Column(name = "PRODUCT_CODE", nullable = false, unique = true, length = 50)
    private String productCode;

    @Column(name = "PRODUCT_NAME", nullable = false, length = 200)
    private String productName;

    @Column(name = "CATEGORY_GROUP", nullable = false, length = 80)
    private String categoryGroup;

    @Column(name = "CATEGORY", nullable = false, length = 80)
    private String category;

    @Column(name = "STATUS", nullable = false, length = 20)
    private String status;

    @Lob
    @Column(name = "CONFIG_JSON", nullable = false)
    private String configJson;

    @Column(name = "CREATED_BY", nullable = false, length = 100)
    private String createdBy;

    @Column(name = "CREATED_AT", nullable = false)
    private LocalDateTime createdAt;

    @Column(name = "UPDATED_BY", length = 100)
    private String updatedBy;

    @Column(name = "UPDATED_AT")
    private LocalDateTime updatedAt;

    @Column(name = "CHECKED_BY", length = 100)
    private String checkedBy;

    @Column(name = "APPROVED_AT")
    private LocalDateTime approvedAt;

    @Column(name = "REJECTED_AT")
    private LocalDateTime rejectedAt;

    @Column(name = "REJECTION_REMARKS", length = 500)
    private String rejectionRemarks;

    @Version
    @Column(name = "VERSION", nullable = false)
    private Long version;
}
