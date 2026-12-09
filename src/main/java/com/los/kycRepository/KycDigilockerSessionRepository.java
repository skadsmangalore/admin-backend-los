package com.los.kycRepository;

import com.los.kycEntity.KycDigilockerSession;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface KycDigilockerSessionRepository extends JpaRepository<KycDigilockerSession, String> {
    Optional<KycDigilockerSession> findFirstByKycCase_IdAndSubject_IdOrderByCreatedAtDesc(String caseId, String subjectId);
    boolean existsByKycCase_IdAndSubject_IdAndStatus(String caseId, String subjectId, String status);
}
