package com.los.kycRepository;

import com.los.kycEntity.KycCase;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.List;

public interface KycCaseRepository extends JpaRepository<KycCase, String> {
	@Query("select k.customer.id from KycCase k where k.id = :caseId")
	Optional<String> findCustomerIdByCaseId(@Param("caseId") String caseId);
	Optional<KycCase> findFirstByCustomer_IdAndActiveTrueOrderByCreatedAtDesc(String customerId);
	Optional<KycCase> findFirstByCustomer_IdOrderByCreatedAtDesc(String customerId);
	List<KycCase> findByCustomer_IdOrderByCreatedAtAsc(String customerId);
}
