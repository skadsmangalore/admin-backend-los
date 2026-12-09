package com.los.loanApplication;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface LoanApprovalDecisionRepository extends JpaRepository<LoanApprovalDecision, String> {
    List<LoanApprovalDecision> findByApplicationIdOrderByCreatedAtAscIdAsc(String applicationId);
}
