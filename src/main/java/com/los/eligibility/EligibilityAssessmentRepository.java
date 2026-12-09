package com.los.eligibility;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface EligibilityAssessmentRepository extends JpaRepository<EligibilityAssessment, String> {
    Optional<EligibilityAssessment> findTopByApplicationIdOrderByCreatedAtDescIdDesc(String applicationId);
}
