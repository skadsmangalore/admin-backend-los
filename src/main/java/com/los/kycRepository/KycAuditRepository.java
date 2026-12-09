package com.los.kycRepository;

import com.los.kycEntity.KycAudit;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface KycAuditRepository extends JpaRepository<KycAudit, String> {
	List<KycAudit> findByKycCase_IdOrderByEventAtAsc(String caseId);
}
