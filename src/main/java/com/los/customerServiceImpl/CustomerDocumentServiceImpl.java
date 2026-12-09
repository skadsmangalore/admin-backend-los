package com.los.customerServiceImpl;

import com.los.customerEntity.Customer;
import com.los.customerEntity.CustomerActivity;
import com.los.customerEntity.CustomerDocument;
import com.los.customerException.CustomerDocumentFileTooLargeException;
import com.los.customerException.CustomerDocumentNotFoundException;
import com.los.customerException.CustomerNotFoundException;
import com.los.customerException.DocumentStorageException;
import com.los.customerRepository.CustomerDocumentRepository;
import com.los.customerRepository.CustomerRepository;
import com.los.customerRequest.CustomerDocumentReviewRequest;
import com.los.customerResponse.CustomerDocumentResponse;
import com.los.customerService.CustomerDocumentService;
import com.los.documentStorage.DocumentStorageService;
import com.los.documentMaster.DocumentMasterService;
import com.fasterxml.jackson.databind.JsonNode;
import com.los.kycEntity.KycCaseStatus;
import com.los.kycEntity.KycSubject;
import com.los.kycEntity.KycSubjectType;
import com.los.kycException.KycWorkflowException;
import com.los.kycRepository.KycCaseRepository;
import com.los.kycRepository.KycSubjectRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

@Service
@Transactional
public class CustomerDocumentServiceImpl implements CustomerDocumentService {

	private static final long MAX_FILE_SIZE = 5L * 1024 * 1024;

	private final CustomerRepository customerRepository;
	private final CustomerDocumentRepository documentRepository;
	private final DocumentStorageService storageService;
	private final KycCaseRepository caseRepository;
	private final KycSubjectRepository subjectRepository;
	private final DocumentMasterService documentMaster;
	private final String objectPrefix;

	public CustomerDocumentServiceImpl(
			CustomerRepository customerRepository,
			CustomerDocumentRepository documentRepository,
			DocumentStorageService storageService,
			KycCaseRepository caseRepository,
			KycSubjectRepository subjectRepository,
			DocumentMasterService documentMaster,
			@Value("${gcp.storage.prefix:customers}") String objectPrefix) {
		this.customerRepository = customerRepository;
		this.documentRepository = documentRepository;
		this.storageService = storageService;
		this.caseRepository = caseRepository;
		this.subjectRepository = subjectRepository;
		this.documentMaster = documentMaster;
		this.objectPrefix = normalizePrefix(objectPrefix);
	}

	@Override
	public CustomerDocumentResponse upload(
			String customerId,
			String type,
			String reference,
			MultipartFile file,
			String actor) {
		String normalizedType = requiredText(type, "document type", 100);
		String normalizedReference = optionalText(reference, "reference", 200);
		boolean masterUpload=normalizedReference!=null && normalizedReference.startsWith("DOCUMENT_MASTER:");
		Customer customer = customerRepository.findByIdForDocumentUpdate(customerId)
				.orElseThrow(()->new CustomerNotFoundException(customerId));
		JsonNode masterRequirement=null;
		if(masterUpload) {
			if(!"Additional Document".equals(normalizedType))throw new IllegalArgumentException("Select an additional customer document type");
			String masterId=normalizedReference.substring("DOCUMENT_MASTER:".length());
			if(masterId.isBlank() || masterId.length()>40)throw new IllegalArgumentException("Invalid document master reference");
			masterRequirement=documentMaster.customerRequirementForUpload(masterId,customer.getType(),customer.getOrganisationConstitution());
		}
		if (normalizedReference != null && normalizedReference.startsWith("KEY_PERSON:")) {
			String personId = normalizedReference.substring("KEY_PERSON:".length());
			if (!"Organisation".equals(customer.getType()) || customer.getKeyPersons().stream()
					.noneMatch(person -> personId.equals(person.getPersonId()))) {
				throw new IllegalArgumentException("The key person does not belong to this organisation");
			}
		}
		ValidatedFile validatedFile = validateFile(file);
		var existingDocuments = documentRepository.findByCustomer_IdOrderByUploadedAtDesc(customerId);
		for (CustomerDocument existing : existingDocuments) {
			if (belongsToCurrentCustomer(existing, customer)
					&& com.los.documentStorage.DuplicateDocumentCheck.sameCustomerScope(normalizedType, normalizedReference, existing.getType(), existing.getReference())
					&& com.los.documentStorage.DuplicateDocumentCheck.matchesStored(storageService, existing.getStorageObjectName(), existing.getStorageVersion(), existing.getFileSize(), validatedFile.content()))
				throw new IllegalArgumentException(com.los.documentStorage.DuplicateDocumentCheck.MESSAGE);
		}
		if(masterRequirement!=null) {
			int maximum=masterRequirement.path("policyVersion").asInt()==2
				? (masterRequirement.path("maximumDocuments").isNull()?1:masterRequirement.path("maximumDocuments").asInt(1))
				: (masterRequirement.path("multipleFilesAllowed").asBoolean()?20:1);
			long existing=existingDocuments.stream().filter(doc->normalizedReference.equals(doc.getReference()) && !"Rejected".equalsIgnoreCase(doc.getStatus())).count();
			if(existing>=maximum)throw new IllegalArgumentException("Maximum number of documents already uploaded for this customer.");
			String fileName=validatedFile.originalFileName();
			String extension=fileName.substring(fileName.lastIndexOf('.')+1).toUpperCase(Locale.ROOT);
			boolean allowed=false; for(JsonNode value:masterRequirement.path("allowedFileTypes"))if(extension.equals(value.asText()))allowed=true;
			if(!allowed || validatedFile.content().length>masterRequirement.path("maxFileSizeMb").asDouble(5)*1024*1024)
				throw new IllegalArgumentException("The file does not match this document's format or size limit.");
		}
		KycSubject mainSubject = findActiveMainSubject(customer, normalizedType, normalizedReference);
		if ("LIVE_PHOTO".equalsIgnoreCase(normalizedType)
				&& !"image/jpeg".equals(validatedFile.contentType())
				&& !"image/png".equals(validatedFile.contentType())) {
			throw new IllegalArgumentException("A live photo must be a genuine JPG or PNG image");
		}
		String documentId = "DOC-" + UUID.randomUUID();
		String objectName = objectName(
				customer.getId(),
				documentId,
				validatedFile.originalFileName()
		);

		DocumentStorageService.StoredObject storedObject = storageService.upload(
				objectName,
				validatedFile.content(),
				validatedFile.contentType()
		);

		CustomerDocument document = new CustomerDocument();
		document.setId(documentId);
		document.setCustomer(customer);
		document.setType(normalizedType);
		document.setOriginalFileName(validatedFile.originalFileName());
		document.setContentType(validatedFile.contentType());
		document.setFileSize((long) validatedFile.content().length);
		document.setReference(normalizedReference);
		document.setStatus("Pending");
		document.setUploadedAt(LocalDateTime.now());
		document.setUploadedBy(normalizeActor(actor));
		document.setStorageObjectName(storedObject.objectName());
		document.setStorageVersion(storedObject.version());
		if (mainSubject != null) {
			document.setKycCase(mainSubject.getKycCase());
			document.setKycSubject(mainSubject);
			document.setSubjectType(mainSubject.getSubjectType().name());
		}

		try {
			CustomerDocument saved = documentRepository.saveAndFlush(document);
			customer.getDocuments().add(saved);
			addActivity(
					customer,
					"Customer document uploaded: " + normalizedType,
					actor
			);
			customerRepository.save(customer);
			return CustomerDocumentResponse.from(saved);
		} catch (RuntimeException databaseException) {
			try {
				storageService.delete(storedObject.objectName(), storedObject.version());
			} catch (RuntimeException cleanupException) {
				databaseException.addSuppressed(cleanupException);
			}
			throw databaseException;
		}
	}

	@Override
	@Transactional(readOnly = true)
	public List<CustomerDocumentResponse> list(String customerId) {
		Customer customer = findCustomer(customerId);
		return documentRepository.findByCustomer_IdOrderByUploadedAtDesc(customerId).stream()
				.filter(document -> belongsToCurrentCustomer(document, customer))
				.map(CustomerDocumentResponse::from)
				.toList();
	}

	@Override
	@Transactional(readOnly = true)
	public List<CustomerDocumentResponse> listAll() {
		return documentRepository.findAllByOrderByUploadedAtDesc().stream()
				.map(CustomerDocumentResponse::from)
				.toList();
	}

	@Override
	@Transactional(readOnly = true)
	public CustomerDocumentResponse get(String customerId, String documentId) {
		return CustomerDocumentResponse.from(findDocument(customerId, documentId));
	}

	@Override
	@Transactional(readOnly = true)
	public CustomerDocumentContent download(String customerId, String documentId) {
		CustomerDocument document = findDocument(customerId, documentId);
		DocumentStorageService.StoredContent storedContent = storageService.download(
				document.getStorageObjectName(),
				document.getStorageVersion()
		);
		String contentType = storedContent.contentType() == null || storedContent.contentType().isBlank()
				? document.getContentType()
				: storedContent.contentType();
		return new CustomerDocumentContent(
				storedContent.content(),
				contentType,
				document.getOriginalFileName()
		);
	}

	@Override
	public CustomerDocumentResponse review(
			String customerId,
			String documentId,
			CustomerDocumentReviewRequest request,
			String actor) {
		CustomerDocument document = findDocument(customerId, documentId);
		ensureKycDocumentEditable(document);
		String status = request.status().trim();
		String remarks = optionalText(request.remarks(), "remarks", 1000);
		if ("Rejected".equals(status) && remarks == null) {
			throw new IllegalArgumentException("remarks are required when rejecting a document");
		}

		document.setStatus(status);
		document.setRemarks(remarks);
		if ("Verified".equals(status)) {
			document.setVerifiedAt(LocalDateTime.now());
			document.setVerifiedBy(normalizeActor(actor));
		} else {
			document.setVerifiedAt(null);
			document.setVerifiedBy(null);
		}

		CustomerDocument saved = documentRepository.save(document);
		Customer customer = document.getCustomer();
		addActivity(customer, "Customer document " + document.getType() + " marked " + status, actor);
		customerRepository.save(customer);
		return CustomerDocumentResponse.from(saved);
	}

	@Override
	public void delete(String customerId, String documentId, String actor) {
		customerRepository.findByIdForDocumentUpdate(customerId).orElseThrow(()->new CustomerNotFoundException(customerId));
		CustomerDocument document = findDocument(customerId, documentId);
		ensureKycDocumentEditable(document);
		storageService.delete(document.getStorageObjectName(), document.getStorageVersion());
		documentRepository.delete(document);
		Customer customer = document.getCustomer();
		customer.getDocuments().remove(document);
		addActivity(customer, "Customer document deleted: " + document.getType(), actor);
		customerRepository.save(customer);
	}

	private KycSubject findActiveMainSubject(Customer customer, String documentType, String reference) {
		if ("LIVE_PHOTO".equalsIgnoreCase(documentType)) {
			return null;
		}
		String customerId = customer.getId();
		return caseRepository.findFirstByCustomer_IdAndActiveTrueOrderByCreatedAtDesc(customerId)
				.filter(kycCase -> kycCase.getStatus() == KycCaseStatus.PENDING
						|| kycCase.getStatus() == KycCaseStatus.IN_REVIEW)
				.map(kycCase -> {
					String expectedCustomerType = "Organisation".equalsIgnoreCase(customer.getType())
							? "ORGANISATION" : "INDIVIDUAL";
					if (!expectedCustomerType.equals(kycCase.getCustomerType())
							|| (customer.getCreatedAt() != null && kycCase.getCreatedAt() != null
								&& kycCase.getCreatedAt().isBefore(customer.getCreatedAt()))) {
						throw new KycWorkflowException("The active KYC case belongs to an earlier customer record");
					}
					boolean keyPersonDocument = reference != null && reference.startsWith("KEY_PERSON:");
					KycSubjectType expectedType = keyPersonDocument ? KycSubjectType.KEY_PERSON
							: "ORGANISATION".equals(kycCase.getCustomerType())
							? KycSubjectType.ORGANISATION : KycSubjectType.CUSTOMER;
					String sourceEntityId = keyPersonDocument ? reference.substring("KEY_PERSON:".length()) : customerId;
					return subjectRepository.findByKycCase_IdOrderByCreatedAtAsc(kycCase.getId())
							.stream()
							.filter(subject -> subject.getSubjectType() == expectedType
									&& sourceEntityId.equals(subject.getSourceEntityId()))
							.findFirst()
							.orElseThrow(() -> new KycWorkflowException(
									"The active KYC case has no matching verification subject"));
				})
				.orElse(null);
	}

	private Customer findCustomer(String customerId) {
		return customerRepository.findById(customerId)
				.orElseThrow(() -> new CustomerNotFoundException(customerId));
	}

	private CustomerDocument findDocument(String customerId, String documentId) {
		return documentRepository.findByIdAndCustomer_Id(documentId, customerId)
				.filter(document -> belongsToCurrentCustomer(document, document.getCustomer()))
				.orElseThrow(() -> new CustomerDocumentNotFoundException(documentId));
	}

	private boolean belongsToCurrentCustomer(CustomerDocument document, Customer customer) {
		return customer.getCreatedAt() == null || document.getUploadedAt() == null
				|| !document.getUploadedAt().isBefore(customer.getCreatedAt());
	}

	private void ensureKycDocumentEditable(CustomerDocument document) {
		if (document.getKycCase() != null
				&& (!Boolean.TRUE.equals(document.getKycCase().getActive())
						|| (document.getKycCase().getStatus() != KycCaseStatus.PENDING
								&& document.getKycCase().getStatus() != KycCaseStatus.IN_REVIEW))) {
			throw new KycWorkflowException("Documents can only be changed in a pending or in-review KYC case");
		}
	}

	private ValidatedFile validateFile(MultipartFile file) {
		if (file == null || file.isEmpty()) {
			throw new IllegalArgumentException("A customer document file is required");
		}
		if (file.getSize() > MAX_FILE_SIZE) {
			throw new CustomerDocumentFileTooLargeException();
		}

		String filename = cleanFilename(file.getOriginalFilename());
		byte[] content;
		try {
			content = file.getBytes();
		} catch (IOException exception) {
			throw new DocumentStorageException("The customer document could not be read", exception);
		}
		String contentType = detectContentType(filename, content);
		com.los.documentStorage.DocumentReadabilityValidator.validate(content, contentType);
		return new ValidatedFile(filename, contentType, content);
	}

	private String detectContentType(String filename, byte[] content) {
		String lowerFilename = filename.toLowerCase(Locale.ROOT);
		if (startsWith(content, new int[]{0x25, 0x50, 0x44, 0x46, 0x2D})
				&& lowerFilename.endsWith(".pdf")) {
			return "application/pdf";
		}
		if (startsWith(content, new int[]{0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A})
				&& lowerFilename.endsWith(".png")) {
			return "image/png";
		}
		if (startsWith(content, new int[]{0xFF, 0xD8, 0xFF})
				&& (lowerFilename.endsWith(".jpg") || lowerFilename.endsWith(".jpeg"))) {
			return "image/jpeg";
		}
		if (isWebp(content) && lowerFilename.endsWith(".webp")) {
			return "image/webp";
		}
		throw new IllegalArgumentException("Only genuine PDF, JPG, PNG and WebP documents are supported");
	}

	private boolean isWebp(byte[] content) {
		return content.length >= 12
				&& startsWith(content, new int[]{0x52, 0x49, 0x46, 0x46})
				&& content[8] == 'W' && content[9] == 'E' && content[10] == 'B' && content[11] == 'P';
	}

	private boolean startsWith(byte[] content, int[] signature) {
		if (content.length < signature.length) {
			return false;
		}
		for (int index = 0; index < signature.length; index++) {
			if ((content[index] & 0xFF) != signature[index]) {
				return false;
			}
		}
		return true;
	}

	private String cleanFilename(String originalFilename) {
		if (originalFilename == null || originalFilename.isBlank()) {
			throw new IllegalArgumentException("The customer document filename is required");
		}
		String normalized = originalFilename.replace('\\', '/');
		String filename = normalized.substring(normalized.lastIndexOf('/') + 1).trim();
		if (filename.isBlank() || filename.length() > 255) {
			throw new IllegalArgumentException("The customer document filename is invalid");
		}
		return filename;
	}

	private String objectName(String customerId, String documentId, String originalFilename) {
		String lowerFilename = originalFilename.toLowerCase(Locale.ROOT);
		String extension = lowerFilename.substring(lowerFilename.lastIndexOf('.'));
		return objectPrefix + "/" + customerId + "/" + documentId + extension;
	}

	private String requiredText(String value, String field, int maximumLength) {
		if (value == null || value.isBlank()) {
			throw new IllegalArgumentException(field + " is required");
		}
		String normalized = value.trim();
		if (normalized.length() > maximumLength) {
			throw new IllegalArgumentException(field + " cannot exceed " + maximumLength + " characters");
		}
		return normalized;
	}

	private String optionalText(String value, String field, int maximumLength) {
		if (value == null || value.isBlank()) {
			return null;
		}
		String normalized = value.trim();
		if (normalized.length() > maximumLength) {
			throw new IllegalArgumentException(field + " cannot exceed " + maximumLength + " characters");
		}
		return normalized;
	}

	private String normalizeActor(String actor) {
		return actor == null || actor.isBlank() ? "SYSTEM" : actor;
	}

	private void addActivity(Customer customer, String description, String actor) {
		CustomerActivity activity = new CustomerActivity();
		activity.setId("ACT-" + UUID.randomUUID());
		activity.setCustomer(customer);
		activity.setActivityDate(LocalDateTime.now());
		activity.setDescription(description);
		activity.setActor(normalizeActor(actor));
		customer.getActivity().add(activity);
		customer.setUpdatedAt(LocalDateTime.now());
		customer.setUpdatedBy(normalizeActor(actor));
	}

	private static String normalizePrefix(String prefix) {
		String normalized = prefix == null ? "customers" : prefix.trim();
		normalized = normalized.replaceAll("^/+|/+$", "");
		return normalized.isBlank() ? "customers" : normalized;
	}

	private record ValidatedFile(
			String originalFileName,
			String contentType,
			byte[] content
	) {
	}
}
