package com.los.underwriting;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface UnderwritingAssessmentRepository extends JpaRepository<UnderwritingAssessment, String> {
    Optional<UnderwritingAssessment> findTopByApplicationIdOrderByCreatedAtDescIdDesc(String applicationId);
}
