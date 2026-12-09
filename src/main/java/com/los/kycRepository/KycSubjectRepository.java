package com.los.kycRepository;

import com.los.kycEntity.KycSubject;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface KycSubjectRepository extends JpaRepository<KycSubject, String> {
	List<KycSubject> findByKycCase_IdOrderByCreatedAtAsc(String caseId);
	Optional<KycSubject> findByIdAndKycCase_Id(String subjectId, String caseId);
}
