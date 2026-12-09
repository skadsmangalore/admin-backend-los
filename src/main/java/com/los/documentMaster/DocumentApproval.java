package com.los.documentMaster;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import java.time.LocalDateTime;

@Entity @Table(name="LOS_DOCUMENT_APPROVAL") @Getter @Setter
public class DocumentApproval {
    @Id @Column(name="REQUEST_ID",length=36) private String id;
    @Column(name="DOCUMENT_MASTER_ID",length=40) private String documentId;
    @Column(name="ACTION_TYPE",nullable=false,length=20) private String action;
    @Column(name="REQUEST_STATUS",nullable=false,length=20) private String status;
    @Lob @Column(name="PROPOSED_JSON",nullable=false) private String proposedJson;
    @Lob @Column(name="BEFORE_JSON") private String beforeJson;
    @Column(name="MAKER_ID",nullable=false,length=100) private String makerId;
    @Column(name="SUBMITTED_AT",nullable=false) private LocalDateTime submittedAt;
    @Column(name="CHECKER_ID",length=100) private String checkerId;
    @Column(name="DECIDED_AT") private LocalDateTime decidedAt;
    @Column(name="REJECTION_REASON",length=1000) private String rejectionReason;
}
