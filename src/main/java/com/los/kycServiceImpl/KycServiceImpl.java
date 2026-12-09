package com.los.kycServiceImpl;

import com.los.customerEntity.Customer;
import com.los.customerEntity.CustomerBeneficialOwner;
import com.los.customerEntity.CustomerDocument;
import com.los.customerEntity.CustomerKeyPerson;
import com.los.customerException.CustomerNotFoundException;
import com.los.customerPortalRequest.CustomerPortalRequests;
import com.los.customerPortalService.CustomerPortalOnboardingService;
import com.los.customerRepository.CustomerDocumentRepository;
import com.los.customerRepository.CustomerRepository;
import com.los.customerRequest.CustomerDocumentReviewRequest;
import com.los.customerResponse.CustomerDocumentResponse;
import com.los.customerService.CustomerDocumentService;
import com.los.documentMaster.DocumentMaster;
import com.los.documentMaster.DocumentMasterRepository;
import com.los.kycEntity.CustomerAuthSignatory;
import com.los.kycEntity.KycAadhaarTransaction;
import com.los.kycEntity.KycAudit;
import com.los.kycEntity.KycCase;
import com.los.kycEntity.KycCaseStatus;
import com.los.kycEntity.KycCkycRecord;
import com.los.kycEntity.KycConsent;
import com.los.kycEntity.KycFaceTransaction;
import com.los.kycEntity.KycSubject;
import com.los.kycEntity.KycSubjectStatus;
import com.los.kycEntity.KycSubjectType;
import com.los.kycEntity.KycVerificationMode;
import com.los.kycException.KycCaseNotFoundException;
import com.los.kycException.KycSubjectNotFoundException;
import com.los.kycException.KycWorkflowException;
import com.los.kycProvider.AadhaarEkycProvider;
import com.los.kycProvider.CkycProvider;
import com.los.kycProvider.FaceVerificationProvider;
import com.los.kycRepository.CustomerAuthSignatoryRepository;
import com.los.kycRepository.KycAadhaarTransactionRepository;
import com.los.kycRepository.KycAuditRepository;
import com.los.kycRepository.KycCaseRepository;
import com.los.kycRepository.KycCkycRepository;
import com.los.kycRepository.KycDigilockerSessionRepository;
import com.los.kycRepository.KycConsentRepository;
import com.los.kycRepository.KycFaceTransactionRepository;
import com.los.kycRepository.KycSubjectRepository;
import com.los.kycRequest.KycRequests;
import com.los.kycResponse.KycCaseResponse;
import com.los.kycResponse.KycConsentResponse;
import com.los.kycResponse.KycProviderResponse;
import com.los.kycService.KycService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@Transactional
public class KycServiceImpl implements KycService {
	private static final String DOCUMENT_VERIFIED = "Verified";
	private static final String LIVE_PHOTO = "LIVE_PHOTO";
	private static final List<String> ORGANISATION_DOCUMENTS = List.of(
			"ID Proof", "GST Registration Certificate", "PAN", "Address Proof");
	private static final List<String> KEY_PERSON_DOCUMENTS = List.of(
			"Income Proof", "Identity Proof (PAN Card)", "Identity Proof (Aadhaar Card)",
			"Photograph", "Signature");
	private static final int MAX_AADHAAR_OTP_REQUESTS_PER_HOUR = 5;
	private static final int AADHAAR_OTP_REQUEST_COOLDOWN_SECONDS = 60;

	private final CustomerRepository customerRepository;
	private final CustomerDocumentRepository documentRepository;
	private final CustomerDocumentService documentService;
	private final DocumentMasterRepository documentMasterRepository;
	private final KycCaseRepository caseRepository;
	private final KycSubjectRepository subjectRepository;
	private final KycConsentRepository consentRepository;
	private final KycCkycRepository ckycRepository;
	private final KycAadhaarTransactionRepository aadhaarRepository;
	private final KycDigilockerSessionRepository digilockerRepository;
	private final KycFaceTransactionRepository faceRepository;
	private final KycAuditRepository auditRepository;
	private final CustomerAuthSignatoryRepository signatoryRepository;
	private final CkycProvider ckycProvider;
	private final AadhaarEkycProvider aadhaarProvider;
	private final FaceVerificationProvider faceProvider;
	private final CustomerPortalOnboardingService portalOnboardingService;

	public KycServiceImpl(
			CustomerRepository customerRepository,
			CustomerDocumentRepository documentRepository,
			CustomerDocumentService documentService,
			DocumentMasterRepository documentMasterRepository,
			KycCaseRepository caseRepository,
			KycSubjectRepository subjectRepository,
			KycConsentRepository consentRepository,
			KycCkycRepository ckycRepository,
			KycAadhaarTransactionRepository aadhaarRepository,
			KycDigilockerSessionRepository digilockerRepository,
			KycFaceTransactionRepository faceRepository,
			KycAuditRepository auditRepository,
			CustomerAuthSignatoryRepository signatoryRepository,
			CkycProvider ckycProvider,
			AadhaarEkycProvider aadhaarProvider,
			FaceVerificationProvider faceProvider,
			CustomerPortalOnboardingService portalOnboardingService) {
		this.customerRepository = customerRepository;
		this.documentRepository = documentRepository;
		this.documentService = documentService;
		this.documentMasterRepository = documentMasterRepository;
		this.caseRepository = caseRepository;
		this.subjectRepository = subjectRepository;
		this.consentRepository = consentRepository;
		this.ckycRepository = ckycRepository;
		this.aadhaarRepository = aadhaarRepository;
		this.digilockerRepository = digilockerRepository;
		this.faceRepository = faceRepository;
		this.auditRepository = auditRepository;
		this.signatoryRepository = signatoryRepository;
		this.ckycProvider = ckycProvider;
		this.aadhaarProvider = aadhaarProvider;
		this.faceProvider = faceProvider;
		this.portalOnboardingService = portalOnboardingService;
	}

	@Override
	public KycCaseResponse createCase(String customerId, KycRequests.CreateCase request, String actor) {
		Customer customer = findCustomer(customerId);
		caseRepository.findFirstByCustomer_IdAndActiveTrueOrderByCreatedAtDesc(customerId)
				.ifPresent(existing -> {
					throw new KycWorkflowException("An active KYC case already exists: " + existing.getId());
				});

		LocalDateTime now = LocalDateTime.now();
		KycCase kycCase = new KycCase();
		kycCase.setId(id("KYC-"));
		kycCase.setCustomer(customer);
		kycCase.setCustomerType(customerType(customer));
		kycCase.setStatus(KycCaseStatus.PENDING);
		kycCase.setVerificationMode(parseMode(request == null ? null : request.verificationMode()));
		kycCase.setCurrentStage("DOCUMENTS");
		kycCase.setActive(true);
		kycCase.setCreatedAt(now);
		kycCase.setCreatedBy(actor(actor));
		kycCase = caseRepository.saveAndFlush(kycCase);

		KycSubject mainSubject = newSubject(
				kycCase,
				"ORGANISATION".equals(kycCase.getCustomerType())
						? KycSubjectType.ORGANISATION
						: KycSubjectType.CUSTOMER,
				customer.getId(),
				customer.getDisplayName(),
				null,
				now
		);
		subjectRepository.save(mainSubject);

		if ("ORGANISATION".equals(kycCase.getCustomerType())) {
			ensureKeyPersonSubjects(kycCase);
			for (CustomerBeneficialOwner owner : customer.getBeneficialOwners()) {
				subjectRepository.save(newSubject(
						kycCase,
						KycSubjectType.BENEFICIAL_OWNER,
						owner.getId(),
						owner.getName(),
						null,
						now
				));
			}
			for (CustomerAuthSignatory signatory
					: signatoryRepository.findByCustomer_IdAndActiveTrueOrderByFullNameAsc(customerId)) {
				subjectRepository.save(newSubject(
						kycCase,
						KycSubjectType.AUTHORISED_SIGNATORY,
						signatory.getId(),
						signatory.getFullName(),
						signatory.getDesignation(),
						now
				));
			}
		}

		linkUnassignedDocuments(customerId, kycCase, mainSubject);
		// A legacy onboarding action may already have marked the customer In Review
		// before a KYC case existed. Keep that summary until the case can be
		// submitted, instead of silently reverting the customer to Pending.
		if (!"In Review".equals(customer.getKycStatus())) {
			customer.setKycStatus("Pending");
		}
		customer.setUpdatedAt(now);
		customer.setUpdatedBy(actor(actor));
		customerRepository.save(customer);
		audit(kycCase, mainSubject, "CASE_CREATED", null, KycCaseStatus.PENDING.name(), actor, null);
		return response(kycCase);
	}

	@Override
	@Transactional(readOnly = true)
	public KycCaseResponse currentCase(String customerId) {
		Customer customer = findCustomer(customerId);
		KycCase kycCase = caseRepository.findFirstByCustomer_IdAndActiveTrueOrderByCreatedAtDesc(customerId)
				.or(() -> caseRepository.findFirstByCustomer_IdOrderByCreatedAtDesc(customerId))
				.filter(candidate -> belongsToCurrentCustomer(candidate, customer))
				.orElseThrow(() -> new KycCaseNotFoundException(customerId));
		return response(kycCase);
	}

	@Override
	@Transactional(readOnly = true)
	public KycCaseResponse getCase(String caseId) {
		return response(findCase(caseId));
	}

	@Override
	public void syncUnassignedDocuments(String caseId) {
		KycCase kycCase = findCase(caseId);
		if (!belongsToCurrentCustomer(kycCase, kycCase.getCustomer())) {
			throw new KycWorkflowException("The KYC case belongs to an earlier customer record");
		}
		if (!Boolean.TRUE.equals(kycCase.getActive())
				|| (kycCase.getStatus() != KycCaseStatus.PENDING
						&& kycCase.getStatus() != KycCaseStatus.IN_REVIEW)) {
			return;
		}
		KycSubjectType mainType = "ORGANISATION".equals(kycCase.getCustomerType())
				? KycSubjectType.ORGANISATION : KycSubjectType.CUSTOMER;
		String customerId = kycCase.getCustomer().getId();
		KycSubject mainSubject = subjectRepository.findByKycCase_IdOrderByCreatedAtAsc(caseId)
				.stream()
				.filter(subject -> subject.getSubjectType() == mainType
						&& customerId.equals(subject.getSourceEntityId()))
				.findFirst()
				.orElseThrow(() -> new KycWorkflowException(
						"The active KYC case has no customer verification subject"));
		if (mainType == KycSubjectType.ORGANISATION) ensureKeyPersonSubjects(kycCase);
		linkUnassignedDocuments(customerId, kycCase, mainSubject);
	}

	@Override
	public KycCaseResponse saveNotes(String caseId, KycRequests.Notes request, String actor) {
		KycCase kycCase = findCase(caseId);
		ensureEditable(kycCase);
		checkVersion(kycCase, request.expectedVersion());
		kycCase.setReviewerNotes(trimToNull(request.notes()));
		touch(kycCase, actor);
		caseRepository.save(kycCase);
		audit(kycCase, null, "REVIEWER_NOTES_UPDATED", kycCase.getStatus().name(), kycCase.getStatus().name(), actor, null);
		return response(kycCase);
	}

	@Override
	public KycCaseResponse submit(String caseId, Long expectedVersion, String actor) {
		KycCase kycCase = findCase(caseId);
		ensureEditable(kycCase);
		if (kycCase.getStatus() != KycCaseStatus.PENDING) {
			throw new KycWorkflowException("Only a PENDING KYC case can be submitted");
		}
		checkVersion(kycCase, expectedVersion);
		// Starting review is not KYC approval. Documents and identity checks may
		// still be completed during review; approve() enforces all requirements.
		KycCaseStatus oldStatus = kycCase.getStatus();
		LocalDateTime now = LocalDateTime.now();
		kycCase.setStatus(KycCaseStatus.IN_REVIEW);
		kycCase.setCurrentStage("REVIEW");
		kycCase.setSubmittedAt(now);
		kycCase.setSubmittedBy(actor(actor));
		touch(kycCase, actor);
		caseRepository.save(kycCase);
		setSubjectStatus(kycCase, KycSubjectStatus.IN_REVIEW);
		updateCustomerSummary(kycCase, "In Review", null, actor);
		audit(kycCase, null, "CASE_SUBMITTED", oldStatus.name(), KycCaseStatus.IN_REVIEW.name(), actor, null);
		return response(kycCase);
	}

	@Override
	public KycCaseResponse approve(String caseId, KycRequests.Approve request, String actor) {
		KycCase kycCase = findCase(caseId);
		if (!Boolean.TRUE.equals(kycCase.getActive())) {
			throw new KycWorkflowException("An inactive KYC case cannot be approved");
		}
		if (kycCase.getStatus() != KycCaseStatus.PENDING
				&& kycCase.getStatus() != KycCaseStatus.IN_REVIEW) {
			throw new KycWorkflowException("Only a PENDING or IN_REVIEW KYC case can be approved");
		}
		checkVersion(kycCase, request.expectedVersion());
		List<String> missing = missingRequirements(kycCase);
		if (!missing.isEmpty()) {
			throw new KycWorkflowException("KYC requirements are incomplete: " + String.join(", ", missing));
		}
		if (kycCase.getStatus() == KycCaseStatus.PENDING) {
			markSubmitted(kycCase, actor);
		}
		LocalDateTime now = LocalDateTime.now();
		kycCase.setStatus(KycCaseStatus.VERIFIED);
		kycCase.setCurrentStage("COMPLETE");
		kycCase.setActive(false);
		kycCase.setVerifiedAt(now);
		kycCase.setVerifiedBy(actor(actor));
		kycCase.setRejectedAt(null);
		kycCase.setRejectedBy(null);
		kycCase.setRejectionCode(null);
		kycCase.setRejectionReason(null);
		touch(kycCase, actor);
		caseRepository.save(kycCase);
		setSubjectStatus(kycCase, KycSubjectStatus.VERIFIED);
		updateCustomerSummary(kycCase, "Verified", null, actor);
		audit(kycCase, null, "CASE_APPROVED", KycCaseStatus.IN_REVIEW.name(), KycCaseStatus.VERIFIED.name(), actor, null);
		Customer customer = kycCase.getCustomer();
		if (!portalOnboardingService.hasCompletedOnboarding(customer.getId())) {
			portalOnboardingService.start(
					customer.getId(),
					new CustomerPortalRequests.StartOnboarding(customer.getId(), null, customer.getEmail()),
					actor
			);
		}
		return response(kycCase);
	}

	private void markSubmitted(KycCase kycCase, String actor) {
		LocalDateTime now = LocalDateTime.now();
		kycCase.setStatus(KycCaseStatus.IN_REVIEW);
		kycCase.setCurrentStage("REVIEW");
		kycCase.setSubmittedAt(now);
		kycCase.setSubmittedBy(actor(actor));
		touch(kycCase, actor);
		setSubjectStatus(kycCase, KycSubjectStatus.IN_REVIEW);
		updateCustomerSummary(kycCase, "In Review", null, actor);
		audit(kycCase, null, "CASE_SUBMITTED", KycCaseStatus.PENDING.name(), KycCaseStatus.IN_REVIEW.name(), actor, null);
	}

	@Override
	public KycCaseResponse reject(String caseId, KycRequests.Reject request, String actor) {
		KycCase kycCase = findCase(caseId);
		ensureEditable(kycCase);
		checkVersion(kycCase, request.expectedVersion());
		KycCaseStatus oldStatus = kycCase.getStatus();
		LocalDateTime now = LocalDateTime.now();
		kycCase.setStatus(KycCaseStatus.REJECTED);
		kycCase.setCurrentStage("REJECTED");
		kycCase.setRejectedAt(now);
		kycCase.setRejectedBy(actor(actor));
		kycCase.setRejectionCode(request.reasonCode().trim().toUpperCase(Locale.ROOT));
		kycCase.setRejectionReason(request.reason().trim());
		touch(kycCase, actor);
		caseRepository.save(kycCase);
		setSubjectStatus(kycCase, KycSubjectStatus.REJECTED);
		updateCustomerSummary(kycCase, "Rejected", request.reason(), actor);
		audit(kycCase, null, "CASE_REJECTED", oldStatus.name(), KycCaseStatus.REJECTED.name(), actor, null);
		return response(kycCase);
	}

	@Override
	public KycCaseResponse reopen(String caseId, KycRequests.Reopen request, String actor) {
		KycCase kycCase = findCase(caseId);
		if (kycCase.getStatus() != KycCaseStatus.REJECTED || !Boolean.TRUE.equals(kycCase.getActive())) {
			throw new KycWorkflowException("Only an active REJECTED KYC case can be reopened");
		}
		checkVersion(kycCase, request.expectedVersion());
		kycCase.setStatus(KycCaseStatus.PENDING);
		kycCase.setCurrentStage("DOCUMENTS");
		kycCase.setReviewerNotes(coalesce(request.remarks(), kycCase.getReviewerNotes()));
		kycCase.setRejectedAt(null);
		kycCase.setRejectedBy(null);
		kycCase.setRejectionCode(null);
		kycCase.setRejectionReason(null);
		touch(kycCase, actor);
		caseRepository.save(kycCase);
		setSubjectStatus(kycCase, KycSubjectStatus.PENDING);
		updateCustomerSummary(kycCase, "Pending", request.remarks(), actor);
		audit(kycCase, null, "CASE_REOPENED", KycCaseStatus.REJECTED.name(), KycCaseStatus.PENDING.name(), actor, null);
		return response(kycCase);
	}

	@Override
	public KycCaseResponse addSignatory(String caseId, KycRequests.AddSignatory request, String actor) {
		KycCase kycCase = findCase(caseId);
		ensureEditable(kycCase);
		if (!"ORGANISATION".equals(kycCase.getCustomerType())) {
			throw new KycWorkflowException("Authorised signatories can only be added to an organisation KYC case");
		}
		LocalDateTime now = LocalDateTime.now();
		CustomerAuthSignatory signatory = new CustomerAuthSignatory();
		signatory.setId(id("SIG-"));
		signatory.setCustomer(kycCase.getCustomer());
		signatory.setFullName(request.fullName().trim());
		signatory.setDesignation(trimToNull(request.designation()));
		signatory.setPan(upperOrNull(request.pan()));
		signatory.setAadhaarLast4(trimToNull(request.aadhaarLast4()));
		signatory.setAadhaarReference(trimToNull(request.aadhaarReference()));
		signatory.setMobile(trimToNull(request.mobile()));
		signatory.setEmail(lowerOrNull(request.email()));
		signatory.setKycStatus("PENDING");
		signatory.setActive(true);
		signatory.setCreatedAt(now);
		signatory.setCreatedBy(actor(actor));
		signatory = signatoryRepository.save(signatory);
		return ensureSignatorySubject(kycCase, signatory, actor);
	}

	@Override
	public KycCaseResponse registerExistingSignatory(
			String caseId, KycRequests.RegisterExistingSignatory request, String actor) {
		KycCase kycCase = findCase(caseId);
		ensureEditable(kycCase);
		if (!"ORGANISATION".equals(kycCase.getCustomerType())) {
			throw new KycWorkflowException("Authorised signatories can only be registered for an organisation KYC case");
		}
		String personId = request.personId().trim();
		Customer customer = kycCase.getCustomer();
		CustomerAuthSignatory signatory = signatoryRepository.findById(personId).orElse(null);
		if (signatory != null) {
			if (signatory.getCustomer() == null
					|| !customer.getId().equals(signatory.getCustomer().getId())
					|| !Boolean.TRUE.equals(signatory.getActive())) {
				throw new KycWorkflowException("The selected signatory does not belong to this organisation");
			}
		} else {
			CustomerKeyPerson person = customer.getKeyPersons().stream()
					.filter(item -> personId.equals(item.getPersonId()))
					.findFirst().orElseThrow(() -> new KycWorkflowException(
							"The selected person does not belong to this organisation"));
			String aadhaar = person.getAadhaar();
			if (aadhaar == null || !aadhaar.matches("[0-9]{12}")) {
				throw new KycWorkflowException(
						"Full Aadhaar is not stored for this person. Update their Aadhaar in the customer profile first.");
			}
			signatory = signatoryRepository.findByCustomer_IdAndActiveTrueOrderByFullNameAsc(customer.getId())
					.stream().filter(item -> aadhaar.equals(storedSignatoryAadhaar(item)))
					.findFirst().orElse(null);
			if (signatory == null) {
				LocalDateTime now = LocalDateTime.now();
				signatory = new CustomerAuthSignatory();
				signatory.setId(id("SIG-"));
				signatory.setCustomer(customer);
				signatory.setFullName(person.getName());
				signatory.setDesignation(trimToNull(person.getDesignation()) != null
						? person.getDesignation().trim() : trimToNull(person.getRole()));
				signatory.setPan(upperOrNull(person.getPan()));
				signatory.setAadhaarLast4(aadhaar.substring(8));
				signatory.setAadhaarReference(aadhaar);
				signatory.setMobile(trimToNull(person.getMobile()));
				signatory.setEmail(lowerOrNull(person.getEmail()));
				signatory.setKycStatus("PENDING");
				signatory.setActive(true);
				signatory.setCreatedAt(now);
				signatory.setCreatedBy(actor(actor));
				signatory = signatoryRepository.save(signatory);
			}
		}
		String aadhaar = storedSignatoryAadhaar(signatory);
		if (aadhaar == null) {
			throw new KycWorkflowException(
					"Full Aadhaar is not stored for this signatory. Update their Aadhaar in the customer profile first.");
		}
		if (!aadhaar.equals(signatory.getAadhaarReference())
				|| !aadhaar.substring(8).equals(signatory.getAadhaarLast4())) {
			signatory.setAadhaarReference(aadhaar);
			signatory.setAadhaarLast4(aadhaar.substring(8));
			signatory = signatoryRepository.save(signatory);
		}
		return ensureSignatorySubject(kycCase, signatory, actor);
	}

	private String storedSignatoryAadhaar(CustomerAuthSignatory signatory) {
		String reference = signatory.getAadhaarReference();
		if (reference != null && reference.matches("[0-9]{12}")) return reference;
		String aadhaar = signatory.getAadhaar();
		return aadhaar != null && aadhaar.matches("[0-9]{12}") ? aadhaar : null;
	}

	private KycCaseResponse ensureSignatorySubject(KycCase kycCase, CustomerAuthSignatory signatory, String actor) {
		boolean alreadyRegistered = subjectRepository.findByKycCase_IdOrderByCreatedAtAsc(kycCase.getId())
				.stream().anyMatch(subject -> subject.getSubjectType() == KycSubjectType.AUTHORISED_SIGNATORY
						&& signatory.getId().equals(subject.getSourceEntityId()));
		if (alreadyRegistered) return response(kycCase);
		LocalDateTime now = LocalDateTime.now();
		KycSubject subject = newSubject(
				kycCase,
				KycSubjectType.AUTHORISED_SIGNATORY,
				signatory.getId(),
				signatory.getFullName(),
				signatory.getDesignation(),
				now
		);
		subjectRepository.save(subject);
		audit(kycCase, subject, "SIGNATORY_ADDED", null, KycSubjectStatus.PENDING.name(), actor, null);
		return response(kycCase);
	}

	@Override
	public KycConsentResponse captureConsent(
			String caseId,
			KycRequests.Consent request,
			String actor,
			String ipAddress,
			String userAgent) {
		KycCase kycCase = findCase(caseId);
		ensureEditable(kycCase);
		KycSubject subject = findSubject(caseId, request.subjectId());
		if (request.expiresAt() != null && !request.expiresAt().isAfter(LocalDateTime.now())) {
			throw new IllegalArgumentException("consent expiresAt must be in the future");
		}
		KycConsent consent = new KycConsent();
		consent.setId(id("CON-"));
		consent.setKycCase(kycCase);
		consent.setSubject(subject);
		consent.setConsentType(request.consentType());
		consent.setConsentTextVersion(request.consentTextVersion().trim());
		consent.setConsentEvidenceHash(trimToNull(request.consentEvidenceHash()));
		consent.setGranted(Boolean.TRUE.equals(request.granted()));
		consent.setGrantedAt(LocalDateTime.now());
		consent.setCapturedBy(actor(actor));
		consent.setIpAddress(limit(trimToNull(ipAddress), 64));
		consent.setUserAgent(limit(trimToNull(userAgent), 500));
		consent.setExpiresAt(request.expiresAt());
		consent = consentRepository.save(consent);
		audit(kycCase, subject, "CONSENT_CAPTURED", null, request.consentType(), actor, null);
		return new KycConsentResponse(
				consent.getId(),
				caseId,
				subject.getId(),
				consent.getConsentType(),
				consent.getConsentTextVersion(),
				consent.getGranted(),
				consent.getGrantedAt(),
				consent.getExpiresAt()
		);
	}

	@Override
	public CustomerDocumentResponse uploadDocument(
			String caseId,
			String subjectId,
			String type,
			String reference,
			MultipartFile file,
			String actor) {
		KycCase kycCase = findCase(caseId);
		ensureEditable(kycCase);
		KycSubject subject = findSubject(caseId, subjectId);
		if (LIVE_PHOTO.equalsIgnoreCase(trimToNull(type))) {
			if (subject.getSubjectType() != KycSubjectType.CUSTOMER
					&& subject.getSubjectType() != KycSubjectType.AUTHORISED_SIGNATORY
					&& subject.getSubjectType() != KycSubjectType.KEY_PERSON) {
				throw new KycWorkflowException("Only the Aadhaar verification person can have a live photo");
			}
			if (!aadhaarOtpComplete(kycCase, subject)) {
				throw new KycWorkflowException("Complete DigiLocker Aadhaar verification before capturing a live photo");
			}
			requireConsent(caseId, subjectId, reference, "FACE_CAPTURE");
		}
		CustomerDocumentResponse uploaded = documentService.upload(
				kycCase.getCustomer().getId(), type, reference, file, actor
		);
		CustomerDocument document = documentRepository.findByIdAndCustomer_Id(
				uploaded.id(), kycCase.getCustomer().getId()
		).orElseThrow(() -> new KycWorkflowException("Uploaded document metadata was not found"));
		document.setKycCase(kycCase);
		document.setKycSubject(subject);
		document.setSubjectType(subject.getSubjectType().name());
		document = documentRepository.saveAndFlush(document);
		audit(kycCase, subject, "DOCUMENT_UPLOADED", null, document.getType(), actor, null);
		return CustomerDocumentResponse.from(document);
	}

	@Override
	@Transactional(readOnly = true)
	public List<CustomerDocumentResponse> listDocuments(String caseId, String subjectId) {
		findSubject(caseId, subjectId);
		List<CustomerDocument> documents = documentRepository.findByKycCase_IdAndKycSubject_IdOrderByUploadedAtDesc(caseId, subjectId);
		String prefix = "DOCUMENT_MASTER:";
		List<String> ids = documents.stream().map(CustomerDocument::getReference)
				.filter(reference -> reference != null && reference.startsWith(prefix) && reference.length() > prefix.length())
				.map(reference -> reference.substring(prefix.length())).distinct().toList();
		Map<String, String> names = ids.isEmpty() ? Map.of() : documentMasterRepository.findAllById(ids).stream()
				.collect(Collectors.toMap(DocumentMaster::getId, DocumentMaster::getDocumentName));
		return documents.stream()
				.map(document -> {
					String reference = document.getReference();
					String id = reference != null && reference.startsWith(prefix) ? reference.substring(prefix.length()) : null;
					return CustomerDocumentResponse.from(document, id == null ? null : names.get(id));
				})
				.toList();
	}

	@Override
	public CustomerDocumentResponse reviewDocument(
			String caseId,
			String subjectId,
			String documentId,
			CustomerDocumentReviewRequest request,
			String actor) {
		KycCase kycCase = findCase(caseId);
		ensureEditable(kycCase);
		KycSubject subject = findSubject(caseId, subjectId);
		documentRepository.findByIdAndKycCase_IdAndKycSubject_Id(documentId, caseId, subjectId)
				.orElseThrow(() -> new KycWorkflowException("Document does not belong to this KYC subject"));
		CustomerDocumentResponse reviewed = documentService.review(
				kycCase.getCustomer().getId(), documentId, request, actor
		);
		audit(kycCase, subject, "DOCUMENT_REVIEWED", null, request.status(), actor, null);
		return reviewed;
	}

	@Override
	public KycProviderResponse searchCkyc(String caseId, KycRequests.CkycSearch request, String actor) {
		KycCase kycCase = editableCase(caseId);
		KycSubject subject = findSubject(caseId, request.subjectId());
		KycConsent consent = requireConsent(caseId, subject.getId(), request.consentId(), "CKYC_SEARCH");
		String identifier = ckycIdentifier(kycCase, subject, request.idType());
		CkycProvider.SearchResult result = ckycProvider.search(new CkycProvider.SearchCommand(
				caseId,
				subject.getId(),
				recordType(subject),
				request.idType(),
				identifier,
				consent.getId()
		));

		KycCkycRecord record = new KycCkycRecord();
		record.setId(id("CK-"));
		record.setKycCase(kycCase);
		record.setSubject(subject);
		record.setConsent(consent);
		record.setCkycNumber(trimToNull(result.ckycNumber()));
		record.setRecordType(recordType(subject));
		record.setSearchIdType(request.idType());
		record.setSearchIdMasked(mask(identifier));
		record.setSearchStatus(result.status());
		record.setDownloadStatus("NOT_STARTED");
		record.setUploadStatus("NOT_STARTED");
		record.setMatchStatus("NOT_CHECKED");
		record.setProviderReference(result.providerReference());
		record.setProviderResponseCode(result.providerResponseCode());
		record.setSearchedAt(LocalDateTime.now());
		record.setCreatedAt(LocalDateTime.now());
		record = ckycRepository.save(record);
		audit(kycCase, subject, "CKYC_SEARCHED", null, result.status(), actor, result.providerReference());
		return providerResponse("CKYC_SEARCH", result.status(), record.getId(), result.providerReference(), mask(result.ckycNumber()), null);
	}

	@Override
	public KycProviderResponse downloadCkyc(String caseId, KycRequests.CkycDownload request, String actor) {
		KycCase kycCase = editableCase(caseId);
		KycSubject subject = findSubject(caseId, request.subjectId());
		KycConsent consent = requireConsent(caseId, subject.getId(), request.consentId(), "CKYC_DOWNLOAD");
		KycCkycRecord record = ckycRepository.findByIdAndKycCase_IdAndSubject_Id(
				request.ckycRecordId(), caseId, subject.getId()
		).orElseThrow(() -> new KycWorkflowException("CKYC record was not found"));
		if (record.getCkycNumber() == null) {
			throw new KycWorkflowException("CKYC download requires a CKYC number returned by search");
		}
		CkycProvider.DownloadResult result = ckycProvider.download(new CkycProvider.DownloadCommand(
				caseId, subject.getId(), record.getCkycNumber(), consent.getId()
		));
		record.setConsent(consent);
		record.setDownloadStatus(result.status());
		record.setMatchStatus(result.matchStatus());
		record.setMatchDetailsJson(result.matchDetailsJson());
		record.setProviderReference(result.providerReference());
		record.setProviderResponseCode(result.providerResponseCode());
		record.setRawResponseObjectId(result.rawResponseObjectId());
		record.setDownloadedAt(LocalDateTime.now());
		record.setUpdatedAt(LocalDateTime.now());
		ckycRepository.save(record);
		audit(kycCase, subject, "CKYC_DOWNLOADED", null, result.matchStatus(), actor, result.providerReference());
		return providerResponse("CKYC_DOWNLOAD", result.matchStatus(), record.getId(), result.providerReference(), mask(record.getCkycNumber()), null);
	}

	@Override
	public KycProviderResponse uploadCkyc(String caseId, KycRequests.CkycUpload request, String actor) {
		KycCase kycCase = editableCase(caseId);
		KycSubject subject = findSubject(caseId, request.subjectId());
		KycConsent consent = requireConsent(caseId, subject.getId(), request.consentId(), "CKYC_UPLOAD");
		if (!manualComplete(kycCase, subject) && !aadhaarOtpComplete(kycCase, subject)) {
			throw new KycWorkflowException("CKYC upload requires completed document KYC or verified Aadhaar OTP");
		}
		CkycProvider.UploadResult result = ckycProvider.upload(new CkycProvider.UploadCommand(
				caseId, subject.getId(), recordType(subject), consent.getId()
		));
		KycCkycRecord record = new KycCkycRecord();
		record.setId(id("CK-"));
		record.setKycCase(kycCase);
		record.setSubject(subject);
		record.setConsent(consent);
		record.setCkycNumber(trimToNull(result.ckycNumber()));
		record.setRecordType(recordType(subject));
		record.setSearchStatus("NOT_STARTED");
		record.setDownloadStatus("NOT_STARTED");
		record.setUploadStatus(result.status());
		record.setMatchStatus("NOT_CHECKED");
		record.setProviderReference(result.providerReference());
		record.setProviderResponseCode(result.providerResponseCode());
		record.setUploadSubmittedAt(LocalDateTime.now());
		if (result.ckycNumber() != null) {
			record.setCkycGeneratedAt(LocalDateTime.now());
		}
		record.setCreatedAt(LocalDateTime.now());
		record = ckycRepository.save(record);
		audit(kycCase, subject, "CKYC_UPLOAD_SUBMITTED", null, result.status(), actor, result.providerReference());
		return providerResponse("CKYC_UPLOAD", result.status(), record.getId(), result.providerReference(), mask(result.ckycNumber()), null);
	}

	@Override
	public KycProviderResponse requestAadhaarOtp(
			String caseId,
			KycRequests.AadhaarOtpRequest request,
			String actor) {
		KycCase kycCase = editableCase(caseId);
		KycSubject subject = findSubject(caseId, request.subjectId());
		KycConsent consent = requireConsent(caseId, subject.getId(), request.consentId(), "AADHAAR_OTP");
		String aadhaarReference = aadhaarReference(kycCase, subject);
		if (aadhaarOtpComplete(kycCase, subject)) {
			throw new KycWorkflowException("Aadhaar OTP is already verified for this KYC subject");
		}
		LocalDateTime now = LocalDateTime.now();
		if (aadhaarRepository.countByKycCase_IdAndSubject_IdAndRequestedAtAfter(
				caseId, subject.getId(), now.minusHours(1)) >= MAX_AADHAAR_OTP_REQUESTS_PER_HOUR) {
			throw new KycWorkflowException("Aadhaar OTP request limit reached; try again later");
		}
		aadhaarRepository.findFirstByKycCase_IdAndSubject_IdOrderByCreatedAtDesc(caseId, subject.getId())
				.filter(previous -> previous.getRequestedAt() != null
						&& previous.getRequestedAt().isAfter(now.minusSeconds(AADHAAR_OTP_REQUEST_COOLDOWN_SECONDS)))
				.ifPresent(previous -> {
					throw new KycWorkflowException("Wait 60 seconds before requesting another Aadhaar OTP");
				});
		AadhaarEkycProvider.OtpRequestResult result = aadhaarProvider.requestOtp(
				new AadhaarEkycProvider.OtpRequestCommand(
						caseId, subject.getId(), aadhaarReference, consent.getId()
				)
		);
		if (result == null || result.providerTransactionId() == null
				|| result.providerTransactionId().isBlank()
				|| result.expiresAt() == null || !result.expiresAt().isAfter(now)) {
			throw new KycWorkflowException("Aadhaar provider returned an invalid OTP request result");
		}
		KycAadhaarTransaction transaction = new KycAadhaarTransaction();
		transaction.setId(id("ADH-"));
		transaction.setKycCase(kycCase);
		transaction.setSubject(subject);
		transaction.setConsent(consent);
		transaction.setProviderTransactionId(result.providerTransactionId());
		transaction.setAadhaarLast4(last4(aadhaarReference));
		transaction.setStatus("OTP_REQUESTED");
		transaction.setRequestedAt(now);
		transaction.setExpiresAt(result.expiresAt());
		transaction.setAttemptCount(0);
		transaction.setResendCount(0);
		transaction.setProviderResponseCode(result.providerResponseCode());
		transaction.setCreatedAt(now);
		transaction = aadhaarRepository.save(transaction);
		audit(kycCase, subject, "AADHAAR_OTP_REQUESTED", null, "OTP_REQUESTED", actor, result.providerTransactionId());
		return providerResponse("AADHAAR_OTP_REQUEST", "OTP_REQUESTED", transaction.getId(), result.providerTransactionId(), result.maskedMobile(), result.expiresAt());
	}

	@Override
	public KycProviderResponse verifyAadhaarOtp(
			String caseId,
			KycRequests.AadhaarOtpVerify request,
			String actor) {
		KycCase kycCase = editableCase(caseId);
		KycSubject subject = findSubject(caseId, request.subjectId());
		KycAadhaarTransaction transaction = aadhaarRepository.findByIdAndKycCase_IdAndSubject_Id(
				request.transactionId(), caseId, subject.getId()
		).orElseThrow(() -> new KycWorkflowException("Aadhaar OTP transaction was not found"));
		KycAadhaarTransaction latest = aadhaarRepository
				.findFirstByKycCase_IdAndSubject_IdOrderByCreatedAtDesc(caseId, subject.getId())
				.orElseThrow(() -> new KycWorkflowException("Aadhaar OTP transaction was not found"));
		if (!transaction.getId().equals(latest.getId())) {
			throw new KycWorkflowException("This Aadhaar OTP has been replaced by a newer request");
		}
		if ("PROVIDER_PENDING".equals(transaction.getStatus())) {
			throw new KycWorkflowException("This legacy verification session is no longer supported. Request a new Aadhaar OTP.");
		}
		if ("OTP_VERIFIED".equals(transaction.getStatus()) || "EXPIRED".equals(transaction.getStatus())) {
			return providerResponse("AADHAAR_OTP_VERIFY", transaction.getStatus(), transaction.getId(), transaction.getProviderTransactionId(), null, transaction.getExpiresAt());
		}
		if (transaction.getExpiresAt().isBefore(LocalDateTime.now())) {
			transaction.setStatus("EXPIRED");
			transaction.setUpdatedAt(LocalDateTime.now());
			aadhaarRepository.save(transaction);
			return providerResponse("AADHAAR_OTP_VERIFY", "EXPIRED", transaction.getId(), transaction.getProviderTransactionId(), null, transaction.getExpiresAt());
		}
		if (transaction.getAttemptCount() >= 5) {
			transaction.setStatus("LOCKED");
			transaction.setUpdatedAt(LocalDateTime.now());
			aadhaarRepository.save(transaction);
			return providerResponse("AADHAAR_OTP_VERIFY", "LOCKED", transaction.getId(), transaction.getProviderTransactionId(), null, transaction.getExpiresAt());
		}
		transaction.setAttemptCount(transaction.getAttemptCount() + 1);
		AadhaarEkycProvider.OtpVerifyResult result = aadhaarProvider.verifyOtp(
				new AadhaarEkycProvider.OtpVerifyCommand(
						transaction.getProviderTransactionId(), request.otp()
				)
		);
		if (result == null || (result.verified()
				&& (result.uidReference() == null || result.uidReference().isBlank()))) {
			throw new KycWorkflowException("Aadhaar provider returned an invalid OTP verification result");
		}
		transaction.setProviderResponseCode(result.providerResponseCode());
		transaction.setUpdatedAt(LocalDateTime.now());
		if (result.verified()) {
			transaction.setStatus("OTP_VERIFIED");
			transaction.setUidReference(result.uidReference());
			transaction.setVerifiedAt(LocalDateTime.now());
		} else if ("OTP_EXPIRED".equals(result.providerResponseCode())) {
			transaction.setStatus("EXPIRED");
		} else {
			transaction.setStatus("FAILED");
		}
		aadhaarRepository.save(transaction);
		audit(kycCase, subject, "AADHAAR_OTP_VERIFIED", null, transaction.getStatus(), actor, transaction.getProviderTransactionId());
		return providerResponse("AADHAAR_OTP_VERIFY", transaction.getStatus(), transaction.getId(), transaction.getProviderTransactionId(), null, transaction.getExpiresAt());
	}

	@Override
	public KycProviderResponse createFaceSession(
			String caseId,
			KycRequests.FaceSession request,
			String actor) {
		KycCase kycCase = editableCase(caseId);
		KycSubject subject = findSubject(caseId, request.subjectId());
		if (!aadhaarOtpComplete(kycCase, subject)) {
			throw new KycWorkflowException("Aadhaar identity must be verified before face verification");
		}
		KycConsent consent = requireConsent(caseId, subject.getId(), request.consentId(), "FACE_CAPTURE");
		FaceVerificationProvider.SessionResult result = faceProvider.createSession(
				new FaceVerificationProvider.SessionCommand(caseId, subject.getId(), consent.getId())
		);
		KycFaceTransaction transaction = new KycFaceTransaction();
		transaction.setId(id("FAC-"));
		transaction.setKycCase(kycCase);
		transaction.setSubject(subject);
		transaction.setConsent(consent);
		transaction.setProviderTransactionId(result.providerTransactionId());
		transaction.setStatus("SESSION_CREATED");
		transaction.setProviderResponseCode(result.providerResponseCode());
		transaction.setCreatedAt(LocalDateTime.now());
		transaction = faceRepository.save(transaction);
		audit(kycCase, subject, "FACE_SESSION_CREATED", null, "SESSION_CREATED", actor, result.providerTransactionId());
		return providerResponse("FACE_SESSION", "SESSION_CREATED", transaction.getId(), result.providerSessionToken(), null, result.expiresAt());
	}

	@Override
	public KycProviderResponse faceStatus(String caseId, String subjectId) {
		KycCase kycCase = findCase(caseId);
		KycSubject subject = findSubject(caseId, subjectId);
		KycFaceTransaction transaction = faceRepository
				.findFirstByKycCase_IdAndSubject_IdOrderByCreatedAtDesc(caseId, subjectId)
				.orElseThrow(() -> new KycWorkflowException("Face verification session was not found"));
		if (Boolean.TRUE.equals(kycCase.getActive())
				&& transaction.getVerifiedAt() == null
				&& !"FAILED".equals(transaction.getStatus())
				&& !"EXPIRED".equals(transaction.getStatus())) {
			FaceVerificationProvider.VerificationResult result =
					faceProvider.getVerificationResult(transaction.getProviderTransactionId());
			if (result == null || !Objects.equals(transaction.getProviderTransactionId(), result.providerTransactionId())) {
				throw new KycWorkflowException("Face provider returned an invalid transaction result");
			}
			String status = result.status();
			if (status == null || !List.of("CAPTURED", "PROVIDER_PENDING", "LIVENESS_PASSED", "MATCHED", "FAILED", "EXPIRED").contains(status)) {
				throw new KycWorkflowException("Face provider returned an invalid verification status");
			}
			if ("MATCHED".equals(status)
					&& (result.evidenceObjectId() == null || result.evidenceObjectId().isBlank()
							|| result.evidenceObjectId().length() > 500)) {
				throw new KycWorkflowException("Face match requires a stored photo evidence reference");
			}
			String previousStatus = transaction.getStatus();
			transaction.setStatus(status);
			transaction.setLivenessScore(result.livenessScore());
			transaction.setMatchScore(result.matchScore());
			transaction.setEvidenceObjectId(result.evidenceObjectId());
			transaction.setProviderResponseCode(result.providerResponseCode());
			transaction.setLastErrorCode(result.errorCode());
			transaction.setCapturedAt(result.capturedAt());
			if ("MATCHED".equals(status)) {
				transaction.setVerifiedAt(result.verifiedAt() == null ? LocalDateTime.now() : result.verifiedAt());
			}
			transaction.setUpdatedAt(LocalDateTime.now());
			faceRepository.save(transaction);
			if (!previousStatus.equals(status)) {
				audit(kycCase, subject, "FACE_VERIFICATION_UPDATED", previousStatus, status, "SYSTEM", result.providerTransactionId());
			}
		}
		return providerResponse("FACE_STATUS", transaction.getStatus(), transaction.getId(), transaction.getProviderTransactionId(), null, null);
	}

	private KycCase editableCase(String caseId) {
		KycCase kycCase = findCase(caseId);
		ensureEditable(kycCase);
		return kycCase;
	}

	private List<String> missingRequirements(KycCase kycCase) {
		List<String> missing = new ArrayList<>();
		List<KycSubject> subjects = subjectRepository.findByKycCase_IdOrderByCreatedAtAsc(kycCase.getId());
		if (subjects.isEmpty()) {
			missing.add("NO_KYC_SUBJECTS");
			return missing;
		}
		boolean organisationHybrid = isOrganisationHybrid(kycCase);
		List<CustomerKeyPerson> keyPersons = organisationHybrid
				? kycCase.getCustomer().getKeyPersons() : List.of();
		for (KycSubject subject : subjects) {
			if (subject.getSubjectType() == KycSubjectType.KEY_PERSON && keyPersons.stream()
					.noneMatch(person -> person.getPersonId().equals(subject.getSourceEntityId()))) continue;
			boolean manual = manualComplete(kycCase, subject);
			boolean ckyc = ckycRepository.existsByKycCase_IdAndSubject_IdAndMatchStatus(
					kycCase.getId(), subject.getId(), "MATCHED"
			);
			boolean aadhaarOtp = !organisationHybrid && aadhaarOtpComplete(kycCase, subject);
			boolean complete = switch (kycCase.getVerificationMode()) {
				case MANUAL -> manual;
				case CKYC -> ckyc;
				case AADHAAR_EKYC -> aadhaarOtp;
				// Organisations need manual documents for every subject. Aadhaar OTP
				// is checked separately for each key person, or for an authorised
				// signatory when no key people are registered.
				case HYBRID -> manual && (organisationHybrid || aadhaarOtp);
			};
			if (!complete) {
				if (kycCase.getVerificationMode() == KycVerificationMode.MANUAL) {
					missing.addAll(missingManualDocuments(kycCase, subject));
				} else if (kycCase.getVerificationMode() == KycVerificationMode.HYBRID) {
					if (!manual) {
						missing.addAll(missingManualDocuments(kycCase, subject));
					}
					if (!organisationHybrid && !aadhaarOtp) {
						missing.add(subject.getId() + ":AADHAAR_EKYC_INCOMPLETE");
					}
				} else {
					missing.add(subject.getId() + ":VERIFICATION_ROUTE_INCOMPLETE");
				}
			}
			if (!organisationHybrid
					&& subject.getSubjectType() == KycSubjectType.CUSTOMER
					&& (kycCase.getVerificationMode() == KycVerificationMode.HYBRID
							|| kycCase.getVerificationMode() == KycVerificationMode.AADHAAR_EKYC)
					&& !livePhotoComplete(kycCase, subject)) {
				missing.add(subject.getId() + ":LIVE_PHOTO_REQUIRED");
			}
		}
		if (organisationHybrid && !keyPersons.isEmpty()) {
			for (CustomerKeyPerson person : keyPersons) {
				KycSubject subject = subjects.stream()
						.filter(item -> item.getSubjectType() == KycSubjectType.KEY_PERSON
								&& person.getPersonId().equals(item.getSourceEntityId()))
						.findFirst().orElse(null);
				if (subject == null) {
					missing.add("KEY_PERSON_SUBJECT_MISSING:" + person.getPersonId());
				} else if (!aadhaarOtpComplete(kycCase, subject)) {
					missing.add(subject.getId() + ":AADHAAR_EKYC_INCOMPLETE");
				} else if (!livePhotoComplete(kycCase, subject)) {
					missing.add(subject.getId() + ":LIVE_PHOTO_REQUIRED");
				}
			}
		} else if (organisationHybrid) {
			List<KycSubject> signatories = subjects.stream()
					.filter(subject -> subject.getSubjectType() == KycSubjectType.AUTHORISED_SIGNATORY)
					.toList();
			if (signatories.isEmpty()) {
				missing.add("AUTHORISED_SIGNATORY_REQUIRED");
			} else if (signatories.stream().noneMatch(subject -> aadhaarOtpComplete(kycCase, subject))) {
				missing.add("AUTHORISED_SIGNATORY:AADHAAR_EKYC_INCOMPLETE");
			} else if (signatories.stream().noneMatch(subject ->
					aadhaarOtpComplete(kycCase, subject) && livePhotoComplete(kycCase, subject))) {
				missing.add("AUTHORISED_SIGNATORY:LIVE_PHOTO_REQUIRED");
			}
		}
		if ("ORGANISATION".equals(kycCase.getCustomerType())) {
			missing.addAll(missingOrganisationChecklist(kycCase, subjects));
		}
		return missing;
	}

	private List<String> missingOrganisationChecklist(KycCase kycCase, List<KycSubject> subjects) {
		List<String> missing = new ArrayList<>();
		KycSubject organisation = subjects.stream()
				.filter(subject -> subject.getSubjectType() == KycSubjectType.ORGANISATION)
				.findFirst().orElse(null);
		if (organisation == null) {
			missing.add("ORGANISATION_SUBJECT_MISSING");
		} else {
			missing.addAll(missingDocumentTypes(kycCase, organisation, ORGANISATION_DOCUMENTS));
		}

		List<CustomerKeyPerson> persons = kycCase.getCustomer().getKeyPersons();
		if (persons.isEmpty()) return missing;
		BigDecimal highestShare = persons.stream()
				.map(CustomerKeyPerson::getOwnershipPercentage)
				.filter(Objects::nonNull)
				.max(BigDecimal::compareTo)
				.orElse(BigDecimal.ZERO);
		if (highestShare.compareTo(BigDecimal.ZERO) <= 0) {
			missing.add("KEY_PERSON_OWNERSHIP_REQUIRED");
			return missing;
		}
		for (CustomerKeyPerson person : persons) {
			BigDecimal ownership = person.getOwnershipPercentage();
			if (ownership == null || highestShare.compareTo(ownership) != 0) continue;
			KycSubject subject = subjects.stream()
					.filter(item -> item.getSubjectType() == KycSubjectType.KEY_PERSON
							&& person.getPersonId().equals(item.getSourceEntityId()))
					.findFirst().orElse(null);
			if (subject == null) {
				missing.add("KEY_PERSON_SUBJECT_MISSING:" + person.getPersonId());
			} else {
				missing.addAll(missingDocumentTypes(kycCase, subject, KEY_PERSON_DOCUMENTS));
			}
		}
		return missing;
	}

	private List<String> missingDocumentTypes(KycCase kycCase, KycSubject subject, List<String> types) {
		List<CustomerDocument> documents = documentRepository
				.findByKycCase_IdAndKycSubject_IdOrderByUploadedAtDesc(kycCase.getId(), subject.getId());
		return types.stream()
				.filter(type -> documents.stream().noneMatch(document ->
						type.equalsIgnoreCase(document.getType())
								&& DOCUMENT_VERIFIED.equalsIgnoreCase(document.getStatus())))
				.map(type -> subject.getId() + ":DOCUMENT_REQUIRED:" + type)
				.toList();
	}

	private boolean isOrganisationHybrid(KycCase kycCase) {
		return "ORGANISATION".equals(kycCase.getCustomerType())
				&& kycCase.getVerificationMode() == KycVerificationMode.HYBRID;
	}

	private boolean manualComplete(KycCase kycCase, KycSubject subject) {
		return missingManualDocuments(kycCase, subject).isEmpty();
	}

	private List<String> missingManualDocuments(KycCase kycCase, KycSubject subject) {
		List<CustomerDocument> documents = documentRepository
				.findByKycCase_IdAndKycSubject_IdOrderByUploadedAtDesc(kycCase.getId(), subject.getId());
		List<CustomerDocument> manualDocuments = documents.stream()
				.filter(document -> !LIVE_PHOTO.equalsIgnoreCase(document.getType()))
				.toList();
		List<String> missing = new ArrayList<>();
		if (manualDocuments.isEmpty() && (subject.getSubjectType() == KycSubjectType.CUSTOMER
				|| subject.getSubjectType() == KycSubjectType.ORGANISATION)) {
			missing.add(subject.getId() + ":NO_DOCUMENTS_UPLOADED");
		}
		// Every uploaded document must be reviewed; beneficial owners and
		// signatories do not require a document when none was uploaded.
		for (CustomerDocument document : manualDocuments) {
			if (!DOCUMENT_VERIFIED.equalsIgnoreCase(document.getStatus())) {
				missing.add(subject.getId() + ":DOCUMENT_NOT_VERIFIED:" + document.getId());
			}
		}
		return missing;
	}

	private boolean livePhotoComplete(KycCase kycCase, KycSubject subject) {
		return documentRepository.findByKycCase_IdAndKycSubject_IdOrderByUploadedAtDesc(
				kycCase.getId(), subject.getId()).stream()
				.anyMatch(document -> LIVE_PHOTO.equalsIgnoreCase(document.getType())
						&& ("Pending".equalsIgnoreCase(document.getStatus())
								|| DOCUMENT_VERIFIED.equalsIgnoreCase(document.getStatus())));
	}

	private boolean aadhaarOtpComplete(KycCase kycCase, KycSubject subject) {
		return digilockerRepository.existsByKycCase_IdAndSubject_IdAndStatus(
				kycCase.getId(), subject.getId(), "VERIFIED")
				|| aadhaarRepository.existsByKycCase_IdAndSubject_IdAndStatus(
				kycCase.getId(), subject.getId(), "OTP_VERIFIED"
		);
	}

	private void linkUnassignedDocuments(String customerId, KycCase kycCase, KycSubject mainSubject) {
		List<CustomerDocument> documents = documentRepository
				.findByCustomer_IdAndKycCaseIsNullOrderByUploadedAtDesc(customerId);
		List<CustomerDocument> linkableDocuments = documents.stream()
				.filter(document -> !LIVE_PHOTO.equalsIgnoreCase(document.getType()))
				.filter(document -> kycCase.getCustomer().getCreatedAt() == null
						|| !document.getUploadedAt().isBefore(kycCase.getCustomer().getCreatedAt()))
				.toList();
		for (CustomerDocument document : linkableDocuments) {
			KycSubject subject = mainSubject;
			String reference = document.getReference();
			if (reference != null && reference.startsWith("KEY_PERSON:")) {
				String personId = reference.substring("KEY_PERSON:".length());
				subject = subjectRepository.findByKycCase_IdOrderByCreatedAtAsc(kycCase.getId()).stream()
						.filter(item -> item.getSubjectType() == KycSubjectType.KEY_PERSON
								&& personId.equals(item.getSourceEntityId()))
						.findFirst()
						.orElseThrow(() -> new KycWorkflowException("The uploaded key-person document has no matching KYC subject"));
			}
			document.setKycCase(kycCase);
			document.setKycSubject(subject);
			document.setSubjectType(subject.getSubjectType().name());
		}
		documentRepository.saveAll(linkableDocuments);
	}

	private KycConsent requireConsent(
			String caseId,
			String subjectId,
			String consentId,
			String expectedType) {
		KycConsent consent = consentRepository.findByIdAndKycCase_IdAndSubject_Id(
				consentId, caseId, subjectId
		).orElseThrow(() -> new KycWorkflowException("Valid consent was not found"));
		if (!expectedType.equals(consent.getConsentType())
				|| !Boolean.TRUE.equals(consent.getGranted())
				|| consent.getRevokedAt() != null
				|| (consent.getExpiresAt() != null && consent.getExpiresAt().isBefore(LocalDateTime.now()))) {
			throw new KycWorkflowException("Consent is invalid, expired or not valid for " + expectedType);
		}
		return consent;
	}

	private String ckycIdentifier(KycCase kycCase, KycSubject subject, String idType) {
		if ("CKYC".equals(idType)) {
			return ckycRepository
					.findFirstByKycCase_IdAndSubject_IdAndCkycNumberIsNotNullOrderByCreatedAtDesc(
							kycCase.getId(), subject.getId()
					)
					.map(KycCkycRecord::getCkycNumber)
					.orElseThrow(() -> new KycWorkflowException("No CKYC number is stored for this subject"));
		}
		if (subject.getSubjectType() == KycSubjectType.CUSTOMER
				|| subject.getSubjectType() == KycSubjectType.ORGANISATION) {
			return required(kycCase.getCustomer().getPan(), "PAN");
		}
		if (subject.getSubjectType() == KycSubjectType.AUTHORISED_SIGNATORY) {
			return signatoryRepository.findById(subject.getSourceEntityId())
					.map(CustomerAuthSignatory::getPan)
					.filter(value -> !value.isBlank())
					.orElseThrow(() -> new KycWorkflowException("PAN is not available for this signatory"));
		}
		if (subject.getSubjectType() == KycSubjectType.KEY_PERSON) {
			return kycCase.getCustomer().getKeyPersons().stream()
					.filter(person -> person.getPersonId().equals(subject.getSourceEntityId()))
					.map(CustomerKeyPerson::getPan)
					.filter(value -> value != null && !value.isBlank())
					.findFirst().orElseThrow(() -> new KycWorkflowException("PAN is not available for this key person"));
		}
		return kycCase.getCustomer().getBeneficialOwners().stream()
				.filter(owner -> owner.getId().equals(subject.getSourceEntityId()))
				.map(CustomerBeneficialOwner::getPanOrId)
				.filter(value -> value != null && !value.isBlank())
				.findFirst()
				.orElseThrow(() -> new KycWorkflowException("PAN or identifier is not available for this beneficial owner"));
	}

	private String aadhaarReference(KycCase kycCase, KycSubject subject) {
		if (subject.getSubjectType() == KycSubjectType.CUSTOMER) {
			String aadhaar = required(kycCase.getCustomer().getAadhaar(), "Aadhaar reference");
			if ("N/A".equalsIgnoreCase(aadhaar)) {
				throw new KycWorkflowException("Aadhaar verification is not available for this customer");
			}
			return aadhaar;
		}
		if (subject.getSubjectType() == KycSubjectType.AUTHORISED_SIGNATORY) {
			return signatoryRepository.findById(subject.getSourceEntityId())
					.map(CustomerAuthSignatory::getAadhaarReference)
					.filter(value -> !value.isBlank())
					.orElseThrow(() -> new KycWorkflowException("Aadhaar reference is not available for this signatory"));
		}
		if (subject.getSubjectType() == KycSubjectType.KEY_PERSON) {
			return kycCase.getCustomer().getKeyPersons().stream()
					.filter(person -> person.getPersonId().equals(subject.getSourceEntityId()))
					.map(CustomerKeyPerson::getAadhaar)
					.filter(value -> value != null && value.matches("[0-9]{12}"))
					.findFirst().orElseThrow(() -> new KycWorkflowException(
							"Full Aadhaar is not available for this key person"));
		}
		throw new KycWorkflowException("Aadhaar OTP is supported only for individuals, key people and authorised signatories");
	}

	private KycCaseResponse response(KycCase kycCase) {
		List<KycCaseResponse.KycSubjectResponse> subjects = subjectRepository
				.findByKycCase_IdOrderByCreatedAtAsc(kycCase.getId()).stream()
				.map(subject -> {
					KycCkycRecord ckyc = ckycRepository
							.findFirstByKycCase_IdAndSubject_IdOrderByCreatedAtDesc(
									kycCase.getId(), subject.getId()
							).orElse(null);
					KycAadhaarTransaction aadhaar = aadhaarRepository
							.findFirstByKycCase_IdAndSubject_IdOrderByCreatedAtDesc(
									kycCase.getId(), subject.getId()
							).orElse(null);
					KycFaceTransaction face = faceRepository
							.findFirstByKycCase_IdAndSubject_IdOrderByCreatedAtDesc(
									kycCase.getId(), subject.getId()
							).orElse(null);
					return new KycCaseResponse.KycSubjectResponse(
							subject.getId(),
							subject.getSubjectType().name(),
							subject.getSourceEntityId(),
							subject.getDisplayName(),
							subject.getDesignation(),
							subject.getStatus().name(),
							subject.getVersion(),
							manualComplete(kycCase, subject),
							ckyc == null ? "NOT_STARTED" : ckycStatus(ckyc),
							ckyc == null ? null : mask(ckyc.getCkycNumber()),
							digilockerRepository.existsByKycCase_IdAndSubject_IdAndStatus(
									kycCase.getId(), subject.getId(), "VERIFIED")
									? "DIGILOCKER_VERIFIED" : aadhaar == null ? "NOT_STARTED" : aadhaar.getStatus(),
							face == null ? "NOT_STARTED" : face.getStatus()
					);
				})
				.toList();
		return new KycCaseResponse(
				kycCase.getId(),
				kycCase.getCustomer().getId(),
				kycCase.getCustomerType(),
				kycCase.getStatus().name(),
				kycCase.getVerificationMode().name(),
				completedVia(kycCase),
				kycCase.getCurrentStage(),
				kycCase.getActive(),
				kycCase.getReviewerNotes(),
				kycCase.getSubmittedAt(),
				kycCase.getSubmittedBy(),
				kycCase.getVerifiedAt(),
				kycCase.getVerifiedBy(),
				kycCase.getRejectedAt(),
				kycCase.getRejectedBy(),
				kycCase.getRejectionCode(),
				kycCase.getRejectionReason(),
				kycCase.getVersion(),
				subjects,
				missingRequirements(kycCase)
		);
	}

	private void ensureKeyPersonSubjects(KycCase kycCase) {
		List<KycSubject> existing = subjectRepository.findByKycCase_IdOrderByCreatedAtAsc(kycCase.getId());
		for (CustomerKeyPerson person : kycCase.getCustomer().getKeyPersons()) {
			boolean present = existing.stream().anyMatch(subject ->
				subject.getSubjectType() == KycSubjectType.KEY_PERSON
					&& person.getPersonId().equals(subject.getSourceEntityId()));
			if (!present) {
				KycSubject added = subjectRepository.save(newSubject(kycCase, KycSubjectType.KEY_PERSON,
						person.getPersonId(), person.getName(), person.getDesignation(), LocalDateTime.now()));
				existing = new ArrayList<>(existing);
				existing.add(added);
			}
		}
	}

	private KycSubject newSubject(
			KycCase kycCase,
			KycSubjectType type,
			String sourceEntityId,
			String displayName,
			String designation,
			LocalDateTime now) {
		KycSubject subject = new KycSubject();
		subject.setId(id("SUB-"));
		subject.setKycCase(kycCase);
		subject.setSubjectType(type);
		subject.setSourceEntityId(sourceEntityId);
		subject.setDisplayName(required(displayName, "subject display name"));
		subject.setDesignation(trimToNull(designation));
		subject.setStatus(KycSubjectStatus.PENDING);
		subject.setCreatedAt(now);
		return subject;
	}

	private void setSubjectStatus(KycCase kycCase, KycSubjectStatus status) {
		List<KycSubject> subjects = subjectRepository.findByKycCase_IdOrderByCreatedAtAsc(kycCase.getId());
		for (KycSubject subject : subjects) {
			subject.setStatus(status);
			subject.setUpdatedAt(LocalDateTime.now());
			if (subject.getSubjectType() == KycSubjectType.BENEFICIAL_OWNER) {
				kycCase.getCustomer().getBeneficialOwners().stream()
						.filter(owner -> Objects.equals(owner.getId(), subject.getSourceEntityId()))
						.findFirst()
						.ifPresent(owner -> owner.setKycStatus(status.name()));
			} else if (subject.getSubjectType() == KycSubjectType.KEY_PERSON) {
				kycCase.getCustomer().getKeyPersons().stream()
						.filter(person -> Objects.equals(person.getPersonId(), subject.getSourceEntityId()))
						.findFirst().ifPresent(person -> person.setKycStatus(status.name()));
			} else if (subject.getSubjectType() == KycSubjectType.AUTHORISED_SIGNATORY) {
				signatoryRepository.findById(subject.getSourceEntityId()).ifPresent(signatory -> {
					signatory.setKycStatus(status.name());
					signatoryRepository.save(signatory);
				});
			}
		}
		subjectRepository.saveAll(subjects);
	}

	private void updateCustomerSummary(KycCase kycCase, String status, String remarks, String actor) {
		Customer customer = kycCase.getCustomer();
		customer.setKycStatus(status);
		customer.setKycVerificationDate("Verified".equals(status) ? LocalDate.now() : null);
		customer.setKycVerificationSource(completionSource(kycCase));
		if ("Verified".equals(status)) {
			String reference = subjectRepository.findByKycCase_IdOrderByCreatedAtAsc(kycCase.getId())
					.stream()
					.map(subject -> ckycRepository
							.findFirstByKycCase_IdAndSubject_IdAndCkycNumberIsNotNullOrderByCreatedAtDesc(
									kycCase.getId(), subject.getId()
							)
							.map(KycCkycRecord::getCkycNumber)
							.orElse(null))
					.filter(Objects::nonNull)
					.findFirst()
					.orElse(null);
			customer.setKycReferenceNumber(reference);
		}
		customer.setKycRemarks(coalesce(remarks, kycCase.getReviewerNotes()));
		customer.setUpdatedAt(LocalDateTime.now());
		customer.setUpdatedBy(actor(actor));
		customerRepository.save(customer);
	}

	private void audit(
			KycCase kycCase,
			KycSubject subject,
			String eventType,
			String oldStatus,
			String newStatus,
			String actor,
			String providerReference) {
		KycAudit audit = new KycAudit();
		audit.setId(id("AUD-"));
		audit.setKycCase(kycCase);
		audit.setSubject(subject);
		audit.setEventType(eventType);
		audit.setOldStatus(oldStatus);
		audit.setNewStatus(newStatus);
		audit.setActorId(actor(actor));
		audit.setEventAt(LocalDateTime.now());
		audit.setProviderReference(providerReference);
		auditRepository.save(audit);
	}

	private KycCase findCase(String caseId) {
		return caseRepository.findById(caseId)
				.orElseThrow(() -> new KycCaseNotFoundException(caseId));
	}

	private KycSubject findSubject(String caseId, String subjectId) {
		return subjectRepository.findByIdAndKycCase_Id(subjectId, caseId)
				.orElseThrow(() -> new KycSubjectNotFoundException(subjectId));
	}

	private Customer findCustomer(String customerId) {
		return customerRepository.findById(customerId)
				.orElseThrow(() -> new CustomerNotFoundException(customerId));
	}

	private void ensureEditable(KycCase kycCase) {
		if (!Boolean.TRUE.equals(kycCase.getActive())
				|| (kycCase.getStatus() != KycCaseStatus.PENDING
						&& kycCase.getStatus() != KycCaseStatus.IN_REVIEW)) {
			throw new KycWorkflowException("KYC case is not editable in status " + kycCase.getStatus());
		}
	}

	private void checkVersion(KycCase kycCase, Long expectedVersion) {
		if (expectedVersion != null && !Objects.equals(expectedVersion, kycCase.getVersion())) {
			throw new KycWorkflowException("KYC case was changed by another request; refresh and retry");
		}
	}

	private void touch(KycCase kycCase, String actor) {
		kycCase.setUpdatedAt(LocalDateTime.now());
		kycCase.setUpdatedBy(actor(actor));
	}

	private KycVerificationMode parseMode(String value) {
		if (value != null && !value.isBlank()
				&& !KycVerificationMode.HYBRID.name().equals(value.trim().toUpperCase(Locale.ROOT))) {
			throw new KycWorkflowException("New KYC cases must use HYBRID verification");
		}
		return KycVerificationMode.HYBRID;
	}

	private String customerType(Customer customer) {
		return "Organisation".equalsIgnoreCase(customer.getType()) ? "ORGANISATION" : "INDIVIDUAL";
	}

	private boolean belongsToCurrentCustomer(KycCase kycCase, Customer customer) {
		return customerType(customer).equals(kycCase.getCustomerType())
				&& (customer.getCreatedAt() == null || kycCase.getCreatedAt() == null
						|| !kycCase.getCreatedAt().isBefore(customer.getCreatedAt()));
	}

	private String completedVia(KycCase kycCase) {
		List<KycSubject> subjects = subjectRepository.findByKycCase_IdOrderByCreatedAtAsc(kycCase.getId());
		if (subjects.isEmpty()) {
			return null;
		}
		boolean manual = subjects.stream().allMatch(subject -> manualComplete(kycCase, subject));
		List<CustomerKeyPerson> keyPersons = isOrganisationHybrid(kycCase)
				? kycCase.getCustomer().getKeyPersons() : List.of();
		boolean aadhaarEkyc;
		if (!keyPersons.isEmpty()) {
			aadhaarEkyc = keyPersons.stream().allMatch(person -> subjects.stream()
					.filter(subject -> subject.getSubjectType() == KycSubjectType.KEY_PERSON
							&& person.getPersonId().equals(subject.getSourceEntityId()))
					.anyMatch(subject -> aadhaarOtpComplete(kycCase, subject)
							&& livePhotoComplete(kycCase, subject)));
		} else if (isOrganisationHybrid(kycCase)) {
			aadhaarEkyc = subjects.stream()
					.filter(subject -> subject.getSubjectType() == KycSubjectType.AUTHORISED_SIGNATORY)
					.anyMatch(subject -> aadhaarOtpComplete(kycCase, subject)
							&& livePhotoComplete(kycCase, subject));
		} else {
			aadhaarEkyc = subjects.stream().allMatch(subject -> aadhaarOtpComplete(kycCase, subject));
		}
		boolean ckyc = subjects.stream().allMatch(subject -> ckycRepository
				.existsByKycCase_IdAndSubject_IdAndMatchStatus(kycCase.getId(), subject.getId(), "MATCHED"));

		return switch (kycCase.getVerificationMode()) {
			case MANUAL -> manual ? "MANUAL" : null;
			case CKYC -> ckyc ? "CKYC" : null;
			case AADHAAR_EKYC -> aadhaarEkyc ? "AADHAAR_EKYC" : null;
			case HYBRID -> manual && aadhaarEkyc ? "MANUAL_AND_AADHAAR_EKYC" : null;
		};
	}

	private String completionSource(KycCase kycCase) {
		String completedVia = completedVia(kycCase);
		if (completedVia == null) {
			return null;
		}
		return switch (completedVia) {
			case "MANUAL" -> "Manual";
			case "CKYC" -> "CKYC";
			case "AADHAAR_EKYC" -> "Aadhaar eKYC";
			case "MANUAL_AND_AADHAAR_EKYC" -> "Manual + Aadhaar eKYC";
			default -> throw new IllegalStateException("Unsupported KYC completion route: " + completedVia);
		};
	}

	private String recordType(KycSubject subject) {
		return subject.getSubjectType() == KycSubjectType.ORGANISATION ? "LEGAL_ENTITY" : "INDIVIDUAL";
	}

	private String ckycStatus(KycCkycRecord record) {
		if ("MATCHED".equals(record.getMatchStatus()) || "MISMATCH".equals(record.getMatchStatus())
				|| "PARTIAL_MATCH".equals(record.getMatchStatus())) {
			return record.getMatchStatus();
		}
		if (!"NOT_STARTED".equals(record.getDownloadStatus())) {
			return record.getDownloadStatus();
		}
		if (!"NOT_STARTED".equals(record.getUploadStatus())) {
			return record.getUploadStatus();
		}
		return record.getSearchStatus();
	}

	private KycProviderResponse providerResponse(
			String operation,
			String status,
			String transactionId,
			String providerReference,
			String maskedValue,
			LocalDateTime expiresAt) {
		return new KycProviderResponse(
				operation, status, transactionId, providerReference, maskedValue, expiresAt
		);
	}

	private String id(String prefix) {
		return prefix + UUID.randomUUID().toString().replace("-", "");
	}

	private String actor(String value) {
		return value == null || value.isBlank() ? "SYSTEM" : value;
	}

	private String required(String value, String field) {
		if (value == null || value.isBlank()) {
			throw new KycWorkflowException(field + " is required");
		}
		return value.trim();
	}

	private String trimToNull(String value) {
		return value == null || value.isBlank() ? null : value.trim();
	}

	private String upperOrNull(String value) {
		String normalized = trimToNull(value);
		return normalized == null ? null : normalized.toUpperCase(Locale.ROOT);
	}

	private String lowerOrNull(String value) {
		String normalized = trimToNull(value);
		return normalized == null ? null : normalized.toLowerCase(Locale.ROOT);
	}

	private String coalesce(String preferred, String fallback) {
		String normalized = trimToNull(preferred);
		return normalized == null ? fallback : normalized;
	}

	private String limit(String value, int maxLength) {
		return value == null || value.length() <= maxLength ? value : value.substring(0, maxLength);
	}

	private String last4(String value) {
		if (value == null || value.isBlank()) {
			return null;
		}
		String digits = value.replaceAll("\\D", "");
		return digits.length() <= 4 ? digits : digits.substring(digits.length() - 4);
	}

	private String mask(String value) {
		if (value == null || value.isBlank()) {
			return null;
		}
		String trimmed = value.trim();
		return trimmed.length() <= 4 ? "****" : "*".repeat(trimmed.length() - 4) + trimmed.substring(trimmed.length() - 4);
	}
}
