package com.los.loanApplication;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

@Entity
@Table(name = "LOS_LOAN_APPROVAL_DECISION")
@Getter
@Setter
public class LoanApprovalDecision {
    @Id
    @Column(name = "DECISION_ID", length = 40)
    private String id;

    @Column(name = "APPLICATION_ID", nullable = false, length = 40)
    private String applicationId;

    @Column(name = "ACTION", nullable = false, length = 20)
    private String action;

    @Column(name = "PREVIOUS_STATUS", nullable = false, length = 20)
    private String previousStatus;

    @Column(name = "RESULTING_STATUS", nullable = false, length = 20)
    private String resultingStatus;

    @Column(name = "REASON", length = 2000)
    private String reason;

    @Column(name = "ACTOR_ID", nullable = false, length = 100)
    private String actorId;

    @Column(name = "ACTOR_EMAIL", length = 254)
    private String actorEmail;

    @Column(name = "ACTOR_ROLE", nullable = false, length = 40)
    private String actorRole;

    @Column(name = "CREATED_AT", nullable = false)
    private LocalDateTime createdAt;
}
