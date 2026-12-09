package com.los.loanApplication;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity @Table(name="LOS_LOAN_APPLICATION_CONFIG") @Getter @Setter
public class LoanApplication {
    @Id @Column(name="APPLICATION_ID",length=40) private String id;
    @Column(name="CUSTOMER_ID",nullable=false,length=30) private String customerId;
    @Column(name="CUSTOMER_NAME",nullable=false,length=300) private String customerName;
    @Column(name="PRODUCT_ID",length=40) private String productId;
    @Column(name="PRODUCT_NAME",length=200) private String product;
    @Column(name="BRANCH_ID",length=50) private String branch;
    @Column(name="AMOUNT",precision=19,scale=2) private BigDecimal amount;
    @Column(name="STATUS",nullable=false,length=20) private String status;
    @Lob @Column(name="CONFIG_JSON",nullable=false) private String configJson;
    @Column(name="CREATED_AT",nullable=false) private LocalDateTime createdAt;
    @Column(name="UPDATED_AT",nullable=false) private LocalDateTime updatedAt;
    @Column(name="CREATED_BY",nullable=false,length=100) private String createdBy;
    @Column(name="UPDATED_BY",nullable=false,length=100) private String updatedBy;
    @Version @Column(name="VERSION",nullable=false) private Long version;
}
