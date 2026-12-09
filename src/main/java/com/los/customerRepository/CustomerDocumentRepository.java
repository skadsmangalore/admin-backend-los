package com.los.customerRepository;

import com.los.customerEntity.CustomerDocument;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.List;
import java.util.Optional;

public interface CustomerDocumentRepository extends JpaRepository<CustomerDocument, String>, JpaSpecificationExecutor<CustomerDocument> {

	boolean existsByReference(String reference);

	List<CustomerDocument> findByCustomer_IdOrderByUploadedAtDesc(String customerId);

	List<CustomerDocument> findAllByOrderByUploadedAtDesc();

	Optional<CustomerDocument> findByIdAndCustomer_Id(String documentId, String customerId);

	List<CustomerDocument> findByCustomer_IdAndKycCaseIsNullOrderByUploadedAtDesc(String customerId);

	List<CustomerDocument> findByKycCase_IdAndKycSubject_IdOrderByUploadedAtDesc(
			String caseId,
			String subjectId
	);

	Optional<CustomerDocument> findByIdAndKycCase_IdAndKycSubject_Id(
			String documentId,
			String caseId,
			String subjectId
	);

	boolean existsByKycCase_IdAndKycSubject_IdAndTypeAndStatusIgnoreCase(
			String caseId,
			String subjectId,
			String type,
			String status
	);
}
