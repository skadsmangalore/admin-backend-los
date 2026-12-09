package com.los.kycRepository;

import com.los.kycEntity.KycDocumentRule;
import com.los.kycEntity.KycSubjectType;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;

public interface KycDocumentRuleRepository extends JpaRepository<KycDocumentRule, String> {
	List<KycDocumentRule> findByCustomerTypeAndSubjectTypeAndMandatoryTrueAndActiveTrueAndEffectiveFromLessThanEqual(
			String customerType,
			KycSubjectType subjectType,
			LocalDate effectiveDate
	);
}
