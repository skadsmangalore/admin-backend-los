package com.los.kycServiceImpl;

import com.los.LosCustomerApplication;
import com.los.customerEntity.Customer;
import com.los.customerEntity.CustomerKeyPerson;
import com.los.customerEntity.CustomerBeneficialOwner;
import com.los.customerEntity.CustomerDocument;
import com.los.customerRequest.CustomerDocumentReviewRequest;
import com.los.customerRepository.CustomerDocumentRepository;
import com.los.customerRepository.CustomerRepository;
import com.los.customerService.CustomerDocumentService;
import com.los.documentMaster.DocumentMasterRepository;
import com.los.documentMaster.DocumentMaster;
import com.los.customerPortalRequest.CustomerPortalRequests;
import com.los.customerPortalService.CustomerPortalOnboardingService;
import com.los.kycEntity.KycCase;
import com.los.kycEntity.CustomerAuthSignatory;
import com.los.kycEntity.KycCaseStatus;
import com.los.kycEntity.KycAadhaarTransaction;
import com.los.kycEntity.KycConsent;
import com.los.kycEntity.KycFaceTransaction;
import com.los.kycEntity.KycSubject;
import com.los.kycEntity.KycSubjectStatus;
import com.los.kycEntity.KycSubjectType;
import com.los.kycEntity.KycVerificationMode;
import com.los.kycException.KycWorkflowException;
import com.los.kycException.KycCaseNotFoundException;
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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.MockMakers;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.TimeZone;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class KycServiceImplTest {
	@Mock(mockMaker = MockMakers.SUBCLASS) private CustomerRepository customerRepository;
	@Mock(mockMaker = MockMakers.SUBCLASS) private CustomerDocumentRepository documentRepository;
	@Mock(mockMaker = MockMakers.SUBCLASS) private CustomerDocumentService documentService;
	@Mock(mockMaker = MockMakers.SUBCLASS) private DocumentMasterRepository documentMasterRepository;
	@Mock(mockMaker = MockMakers.SUBCLASS) private KycCaseRepository caseRepository;
	@Mock(mockMaker = MockMakers.SUBCLASS) private KycSubjectRepository subjectRepository;
	@Mock(mockMaker = MockMakers.SUBCLASS) private KycConsentRepository consentRepository;
	@Mock(mockMaker = MockMakers.SUBCLASS) private KycCkycRepository ckycRepository;
	@Mock(mockMaker = MockMakers.SUBCLASS) private KycAadhaarTransactionRepository aadhaarRepository;
	@Mock(mockMaker = MockMakers.SUBCLASS) private KycDigilockerSessionRepository digilockerRepository;
	@Mock(mockMaker = MockMakers.SUBCLASS) private KycFaceTransactionRepository faceRepository;
	@Mock(mockMaker = MockMakers.SUBCLASS) private KycAuditRepository auditRepository;
	@Mock(mockMaker = MockMakers.SUBCLASS) private CustomerAuthSignatoryRepository signatoryRepository;
	@Mock(mockMaker = MockMakers.SUBCLASS) private CkycProvider ckycProvider;
	@Mock(mockMaker = MockMakers.SUBCLASS) private AadhaarEkycProvider aadhaarProvider;
	@Mock(mockMaker = MockMakers.SUBCLASS) private FaceVerificationProvider faceProvider;
	@Mock(mockMaker = MockMakers.SUBCLASS) private CustomerPortalOnboardingService portalOnboardingService;

	private KycServiceImpl service;
	private Customer customer;
	private final List<KycSubject> subjects = new ArrayList<>();

	@BeforeEach
	void setUp() {
		service = new KycServiceImpl(
				customerRepository,
				documentRepository,
				documentService,
				documentMasterRepository,
				caseRepository,
				subjectRepository,
				consentRepository,
				ckycRepository,
				aadhaarRepository,
				digilockerRepository,
				faceRepository,
				auditRepository,
				signatoryRepository,
				ckycProvider,
				aadhaarProvider,
				faceProvider,
				portalOnboardingService
		);

		customer = new Customer();
		customer.setId("C000901");
		customer.setType("Individual");
		customer.setDisplayName("Test Customer");
		customer.setPan("ABCDE1234F");
		customer.setAadhaar("123456789012");
		customer.setKycStatus("Pending");

		lenient().when(customerRepository.findById(customer.getId())).thenReturn(Optional.of(customer));
		lenient().when(caseRepository.findFirstByCustomer_IdAndActiveTrueOrderByCreatedAtDesc(customer.getId()))
				.thenReturn(Optional.empty());
		lenient().when(caseRepository.saveAndFlush(any(KycCase.class))).thenAnswer(invocation -> {
			KycCase value = invocation.getArgument(0);
			value.setVersion(0L);
			return value;
		});
		lenient().when(caseRepository.save(any(KycCase.class))).thenAnswer(invocation -> invocation.getArgument(0));
		lenient().when(subjectRepository.save(any(KycSubject.class))).thenAnswer(invocation -> {
			KycSubject value = invocation.getArgument(0);
			value.setVersion(0L);
			subjects.add(value);
			return value;
		});
		lenient().when(subjectRepository.findByKycCase_IdOrderByCreatedAtAsc(anyString()))
				.thenAnswer(invocation -> List.copyOf(subjects));
		lenient().when(documentRepository.findByCustomer_IdAndKycCaseIsNullOrderByUploadedAtDesc(customer.getId()))
				.thenReturn(List.of());
		lenient().when(signatoryRepository.findByCustomer_IdAndActiveTrueOrderByFullNameAsc(customer.getId()))
				.thenReturn(List.of());
		lenient().when(ckycRepository.findFirstByKycCase_IdAndSubject_IdOrderByCreatedAtDesc(anyString(), anyString()))
				.thenReturn(Optional.empty());
		lenient().when(aadhaarRepository.findFirstByKycCase_IdAndSubject_IdOrderByCreatedAtDesc(anyString(), anyString()))
				.thenReturn(Optional.empty());
		lenient().when(faceRepository.findFirstByKycCase_IdAndSubject_IdOrderByCreatedAtDesc(anyString(), anyString()))
				.thenReturn(Optional.empty());
	}

	@Test
	void currentCaseIgnoresCaseFromBeforeCustomerWasImported() {
		customer.setCreatedAt(LocalDateTime.of(2026, 10, 27, 14, 56));
		KycCase staleCase = new KycCase();
		staleCase.setId("KYC-OLD");
		staleCase.setCustomer(customer);
		staleCase.setCustomerType("INDIVIDUAL");
		staleCase.setCreatedAt(LocalDateTime.of(2026, 10, 26, 14, 39));
		when(caseRepository.findFirstByCustomer_IdOrderByCreatedAtDesc(customer.getId()))
				.thenReturn(Optional.of(staleCase));

		assertThrows(KycCaseNotFoundException.class, () -> service.currentCase(customer.getId()));
	}

	@Test
	void syncsExistingUnlinkedCustomerDocumentsIntoActiveManualKyc() {
		KycCase kycCase = caseWithMainSubject(KycCaseStatus.PENDING);
		CustomerDocument identity = uploadedDocument("DOC-OLD", "Pending");
		identity.setType("Identity Proof");
		CustomerDocument photo = photoDocument("DOC-PHOTO");
		when(caseRepository.findById(kycCase.getId())).thenReturn(Optional.of(kycCase));
		when(documentRepository.findByCustomer_IdAndKycCaseIsNullOrderByUploadedAtDesc(customer.getId()))
				.thenReturn(List.of(identity, photo));

		service.syncUnassignedDocuments(kycCase.getId());

		assertEquals(kycCase, identity.getKycCase());
		assertEquals(subjects.get(0), identity.getKycSubject());
		assertEquals("CUSTOMER", identity.getSubjectType());
		assertNull(photo.getKycCase());
		verify(documentRepository).saveAll(List.of(identity));
	}

	@Test
	void doesNotLinkDocumentsFromBeforeTheImportedCustomerWasCreated() {
		customer.setCreatedAt(LocalDateTime.of(2026, 10, 27, 14, 56));
		KycCase kycCase = caseWithMainSubject(KycCaseStatus.PENDING);
		CustomerDocument oldDocument = uploadedDocument("DOC-PREVIOUS-CUSTOMER", "Pending");
		oldDocument.setType("Identity Proof");
		oldDocument.setUploadedAt(customer.getCreatedAt().minusDays(1));
		CustomerDocument newDocument = uploadedDocument("DOC-IMPORTED-CUSTOMER", "Pending");
		newDocument.setType("Identity Proof");
		newDocument.setUploadedAt(customer.getCreatedAt().plusMinutes(1));
		when(caseRepository.findById(kycCase.getId())).thenReturn(Optional.of(kycCase));
		when(documentRepository.findByCustomer_IdAndKycCaseIsNullOrderByUploadedAtDesc(customer.getId()))
				.thenReturn(List.of(oldDocument, newDocument));

		service.syncUnassignedDocuments(kycCase.getId());

		assertNull(oldDocument.getKycCase());
		assertEquals(kycCase, newDocument.getKycCase());
	}

	@Test
	void doesNotSyncUnlinkedDocumentsIntoCompletedKycCase() {
		KycCase kycCase = caseWithMainSubject(KycCaseStatus.VERIFIED);
		kycCase.setActive(false);
		when(caseRepository.findById(kycCase.getId())).thenReturn(Optional.of(kycCase));

		service.syncUnassignedDocuments(kycCase.getId());

		verify(documentRepository, never())
				.findByCustomer_IdAndKycCaseIsNullOrderByUploadedAtDesc(anyString());
	}

	@Test
	void aadhaarOtpRequestAndVerificationUseProviderResult() {
		KycCase kycCase = otpReadyCase();
		when(aadhaarProvider.requestOtp(any())).thenReturn(
				new AadhaarEkycProvider.OtpRequestResult(
						"provider-transaction-1", "******4321", LocalDateTime.now().plusMinutes(5), "OK"));
		when(aadhaarRepository.save(any(KycAadhaarTransaction.class)))
				.thenAnswer(invocation -> invocation.getArgument(0));

		var requested = service.requestAadhaarOtp(kycCase.getId(),
				new KycRequests.AadhaarOtpRequest("SUB-TEST-1", "CON-TEST-1"), "reviewer-1");

		assertEquals("OTP_REQUESTED", requested.status());
		assertEquals("******4321", requested.maskedValue());
		org.mockito.ArgumentCaptor<KycAadhaarTransaction> saved =
				org.mockito.ArgumentCaptor.forClass(KycAadhaarTransaction.class);
		verify(aadhaarRepository).save(saved.capture());
		KycAadhaarTransaction transaction = saved.getValue();
		when(aadhaarRepository.findByIdAndKycCase_IdAndSubject_Id(
				transaction.getId(), kycCase.getId(), "SUB-TEST-1"))
				.thenReturn(Optional.of(transaction));
		when(aadhaarRepository.findFirstByKycCase_IdAndSubject_IdOrderByCreatedAtDesc(
				kycCase.getId(), "SUB-TEST-1"))
				.thenReturn(Optional.of(transaction));
		when(aadhaarProvider.verifyOtp(any())).thenReturn(
				new AadhaarEkycProvider.OtpVerifyResult(true, "uid-token-1", "OK"));

		var verified = service.verifyAadhaarOtp(kycCase.getId(),
				new KycRequests.AadhaarOtpVerify("SUB-TEST-1", transaction.getId(), "123456"),
				"reviewer-1");

		assertEquals("OTP_VERIFIED", verified.status());
		assertEquals("uid-token-1", transaction.getUidReference());
	}

	@Test
	void aadhaarOtpRequestRejectsProviderResultWithoutTransactionOrFutureExpiry() {
		KycCase kycCase = otpReadyCase();
		when(aadhaarProvider.requestOtp(any())).thenReturn(
				new AadhaarEkycProvider.OtpRequestResult("", "******1234", LocalDateTime.now().plusMinutes(5), "OK")
		);

		KycWorkflowException error = assertThrows(KycWorkflowException.class,
				() -> service.requestAadhaarOtp(kycCase.getId(),
						new KycRequests.AadhaarOtpRequest("SUB-TEST-1", "CON-TEST-1"), "reviewer-1"));

		assertTrue(error.getMessage().contains("invalid OTP request result"));
		verify(aadhaarRepository, never()).save(any(KycAadhaarTransaction.class));
	}

	@Test
	void aadhaarOtpRequestHonoursCooldown() {
		KycCase kycCase = otpReadyCase();
		KycAadhaarTransaction previous = new KycAadhaarTransaction();
		previous.setRequestedAt(LocalDateTime.now().minusSeconds(10));
		when(aadhaarRepository.findFirstByKycCase_IdAndSubject_IdOrderByCreatedAtDesc(
				kycCase.getId(), "SUB-TEST-1")).thenReturn(Optional.of(previous));

		KycWorkflowException error = assertThrows(KycWorkflowException.class,
				() -> service.requestAadhaarOtp(kycCase.getId(),
						new KycRequests.AadhaarOtpRequest("SUB-TEST-1", "CON-TEST-1"), "reviewer-1"));

		assertTrue(error.getMessage().contains("Wait 60 seconds"));
		verify(aadhaarProvider, never()).requestOtp(any());
	}

	@Test
	void aadhaarOtpCanBeRequestedAfterCooldownWhenDeployedHostUsesUtc() throws Exception {
		TimeZone originalZone = TimeZone.getDefault();
		String originalZoneProperty = System.getProperty("user.timezone");
		ZoneId businessZone = ZoneId.of("Asia/Kolkata");
		try {
			System.setProperty("user.timezone", "UTC");
			TimeZone.setDefault(TimeZone.getTimeZone("UTC"));
			try {
				var configure = LosCustomerApplication.class.getDeclaredMethod("configureBusinessTimeZone");
				configure.setAccessible(true);
				configure.invoke(null);
			} catch (NoSuchMethodException ignored) {
				// Before the fix, startup has no clock configuration and remains on UTC.
			}

			KycCase kycCase = otpReadyCase();
			KycAadhaarTransaction previous = new KycAadhaarTransaction();
			previous.setRequestedAt(LocalDateTime.now(businessZone).minusMinutes(10));
			when(aadhaarRepository.findFirstByKycCase_IdAndSubject_IdOrderByCreatedAtDesc(
					kycCase.getId(), "SUB-TEST-1")).thenReturn(Optional.of(previous));
			when(aadhaarProvider.requestOtp(any())).thenReturn(
					new AadhaarEkycProvider.OtpRequestResult(
							"provider-new-transaction", "******4321",
							LocalDateTime.now(businessZone).plusMinutes(5), "OK"));
			when(aadhaarRepository.save(any(KycAadhaarTransaction.class)))
					.thenAnswer(invocation -> invocation.getArgument(0));

			var requested = service.requestAadhaarOtp(kycCase.getId(),
					new KycRequests.AadhaarOtpRequest("SUB-TEST-1", "CON-TEST-1"), "reviewer-1");

			assertEquals("OTP_REQUESTED", requested.status());
			assertEquals(businessZone, ZoneId.systemDefault());
		} finally {
			if (originalZoneProperty == null) System.clearProperty("user.timezone");
			else System.setProperty("user.timezone", originalZoneProperty);
			TimeZone.setDefault(originalZone);
		}
	}

	@Test
	void aadhaarOtpRequestHonoursHourlyLimit() {
		KycCase kycCase = otpReadyCase();
		when(aadhaarRepository.countByKycCase_IdAndSubject_IdAndRequestedAtAfter(
				anyString(), anyString(), any(LocalDateTime.class))).thenReturn(5L);

		KycWorkflowException error = assertThrows(KycWorkflowException.class,
				() -> service.requestAadhaarOtp(kycCase.getId(),
						new KycRequests.AadhaarOtpRequest("SUB-TEST-1", "CON-TEST-1"), "reviewer-1"));

		assertTrue(error.getMessage().contains("request limit reached"));
		verify(aadhaarProvider, never()).requestOtp(any());
	}

	@Test
	void aadhaarOtpCannotBeRequestedAgainAfterVerification() {
		KycCase kycCase = otpReadyCase();
		when(aadhaarRepository.existsByKycCase_IdAndSubject_IdAndStatus(
				kycCase.getId(), "SUB-TEST-1", "OTP_VERIFIED")).thenReturn(true);

		KycWorkflowException error = assertThrows(KycWorkflowException.class,
				() -> service.requestAadhaarOtp(kycCase.getId(),
						new KycRequests.AadhaarOtpRequest("SUB-TEST-1", "CON-TEST-1"), "reviewer-1"));

		assertEquals("Aadhaar OTP is already verified for this KYC subject", error.getMessage());
		verify(aadhaarProvider, never()).requestOtp(any());
	}

	@Test
	void aadhaarOtpVerifyRejectsSupersededTransaction() {
		KycCase kycCase = caseWithMainSubject(KycCaseStatus.PENDING);
		when(caseRepository.findById(kycCase.getId())).thenReturn(Optional.of(kycCase));
		when(subjectRepository.findByIdAndKycCase_Id("SUB-TEST-1", kycCase.getId()))
				.thenReturn(Optional.of(subjects.getFirst()));
		KycAadhaarTransaction previous = new KycAadhaarTransaction();
		previous.setId("ADH-OLD");
		KycAadhaarTransaction latest = new KycAadhaarTransaction();
		latest.setId("ADH-NEW");
		when(aadhaarRepository.findByIdAndKycCase_IdAndSubject_Id(
				"ADH-OLD", kycCase.getId(), "SUB-TEST-1")).thenReturn(Optional.of(previous));
		when(aadhaarRepository.findFirstByKycCase_IdAndSubject_IdOrderByCreatedAtDesc(
				kycCase.getId(), "SUB-TEST-1")).thenReturn(Optional.of(latest));

		KycWorkflowException error = assertThrows(KycWorkflowException.class,
				() -> service.verifyAadhaarOtp(kycCase.getId(),
						new KycRequests.AadhaarOtpVerify("SUB-TEST-1", "ADH-OLD", "123456"), "reviewer-1"));

		assertTrue(error.getMessage().contains("replaced by a newer request"));
		verify(aadhaarProvider, never()).verifyOtp(any());
	}

	@Test
	void aadhaarOtpVerifyRequiresProviderIdentityReference() {
		KycCase kycCase = caseWithMainSubject(KycCaseStatus.PENDING);
		when(caseRepository.findById(kycCase.getId())).thenReturn(Optional.of(kycCase));
		when(subjectRepository.findByIdAndKycCase_Id("SUB-TEST-1", kycCase.getId()))
				.thenReturn(Optional.of(subjects.getFirst()));
		KycAadhaarTransaction transaction = new KycAadhaarTransaction();
		transaction.setId("ADH-1");
		transaction.setStatus("OTP_REQUESTED");
		transaction.setProviderTransactionId("provider-1");
		transaction.setExpiresAt(LocalDateTime.now().plusMinutes(5));
		transaction.setAttemptCount(0);
		when(aadhaarRepository.findByIdAndKycCase_IdAndSubject_Id(
				"ADH-1", kycCase.getId(), "SUB-TEST-1")).thenReturn(Optional.of(transaction));
		when(aadhaarRepository.findFirstByKycCase_IdAndSubject_IdOrderByCreatedAtDesc(
				kycCase.getId(), "SUB-TEST-1")).thenReturn(Optional.of(transaction));
		when(aadhaarProvider.verifyOtp(any())).thenReturn(
				new AadhaarEkycProvider.OtpVerifyResult(true, null, "OK"));

		KycWorkflowException error = assertThrows(KycWorkflowException.class,
				() -> service.verifyAadhaarOtp(kycCase.getId(),
						new KycRequests.AadhaarOtpVerify("SUB-TEST-1", "ADH-1", "123456"), "reviewer-1"));

		assertTrue(error.getMessage().contains("invalid OTP verification result"));
		verify(aadhaarRepository, never()).save(any(KycAadhaarTransaction.class));
	}

	private KycCase otpReadyCase() {
		KycCase kycCase = caseWithMainSubject(KycCaseStatus.PENDING);
		when(caseRepository.findById(kycCase.getId())).thenReturn(Optional.of(kycCase));
		when(subjectRepository.findByIdAndKycCase_Id("SUB-TEST-1", kycCase.getId()))
				.thenReturn(Optional.of(subjects.getFirst()));
		KycConsent consent = new KycConsent();
		consent.setId("CON-TEST-1");
		consent.setConsentType("AADHAAR_OTP");
		consent.setGranted(true);
		lenient().when(consentRepository.findByIdAndKycCase_IdAndSubject_Id(
				"CON-TEST-1", kycCase.getId(), "SUB-TEST-1")).thenReturn(Optional.of(consent));
		return kycCase;
	}

	@Test
	void createsIndividualKycCaseAndMainSubject() {
		KycCaseResponse response = service.createCase(
				customer.getId(), new KycRequests.CreateCase("HYBRID"), "reviewer-1"
		);

		assertEquals("PENDING", response.status());
		assertEquals("HYBRID", response.verificationMode());
		assertEquals(1, response.subjects().size());
		assertEquals("CUSTOMER", response.subjects().getFirst().subjectType());
		assertEquals("Pending", customer.getKycStatus());
	}

	@Test
	void creatingCaseDoesNotEraseLegacyInReviewCustomerStatus() {
		customer.setKycStatus("In Review");

		KycCaseResponse response = service.createCase(
				customer.getId(), new KycRequests.CreateCase("HYBRID"), "reviewer-1"
		);

		assertEquals("PENDING", response.status());
		assertEquals("In Review", customer.getKycStatus());
	}

	@Test
	void customerCreationUploadCannotCountAsKycCameraCapture() {
		CustomerDocument preExistingPhoto = photoDocument("DOC-PREEXISTING-PHOTO");
		when(documentRepository.findByCustomer_IdAndKycCaseIsNullOrderByUploadedAtDesc(customer.getId()))
				.thenReturn(List.of(preExistingPhoto));

		service.createCase(customer.getId(), new KycRequests.CreateCase("HYBRID"), "reviewer-1");

		assertNull(preExistingPhoto.getKycCase());
		assertNull(preExistingPhoto.getKycSubject());
	}

	@Test
	void individualCanApproveWithOneVerifiedUploadedDocumentAndAadhaarOtp() {
		KycCase kycCase = caseWithMainSubject(KycCaseStatus.PENDING);
		kycCase.setVerificationMode(KycVerificationMode.HYBRID);
		CustomerDocument document = uploadedDocument("DOC-ONE", "Verified");
		when(caseRepository.findById(kycCase.getId())).thenReturn(Optional.of(kycCase));
		when(documentRepository.findByKycCase_IdAndKycSubject_IdOrderByUploadedAtDesc(
				kycCase.getId(), "SUB-TEST-1")).thenReturn(List.of(document, photoDocument("DOC-PHOTO-1")));
		when(aadhaarRepository.existsByKycCase_IdAndSubject_IdAndStatus(
				kycCase.getId(), "SUB-TEST-1", "OTP_VERIFIED")).thenReturn(true);

		KycCaseResponse response = service.approve(
				kycCase.getId(), new KycRequests.Approve(0L), "approver-1");

		assertEquals("VERIFIED", response.status());
		assertEquals("Verified", customer.getKycStatus());
		assertTrue(response.missingRequirements().isEmpty());
	}

	@Test
	void hybridIndividualNeedsCameraPhotoEvenAfterOtpAndManualDocumentVerification() {
		KycCase kycCase = caseWithMainSubject(KycCaseStatus.PENDING);
		kycCase.setVerificationMode(KycVerificationMode.HYBRID);
		when(caseRepository.findById(kycCase.getId())).thenReturn(Optional.of(kycCase));
		when(documentRepository.findByKycCase_IdAndKycSubject_IdOrderByUploadedAtDesc(
				kycCase.getId(), "SUB-TEST-1"))
				.thenReturn(List.of(uploadedDocument("DOC-MAIN-1", "Verified")));
		when(aadhaarRepository.existsByKycCase_IdAndSubject_IdAndStatus(
				kycCase.getId(), "SUB-TEST-1", "OTP_VERIFIED")).thenReturn(true);

		assertTrue(service.getCase(kycCase.getId()).missingRequirements()
				.contains("SUB-TEST-1:LIVE_PHOTO_REQUIRED"));
	}

	@Test
	void pendingCameraPhotoIsEnoughForCaptureButNotForManualDocumentVerification() {
		KycCase kycCase = caseWithMainSubject(KycCaseStatus.PENDING);
		kycCase.setVerificationMode(KycVerificationMode.HYBRID);
		when(caseRepository.findById(kycCase.getId())).thenReturn(Optional.of(kycCase));
		when(documentRepository.findByKycCase_IdAndKycSubject_IdOrderByUploadedAtDesc(
				kycCase.getId(), "SUB-TEST-1"))
				.thenReturn(List.of(photoDocument("DOC-PHOTO-1")));
		when(aadhaarRepository.existsByKycCase_IdAndSubject_IdAndStatus(
				kycCase.getId(), "SUB-TEST-1", "OTP_VERIFIED")).thenReturn(true);

		var requirements = service.getCase(kycCase.getId()).missingRequirements();
		assertTrue(requirements.contains("SUB-TEST-1:NO_DOCUMENTS_UPLOADED"));
		assertFalse(requirements.stream().anyMatch(value -> value.contains("DOCUMENT_NOT_VERIFIED:DOC-PHOTO-1")));
		assertFalse(requirements.contains("SUB-TEST-1:LIVE_PHOTO_REQUIRED"));
	}

	@Test
	void cameraPhotoUploadRequiresVerifiedOtpAndCaptureConsentAndLinksToSubject() {
		KycCase kycCase = otpReadyCase();
		MockMultipartFile file = new MockMultipartFile("file", "camera.jpg", "image/jpeg",
				new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 0x01});
		when(aadhaarRepository.existsByKycCase_IdAndSubject_IdAndStatus(
				kycCase.getId(), "SUB-TEST-1", "OTP_VERIFIED")).thenReturn(true);
		KycConsent consent = new KycConsent();
		consent.setId("CON-PHOTO-1");
		consent.setConsentType("FACE_CAPTURE");
		consent.setGranted(true);
		when(consentRepository.findByIdAndKycCase_IdAndSubject_Id(
				"CON-PHOTO-1", kycCase.getId(), "SUB-TEST-1")).thenReturn(Optional.of(consent));
		CustomerDocument document = uploadedDocument("DOC-PHOTO-1", "Pending");
		document.setCustomer(customer);
		document.setType("LIVE_PHOTO");
		when(documentService.upload(customer.getId(), "LIVE_PHOTO", "CON-PHOTO-1", file, "reviewer-1"))
				.thenReturn(com.los.customerResponse.CustomerDocumentResponse.from(document));
		when(documentRepository.findByIdAndCustomer_Id(document.getId(), customer.getId()))
				.thenReturn(Optional.of(document));
		when(documentRepository.saveAndFlush(document)).thenReturn(document);

		var response = service.uploadDocument(kycCase.getId(), "SUB-TEST-1", "LIVE_PHOTO",
				"CON-PHOTO-1", file, "reviewer-1");

		assertEquals("Pending", response.status());
		assertEquals(kycCase.getId(), response.kycCaseId());
		assertEquals("SUB-TEST-1", response.subjectId());
		assertEquals("CUSTOMER", response.subjectType());
	}

	@Test
	void cameraPhotoCannotBeUploadedBeforeAadhaarOtp() {
		KycCase kycCase = otpReadyCase();
		MockMultipartFile file = new MockMultipartFile("file", "camera.jpg", "image/jpeg",
				new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 0x01});

		assertThrows(KycWorkflowException.class, () -> service.uploadDocument(
				kycCase.getId(), "SUB-TEST-1", "LIVE_PHOTO", "CON-PHOTO-1", file, "reviewer-1"));
		assertThrows(KycWorkflowException.class, () -> service.uploadDocument(
				kycCase.getId(), "SUB-TEST-1", " LIVE_PHOTO ", "CON-PHOTO-1", file, "reviewer-1"));
		verify(documentService, never()).upload(anyString(), anyString(), anyString(), any(), anyString());
	}

	@Test
	void individualCannotApproveWithoutAnyUploadedDocument() {
		KycCase kycCase = caseWithMainSubject(KycCaseStatus.PENDING);
		kycCase.setVerificationMode(KycVerificationMode.HYBRID);
		when(caseRepository.findById(kycCase.getId())).thenReturn(Optional.of(kycCase));
		when(aadhaarRepository.existsByKycCase_IdAndSubject_IdAndStatus(
				kycCase.getId(), "SUB-TEST-1", "OTP_VERIFIED")).thenReturn(true);

		KycWorkflowException error = assertThrows(KycWorkflowException.class,
				() -> service.approve(kycCase.getId(),
						new KycRequests.Approve(0L), "approver-1"));

		assertTrue(error.getMessage().contains("SUB-TEST-1:NO_DOCUMENTS_UPLOADED"));
	}

	@Test
	void individualCanEnterReviewWithUnverifiedDocumentButCannotApprove() {
		KycCase kycCase = caseWithMainSubject(KycCaseStatus.PENDING);
		kycCase.setVerificationMode(KycVerificationMode.HYBRID);
		CustomerDocument first = uploadedDocument("DOC-1", "Verified");
		CustomerDocument second = uploadedDocument("DOC-2", "Pending");
		when(caseRepository.findById(kycCase.getId())).thenReturn(Optional.of(kycCase));
		when(documentRepository.findByKycCase_IdAndKycSubject_IdOrderByUploadedAtDesc(
				kycCase.getId(), "SUB-TEST-1")).thenReturn(List.of(first, second, photoDocument("DOC-PHOTO-1")));
		when(aadhaarRepository.existsByKycCase_IdAndSubject_IdAndStatus(
				kycCase.getId(), "SUB-TEST-1", "OTP_VERIFIED")).thenReturn(true);

		KycCaseResponse review = service.submit(kycCase.getId(), 0L, "reviewer-1");
		assertEquals("IN_REVIEW", review.status());
		assertEquals("In Review", customer.getKycStatus());
		assertTrue(review.missingRequirements().contains("SUB-TEST-1:DOCUMENT_NOT_VERIFIED:DOC-2"));

		KycWorkflowException error = assertThrows(KycWorkflowException.class,
				() -> service.approve(kycCase.getId(), new KycRequests.Approve(0L), "approver-1"));
		assertTrue(error.getMessage().contains("SUB-TEST-1:DOCUMENT_NOT_VERIFIED:DOC-2"));

		second.setStatus("Verified");
		assertTrue(service.getCase(kycCase.getId()).missingRequirements().isEmpty());
	}

	@Test
	void organisationNeedsFourEntityDocumentsAndSignatoryPhotoButNoOwnerDocument() {
		KycCase kycCase = organisationCaseWithSubjects(1);
		List<CustomerDocument> organisationDocuments = new ArrayList<>();
		when(caseRepository.findById(kycCase.getId())).thenReturn(Optional.of(kycCase));
		when(documentRepository.findByKycCase_IdAndKycSubject_IdOrderByUploadedAtDesc(
				anyString(), anyString())).thenAnswer(call ->
				"SUB-TEST-1".equals(call.getArgument(1)) ? organisationDocuments
						: "SUB-SIGN-1".equals(call.getArgument(1))
								? List.of(photoDocument("DOC-SIGN-PHOTO")) : List.of());
		when(aadhaarRepository.existsByKycCase_IdAndSubject_IdAndStatus(
				anyString(), anyString(), anyString())).thenAnswer(call ->
				"SUB-SIGN-1".equals(call.getArgument(1)));

		assertTrue(service.getCase(kycCase.getId()).missingRequirements()
				.contains("SUB-TEST-1:NO_DOCUMENTS_UPLOADED"));

		organisationDocuments.add(uploadedDocument("DOC-ORG-1", "Verified"));
		assertTrue(service.getCase(kycCase.getId()).missingRequirements()
				.contains("SUB-TEST-1:DOCUMENT_REQUIRED:GST Registration Certificate"));
		organisationDocuments.clear();
		organisationDocuments.addAll(verifiedOrganisationDocuments());
		assertTrue(service.getCase(kycCase.getId()).missingRequirements().isEmpty());
	}

	@Test
	void organisationChecklistHandlesKeyPersonWithoutOwnershipPercentage() {
		KycCase kycCase = organisationCaseWithSubjects(0);
		CustomerKeyPerson highest = new CustomerKeyPerson();
		highest.setPersonId("KP-1");
		highest.setOwnershipPercentage(new BigDecimal("70"));
		CustomerKeyPerson unspecified = new CustomerKeyPerson();
		unspecified.setPersonId("KP-2");
		customer.getKeyPersons().addAll(List.of(highest, unspecified));
		KycSubject highestSubject = new KycSubject();
		highestSubject.setId("SUB-KP-1");
		highestSubject.setKycCase(kycCase);
		highestSubject.setSubjectType(KycSubjectType.KEY_PERSON);
		highestSubject.setSourceEntityId(highest.getPersonId());
		highestSubject.setStatus(KycSubjectStatus.PENDING);
		subjects.add(highestSubject);
		KycSubject unspecifiedSubject = new KycSubject();
		unspecifiedSubject.setId("SUB-KP-2");
		unspecifiedSubject.setKycCase(kycCase);
		unspecifiedSubject.setSubjectType(KycSubjectType.KEY_PERSON);
		unspecifiedSubject.setSourceEntityId(unspecified.getPersonId());
		unspecifiedSubject.setStatus(KycSubjectStatus.PENDING);
		subjects.add(unspecifiedSubject);
		when(caseRepository.findById(kycCase.getId())).thenReturn(Optional.of(kycCase));

		List<String> missing = service.getCase(kycCase.getId()).missingRequirements();

		assertTrue(missing.contains("SUB-KP-1:DOCUMENT_REQUIRED:Income Proof"));
		assertFalse(missing.contains("KEY_PERSON_OWNERSHIP_REQUIRED"));
		assertFalse(missing.stream().anyMatch(value -> value.startsWith("SUB-KP-2:DOCUMENT_REQUIRED:")));
	}

	@Test
	void refusesNonHybridKycCaseCreation() {
		KycWorkflowException exception = assertThrows(
				KycWorkflowException.class,
				() -> service.createCase(
						customer.getId(), new KycRequests.CreateCase("MANUAL"), "reviewer-1"
				)
		);

		assertEquals("New KYC cases must use HYBRID verification", exception.getMessage());
	}

	@Test
	void refusesApprovalWhenUploadedDocumentIsNotVerified() {
		KycCase kycCase = caseWithMainSubject(KycCaseStatus.PENDING);
		when(caseRepository.findById(kycCase.getId())).thenReturn(Optional.of(kycCase));
		when(documentRepository.findByKycCase_IdAndKycSubject_IdOrderByUploadedAtDesc(
				kycCase.getId(), "SUB-TEST-1"))
				.thenReturn(List.of(uploadedDocument("DOC-PENDING-1", "Pending")));

		KycWorkflowException exception = assertThrows(
				KycWorkflowException.class,
				() -> service.approve(kycCase.getId(), new KycRequests.Approve(0L), "approver-1")
		);

		assertEquals(
				"KYC requirements are incomplete: " + subjects.getFirst().getId()
						+ ":DOCUMENT_NOT_VERIFIED:DOC-PENDING-1",
				exception.getMessage()
		);
	}

	@Test
	void cannotSubmitAnAlreadySubmittedCaseAgain() {
		KycCase kycCase = caseWithMainSubject(KycCaseStatus.IN_REVIEW);
		when(caseRepository.findById(kycCase.getId())).thenReturn(Optional.of(kycCase));

		KycWorkflowException error = assertThrows(KycWorkflowException.class,
				() -> service.submit(kycCase.getId(), 0L, "reviewer-1"));

		assertEquals("Only a PENDING KYC case can be submitted", error.getMessage());
		verify(caseRepository, never()).save(any(KycCase.class));
	}

	@Test
	void rejectedCaseCannotReviewDocumentsUntilReopened() {
		KycCase kycCase = caseWithMainSubject(KycCaseStatus.REJECTED);
		when(caseRepository.findById(kycCase.getId())).thenReturn(Optional.of(kycCase));

		assertThrows(KycWorkflowException.class, () -> service.reviewDocument(
				kycCase.getId(), "SUB-TEST-1", "DOC-1",
				new CustomerDocumentReviewRequest("Verified", null), "reviewer-1"));
		verify(documentService, never()).review(anyString(), anyString(), any(), anyString());
	}

	@Test
	void reopeningRejectedCaseRestoresPendingWorkflow() {
		KycCase kycCase = caseWithMainSubject(KycCaseStatus.REJECTED);
		when(caseRepository.findById(kycCase.getId())).thenReturn(Optional.of(kycCase));

		KycCaseResponse response = service.reopen(
				kycCase.getId(), new KycRequests.Reopen(null, 0L), "reviewer-1");

		assertEquals("PENDING", response.status());
		assertEquals("DOCUMENTS", response.currentStage());
		assertEquals("Pending", customer.getKycStatus());
	}

	@Test
	void inactivePendingCaseCannotBeApproved() {
		KycCase kycCase = caseWithMainSubject(KycCaseStatus.PENDING);
		kycCase.setActive(false);
		when(caseRepository.findById(kycCase.getId())).thenReturn(Optional.of(kycCase));

		KycWorkflowException error = assertThrows(KycWorkflowException.class,
				() -> service.approve(kycCase.getId(),
						new KycRequests.Approve(0L), "approver-1"));

		assertEquals("An inactive KYC case cannot be approved", error.getMessage());
	}

	@Test
	void caseWithoutSubjectsCannotBeApproved() {
		KycCase kycCase = caseWithMainSubject(KycCaseStatus.PENDING);
		subjects.clear();
		when(caseRepository.findById(kycCase.getId())).thenReturn(Optional.of(kycCase));

		KycWorkflowException error = assertThrows(KycWorkflowException.class,
				() -> service.approve(kycCase.getId(),
						new KycRequests.Approve(0L), "approver-1"));

		assertEquals("KYC requirements are incomplete: NO_KYC_SUBJECTS", error.getMessage());
	}

	@Test
	void hybridCompletionSummaryRequiresEverySubjectToComplete() {
		KycCase kycCase = caseWithMainSubject(KycCaseStatus.PENDING);
		kycCase.setVerificationMode(KycVerificationMode.HYBRID);
		KycSubject second = new KycSubject();
		second.setId("SUB-TEST-2");
		second.setKycCase(kycCase);
		second.setSubjectType(KycSubjectType.AUTHORISED_SIGNATORY);
		second.setStatus(KycSubjectStatus.PENDING);
		second.setCreatedAt(LocalDateTime.now());
		subjects.add(second);
		when(caseRepository.findById(kycCase.getId())).thenReturn(Optional.of(kycCase));
		mockVerifiedMainDocument(kycCase);
		when(aadhaarRepository.existsByKycCase_IdAndSubject_IdAndStatus(
				anyString(), anyString(), anyString()))
				.thenAnswer(invocation -> "SUB-TEST-1".equals(invocation.getArgument(1)));

		KycCaseResponse response = service.getCase(kycCase.getId());

		assertNull(response.completedVia());
		assertTrue(response.missingRequirements().stream().anyMatch(value -> value.contains("SUB-TEST-2")));
	}

	@Test
	void approvesOnlyAfterUploadedDocumentsAreVerified() {
		KycCase kycCase = caseWithMainSubject(KycCaseStatus.IN_REVIEW);
		when(caseRepository.findById(kycCase.getId())).thenReturn(Optional.of(kycCase));
		mockVerifiedMainDocument(kycCase);
		when(ckycRepository
				.findFirstByKycCase_IdAndSubject_IdAndCkycNumberIsNotNullOrderByCreatedAtDesc(
						anyString(), anyString()))
				.thenReturn(Optional.empty());

		KycCaseResponse response = service.approve(
				kycCase.getId(), new KycRequests.Approve(0L), "approver-1"
		);

		assertEquals("VERIFIED", response.status());
		assertFalse(response.active());
		assertEquals("Verified", customer.getKycStatus());
		assertEquals("MANUAL", response.completedVia());
		assertEquals("Manual", customer.getKycVerificationSource());
		assertNull(customer.getKycReferenceNumber());
	}

	@Test
	void hybridCaseDoesNotTreatCkycMatchAsIdentityVerificationForApproval() {
		KycCase kycCase = caseWithMainSubject(KycCaseStatus.PENDING);
		kycCase.setVerificationMode(KycVerificationMode.HYBRID);
		when(caseRepository.findById(kycCase.getId())).thenReturn(Optional.of(kycCase));
		mockVerifiedMainDocument(kycCase);
		when(ckycRepository.existsByKycCase_IdAndSubject_IdAndMatchStatus(
				anyString(), anyString(), anyString()))
				.thenReturn(true);

		KycWorkflowException exception = assertThrows(
				KycWorkflowException.class,
				() -> service.approve(kycCase.getId(), new KycRequests.Approve(0L), "approver-1")
		);

		assertEquals(
				"KYC requirements are incomplete: " + subjects.getFirst().getId()
						+ ":AADHAAR_EKYC_INCOMPLETE",
				exception.getMessage()
		);
		verify(portalOnboardingService, never()).start(anyString(), any(), anyString());
	}

	@Test
	void hybridCaseCannotApproveWithOnlyManualVerification() {
		KycCase kycCase = caseWithMainSubject(KycCaseStatus.PENDING);
		kycCase.setVerificationMode(KycVerificationMode.HYBRID);
		when(caseRepository.findById(kycCase.getId())).thenReturn(Optional.of(kycCase));
		mockVerifiedMainDocument(kycCase);

		KycWorkflowException exception = assertThrows(
				KycWorkflowException.class,
				() -> service.approve(kycCase.getId(), new KycRequests.Approve(0L), "approver-1")
		);

		assertEquals(
				"KYC requirements are incomplete: " + subjects.getFirst().getId()
						+ ":AADHAAR_EKYC_INCOMPLETE",
				exception.getMessage()
		);
	}

	@Test
	void hybridCaseCannotApproveWithOnlyAadhaarOtp() {
		KycCase kycCase = caseWithMainSubject(KycCaseStatus.PENDING);
		kycCase.setVerificationMode(KycVerificationMode.HYBRID);
		when(caseRepository.findById(kycCase.getId())).thenReturn(Optional.of(kycCase));
		when(aadhaarRepository.existsByKycCase_IdAndSubject_IdAndStatus(
				anyString(), anyString(), anyString()))
				.thenReturn(true);

		KycWorkflowException exception = assertThrows(
				KycWorkflowException.class,
				() -> service.approve(kycCase.getId(), new KycRequests.Approve(0L), "approver-1")
		);

		assertEquals(
				"KYC requirements are incomplete: " + subjects.getFirst().getId()
						+ ":NO_DOCUMENTS_UPLOADED, SUB-TEST-1:LIVE_PHOTO_REQUIRED",
				exception.getMessage()
		);
	}

	@Test
	void hybridCaseCanSubmitAfterManualDocumentsAndAadhaarOtpWithoutFace() {
		KycCase kycCase = caseWithMainSubject(KycCaseStatus.PENDING);
		kycCase.setVerificationMode(KycVerificationMode.HYBRID);
		when(caseRepository.findById(kycCase.getId())).thenReturn(Optional.of(kycCase));
		mockVerifiedMainDocument(kycCase);
		when(aadhaarRepository.existsByKycCase_IdAndSubject_IdAndStatus(
				anyString(), anyString(), anyString()))
				.thenReturn(true);

		KycCaseResponse response = service.submit(kycCase.getId(), 0L, "reviewer-1");

		assertEquals("IN_REVIEW", response.status());
		assertEquals("MANUAL_AND_AADHAAR_EKYC", response.completedVia());
		assertEquals("NOT_STARTED", response.subjects().getFirst().faceStatus());
		assertEquals("Manual + Aadhaar eKYC", customer.getKycVerificationSource());
		verify(faceRepository, never()).existsByKycCase_IdAndSubject_IdAndStatus(
				anyString(), anyString(), anyString());
	}

	@Test
	void approvalStartsPasswordSetupWithCustomerIdAndNoAccountNumber() {
		KycCase kycCase = caseWithMainSubject(KycCaseStatus.PENDING);
		kycCase.setVerificationMode(KycVerificationMode.HYBRID);
		when(caseRepository.findById(kycCase.getId())).thenReturn(Optional.of(kycCase));
		mockVerifiedMainDocument(kycCase);
		when(aadhaarRepository.existsByKycCase_IdAndSubject_IdAndStatus(
				anyString(), anyString(), anyString()))
				.thenReturn(true);

		KycCaseResponse response = service.approve(
				kycCase.getId(), new KycRequests.Approve(0L), "approver-1"
		);

		assertEquals("VERIFIED", response.status());
		assertEquals("COMPLETE", response.currentStage());
		assertEquals("MANUAL_AND_AADHAAR_EKYC", response.completedVia());
		assertEquals("NOT_STARTED", response.subjects().getFirst().faceStatus());
		assertEquals("Verified", customer.getKycStatus());
		verify(portalOnboardingService).start(
				customer.getId(),
				new CustomerPortalRequests.StartOnboarding(customer.getId(), null, customer.getEmail()),
				"approver-1");
		verify(faceRepository, never()).existsByKycCase_IdAndSubject_IdAndStatus(
				anyString(), anyString(), anyString());
	}

	@Test
	void refusesDirectApprovalUntilManualAndAadhaarEkycAreComplete() {
		KycCase kycCase = caseWithMainSubject(KycCaseStatus.PENDING);
		kycCase.setVerificationMode(KycVerificationMode.HYBRID);
		when(caseRepository.findById(kycCase.getId())).thenReturn(Optional.of(kycCase));
		mockVerifiedMainDocument(kycCase);

		KycWorkflowException exception = assertThrows(
				KycWorkflowException.class,
				() -> service.approve(
						kycCase.getId(), new KycRequests.Approve(0L), "approver-1"
				)
		);

		assertEquals(
				"KYC requirements are incomplete: " + subjects.getFirst().getId()
						+ ":AADHAAR_EKYC_INCOMPLETE",
				exception.getMessage()
		);
	}

	@Test
	void organisationHybridAcceptsOneVerifiedSignatoryOtp() {
		KycCase kycCase = organisationCaseWithSubjects(2);
		CustomerBeneficialOwner owner = new CustomerBeneficialOwner();
		owner.setId("BEN-1");
		customer.getBeneficialOwners().add(owner);
		CustomerAuthSignatory verifiedSignatory = new CustomerAuthSignatory();
		verifiedSignatory.setId("SIG-2");
		when(signatoryRepository.findById(anyString()))
				.thenAnswer(call -> "SIG-2".equals(call.getArgument(0))
						? Optional.of(verifiedSignatory) : Optional.empty());
		when(caseRepository.findById(kycCase.getId())).thenReturn(Optional.of(kycCase));
		when(documentRepository.findByKycCase_IdAndKycSubject_IdOrderByUploadedAtDesc(
				anyString(), anyString())).thenAnswer(call ->
				"SUB-TEST-1".equals(call.getArgument(1))
						? verifiedOrganisationDocuments()
						: "SUB-SIGN-2".equals(call.getArgument(1))
								? List.of(photoDocument("DOC-SIGN-PHOTO")) : List.of());
		when(aadhaarRepository.existsByKycCase_IdAndSubject_IdAndStatus(anyString(), anyString(), anyString()))
				.thenAnswer(call -> "SUB-SIGN-2".equals(call.getArgument(1)));

		KycCaseResponse response = service.submit(kycCase.getId(), 0L, "reviewer-1");

		assertEquals("IN_REVIEW", response.status());
		assertEquals("MANUAL_AND_AADHAAR_EKYC", response.completedVia());
		assertTrue(response.missingRequirements().isEmpty());
		assertEquals("IN_REVIEW", owner.getKycStatus());
		assertEquals("IN_REVIEW", verifiedSignatory.getKycStatus());
		customer.setEmail("organisation@example.com");
		KycCaseResponse approved = service.approve(
				kycCase.getId(), new KycRequests.Approve(0L), "approver-1");
		assertEquals("VERIFIED", approved.status());
		assertEquals("MANUAL_AND_AADHAAR_EKYC", approved.completedVia());
		assertEquals("VERIFIED", owner.getKycStatus());
		assertEquals("VERIFIED", verifiedSignatory.getKycStatus());
		verify(portalOnboardingService).start(
				customer.getId(),
				new CustomerPortalRequests.StartOnboarding(customer.getId(), null, "organisation@example.com"),
				"approver-1");
		verify(aadhaarRepository, never()).existsByKycCase_IdAndSubject_IdAndStatus(
				kycCase.getId(), "SUB-TEST-1", "OTP_VERIFIED");
		verify(aadhaarRepository, never()).existsByKycCase_IdAndSubject_IdAndStatus(
				kycCase.getId(), "SUB-OWNER-1", "OTP_VERIFIED");
	}

	@Test
	void organisationRequiresPhotoOfTheSameSignatoryWhoCompletedOtp() {
		KycCase kycCase = organisationCaseWithSubjects(2);
		when(caseRepository.findById(kycCase.getId())).thenReturn(Optional.of(kycCase));
		when(documentRepository.findByKycCase_IdAndKycSubject_IdOrderByUploadedAtDesc(
				anyString(), anyString())).thenAnswer(call ->
				"SUB-TEST-1".equals(call.getArgument(1))
						? verifiedOrganisationDocuments()
						: "SUB-SIGN-1".equals(call.getArgument(1))
								? List.of(photoDocument("DOC-WRONG-SIGNATORY")) : List.of());
		when(aadhaarRepository.existsByKycCase_IdAndSubject_IdAndStatus(
				anyString(), anyString(), anyString()))
				.thenAnswer(call -> "SUB-SIGN-2".equals(call.getArgument(1)));

		assertTrue(service.getCase(kycCase.getId()).missingRequirements()
				.contains("AUTHORISED_SIGNATORY:LIVE_PHOTO_REQUIRED"));
	}

	@Test
	void organisationHybridCannotApproveWithoutAnAuthorisedSignatory() {
		KycCase kycCase = organisationCaseWithSubjects(0);
		when(caseRepository.findById(kycCase.getId())).thenReturn(Optional.of(kycCase));
		mockVerifiedMainDocument(kycCase);

		KycWorkflowException error = assertThrows(KycWorkflowException.class,
				() -> service.approve(kycCase.getId(),
						new KycRequests.Approve(0L), "approver-1"));

		assertTrue(error.getMessage().contains("AUTHORISED_SIGNATORY_REQUIRED"));
	}

	@Test
	void organisationHybridNeedsOtpFromAtLeastOneSignatoryForApproval() {
		KycCase kycCase = organisationCaseWithSubjects(2);
		when(caseRepository.findById(kycCase.getId())).thenReturn(Optional.of(kycCase));
		mockVerifiedMainDocument(kycCase);

		KycWorkflowException error = assertThrows(KycWorkflowException.class,
				() -> service.approve(kycCase.getId(), new KycRequests.Approve(0L), "approver-1"));

		assertTrue(error.getMessage().contains("AUTHORISED_SIGNATORY:AADHAAR_EKYC_INCOMPLETE"));
	}

	@Test
	void organisationHybridChecksEveryUploadedBeneficialOwnerDocument() {
		KycCase kycCase = organisationCaseWithSubjects(1);
		CustomerDocument pending = uploadedDocument("DOC-OWNER-1", "Pending");
		when(caseRepository.findById(kycCase.getId())).thenReturn(Optional.of(kycCase));
		when(documentRepository.findByKycCase_IdAndKycSubject_IdOrderByUploadedAtDesc(
				anyString(), anyString()))
				.thenAnswer(call -> "SUB-OWNER-1".equals(call.getArgument(1))
						? List.of(pending)
						: "SUB-TEST-1".equals(call.getArgument(1))
						? verifiedOrganisationDocuments()
								: List.of(photoDocument("DOC-SIGN-PHOTO")));
		when(aadhaarRepository.existsByKycCase_IdAndSubject_IdAndStatus(anyString(), anyString(), anyString()))
				.thenReturn(true);

		KycCaseResponse review = service.submit(kycCase.getId(), 0L, "reviewer-1");
		assertEquals("IN_REVIEW", review.status());
		assertTrue(review.missingRequirements().contains("SUB-OWNER-1:DOCUMENT_NOT_VERIFIED:DOC-OWNER-1"));

		KycWorkflowException error = assertThrows(KycWorkflowException.class,
				() -> service.approve(kycCase.getId(), new KycRequests.Approve(0L), "approver-1"));
		assertTrue(error.getMessage().contains("SUB-OWNER-1:DOCUMENT_NOT_VERIFIED:DOC-OWNER-1"));

		pending.setStatus("Verified");
		assertTrue(service.getCase(kycCase.getId()).missingRequirements().isEmpty());
	}

	@Test
	void optionalUploadedDocumentMustBeReviewedBeforeIndividualApproval() {
		KycCase kycCase = caseWithMainSubject(KycCaseStatus.PENDING);
		kycCase.setVerificationMode(KycVerificationMode.HYBRID);
		CustomerDocument pending = new CustomerDocument();
		pending.setId("DOC-OPTIONAL");
		pending.setStatus("Pending");
		when(caseRepository.findById(kycCase.getId())).thenReturn(Optional.of(kycCase));
		when(documentRepository.findByKycCase_IdAndKycSubject_IdOrderByUploadedAtDesc(
				kycCase.getId(), "SUB-TEST-1")).thenReturn(List.of(pending));
		when(aadhaarRepository.existsByKycCase_IdAndSubject_IdAndStatus(anyString(), anyString(), anyString()))
				.thenReturn(true);

		KycWorkflowException error = assertThrows(KycWorkflowException.class,
				() -> service.approve(kycCase.getId(),
						new KycRequests.Approve(0L), "approver-1"));
		assertTrue(error.getMessage().contains("SUB-TEST-1:DOCUMENT_NOT_VERIFIED:DOC-OPTIONAL"));
	}

	@Test
	void faceStatusStoresOnlyProviderMatchedResultWithPhotoEvidence() {
		KycCase kycCase = caseWithMainSubject(KycCaseStatus.PENDING);
		KycSubject subject = subjects.getFirst();
		KycFaceTransaction transaction = new KycFaceTransaction();
		transaction.setId("FAC-1");
		transaction.setProviderTransactionId("provider-1");
		transaction.setStatus("SESSION_CREATED");
		when(caseRepository.findById(kycCase.getId())).thenReturn(Optional.of(kycCase));
		when(subjectRepository.findByIdAndKycCase_Id(subject.getId(), kycCase.getId()))
				.thenReturn(Optional.of(subject));
		when(faceRepository.findFirstByKycCase_IdAndSubject_IdOrderByCreatedAtDesc(kycCase.getId(), subject.getId()))
				.thenReturn(Optional.of(transaction));
		when(faceProvider.getVerificationResult("provider-1")).thenReturn(
				new FaceVerificationProvider.VerificationResult(
						"provider-1", "MATCHED", new BigDecimal("99.5"), new BigDecimal("98.0"),
						"documents/live-photo-1", "OK", null, LocalDateTime.now(), LocalDateTime.now()
				)
		);

		assertEquals("MATCHED", service.faceStatus(kycCase.getId(), subject.getId()).status());
		assertEquals("documents/live-photo-1", transaction.getEvidenceObjectId());
		assertEquals(new BigDecimal("99.5"), transaction.getLivenessScore());
		verify(faceRepository).save(transaction);
	}

	@Test
	void faceStatusRejectsMatchedResultWithoutStoredPhoto() {
		KycCase kycCase = caseWithMainSubject(KycCaseStatus.PENDING);
		KycSubject subject = subjects.getFirst();
		KycFaceTransaction transaction = new KycFaceTransaction();
		transaction.setProviderTransactionId("provider-1");
		transaction.setStatus("SESSION_CREATED");
		when(caseRepository.findById(kycCase.getId())).thenReturn(Optional.of(kycCase));
		when(subjectRepository.findByIdAndKycCase_Id(subject.getId(), kycCase.getId()))
				.thenReturn(Optional.of(subject));
		when(faceRepository.findFirstByKycCase_IdAndSubject_IdOrderByCreatedAtDesc(kycCase.getId(), subject.getId()))
				.thenReturn(Optional.of(transaction));
		when(faceProvider.getVerificationResult("provider-1")).thenReturn(
				new FaceVerificationProvider.VerificationResult(
						"provider-1", "MATCHED", null, null, null, "OK", null, null, null
				)
		);

		assertThrows(KycWorkflowException.class, () -> service.faceStatus(kycCase.getId(), subject.getId()));
	}

	@Test
	void organisationCaseCreatesOneKycSubjectForEachDirector() {
		customer.setType("Organisation");
		customer.setAadhaar("N/A");
		for (int i = 1; i <= 2; i++) {
			CustomerKeyPerson director = new CustomerKeyPerson();
			director.setPersonId("KP-" + i);
			director.setCustomer(customer);
			director.setName("Director " + i);
			director.setRole(i == 1 ? "DIRECTOR" : "director");
			director.setAadhaar("12345678901" + i);
			customer.getKeyPersons().add(director);
		}

		service.createCase(customer.getId(), new KycRequests.CreateCase("HYBRID"), "reviewer-1");

		assertEquals(2, subjects.stream()
				.filter(subject -> "KEY_PERSON".equals(subject.getSubjectType().name()))
				.count());
	}

	@Test
	void organisationHybridRequiresOtpAndPhotoForEveryDirector() {
		KycCase kycCase = organisationCaseWithSubjects(0);
		java.util.concurrent.atomic.AtomicBoolean secondDirectorComplete = new java.util.concurrent.atomic.AtomicBoolean();
		for (int i = 1; i <= 2; i++) {
			CustomerKeyPerson director = new CustomerKeyPerson();
			director.setPersonId("KP-" + i);
			director.setCustomer(customer);
			director.setName("Director " + i);
			director.setRole("Director");
			director.setOwnershipPercentage(new BigDecimal(i == 1 ? "70" : "30"));
			customer.getKeyPersons().add(director);
			KycSubject subject = new KycSubject();
			subject.setId("SUB-DIR-" + i);
			subject.setKycCase(kycCase);
			subject.setSubjectType(KycSubjectType.KEY_PERSON);
			subject.setSourceEntityId(director.getPersonId());
			subject.setStatus(KycSubjectStatus.PENDING);
			subject.setCreatedAt(LocalDateTime.now());
			subjects.add(subject);
		}
		when(caseRepository.findById(kycCase.getId())).thenReturn(Optional.of(kycCase));
		when(documentRepository.findByKycCase_IdAndKycSubject_IdOrderByUploadedAtDesc(
				anyString(), anyString())).thenAnswer(call -> {
			String subjectId = call.getArgument(1);
			if ("SUB-TEST-1".equals(subjectId)) return verifiedOrganisationDocuments();
			if ("SUB-DIR-1".equals(subjectId)) {
				List<CustomerDocument> documents = new ArrayList<>(verifiedKeyPersonDocuments());
				documents.add(photoDocument("DOC-DIR-1"));
				return documents;
			}
			if ("SUB-DIR-2".equals(subjectId) && secondDirectorComplete.get())
				return List.of(photoDocument("DOC-DIR-2"));
			return List.of();
		});
		when(aadhaarRepository.existsByKycCase_IdAndSubject_IdAndStatus(
				anyString(), anyString(), anyString())).thenAnswer(call ->
				"SUB-DIR-1".equals(call.getArgument(1))
					|| ("SUB-DIR-2".equals(call.getArgument(1)) && secondDirectorComplete.get()));

		List<String> missing = service.getCase(kycCase.getId()).missingRequirements();

		assertTrue(missing.contains("SUB-DIR-2:AADHAAR_EKYC_INCOMPLETE"));
		assertFalse(missing.contains("AUTHORISED_SIGNATORY_REQUIRED"));
		secondDirectorComplete.set(true);
		assertTrue(service.getCase(kycCase.getId()).missingRequirements().isEmpty());
		KycCaseResponse approved = service.approve(kycCase.getId(),
				new KycRequests.Approve(0L), "approver-1");
		assertEquals("VERIFIED", approved.status());
		assertEquals("MANUAL_AND_AADHAAR_EKYC", approved.completedVia());
		assertEquals("VERIFIED", customer.getKeyPersons().get(0).getKycStatus());
		assertEquals("VERIFIED", customer.getKeyPersons().get(1).getKycStatus());
	}

	@Test
	void syncAddsDirectorSubjectsToExistingOrganisationCase() {
		KycCase kycCase = organisationCaseWithSubjects(0);
		for (int i = 1; i <= 2; i++) {
			CustomerKeyPerson director = new CustomerKeyPerson();
			director.setPersonId("KP-" + i);
			director.setCustomer(customer);
			director.setName("Director " + i);
			director.setRole("Director");
			customer.getKeyPersons().add(director);
		}
		when(caseRepository.findById(kycCase.getId())).thenReturn(Optional.of(kycCase));

		service.syncUnassignedDocuments(kycCase.getId());
		service.syncUnassignedDocuments(kycCase.getId());

		assertEquals(2, subjects.stream()
				.filter(subject -> subject.getSubjectType() == KycSubjectType.KEY_PERSON)
				.count());
	}

	@Test
	void directorPhotoUploadLinksToThatDirectorsKycSubject() {
		KycCase kycCase = organisationCaseWithSubjects(0);
		KycSubject director = new KycSubject();
		director.setId("SUB-DIR-1");
		director.setKycCase(kycCase);
		director.setSubjectType(KycSubjectType.KEY_PERSON);
		director.setSourceEntityId("KP-1");
		director.setStatus(KycSubjectStatus.PENDING);
		subjects.add(director);
		when(caseRepository.findById(kycCase.getId())).thenReturn(Optional.of(kycCase));
		when(subjectRepository.findByIdAndKycCase_Id(director.getId(), kycCase.getId()))
				.thenReturn(Optional.of(director));
		when(aadhaarRepository.existsByKycCase_IdAndSubject_IdAndStatus(
				kycCase.getId(), director.getId(), "OTP_VERIFIED")).thenReturn(true);
		KycConsent consent = new KycConsent();
		consent.setId("CON-DIR-PHOTO");
		consent.setConsentType("FACE_CAPTURE");
		consent.setGranted(true);
		when(consentRepository.findByIdAndKycCase_IdAndSubject_Id(
				consent.getId(), kycCase.getId(), director.getId())).thenReturn(Optional.of(consent));
		MockMultipartFile file = new MockMultipartFile("file", "camera.jpg", "image/jpeg",
				new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 0x01});
		CustomerDocument document = uploadedDocument("DOC-DIR-PHOTO", "Pending");
		document.setCustomer(customer);
		document.setType("LIVE_PHOTO");
		when(documentService.upload(customer.getId(), "LIVE_PHOTO", consent.getId(), file, "reviewer-1"))
				.thenReturn(com.los.customerResponse.CustomerDocumentResponse.from(document));
		when(documentRepository.findByIdAndCustomer_Id(document.getId(), customer.getId()))
				.thenReturn(Optional.of(document));
		when(documentRepository.saveAndFlush(document)).thenReturn(document);

		service.uploadDocument(kycCase.getId(), director.getId(), "LIVE_PHOTO",
				consent.getId(), file, "reviewer-1");

		assertEquals(director, document.getKycSubject());
	}

	@Test
	void directorOtpUsesStoredAadhaarWithoutReturningItToTheBrowser() {
		KycCase kycCase = organisationCaseWithSubjects(0);
		CustomerKeyPerson director = new CustomerKeyPerson();
		director.setPersonId("KP-1");
		director.setCustomer(customer);
		director.setName("Director One");
		director.setRole("DIRECTOR");
		director.setAadhaar("123456789012");
		customer.getKeyPersons().add(director);
		KycSubject subject = new KycSubject();
		subject.setId("SUB-DIR-1");
		subject.setKycCase(kycCase);
		subject.setSubjectType(KycSubjectType.KEY_PERSON);
		subject.setSourceEntityId(director.getPersonId());
		subject.setStatus(KycSubjectStatus.PENDING);
		subjects.add(subject);
		when(caseRepository.findById(kycCase.getId())).thenReturn(Optional.of(kycCase));
		when(subjectRepository.findByIdAndKycCase_Id(subject.getId(), kycCase.getId()))
				.thenReturn(Optional.of(subject));
		KycConsent consent = new KycConsent();
		consent.setId("CON-DIR-1");
		consent.setConsentType("AADHAAR_OTP");
		consent.setGranted(true);
		when(consentRepository.findByIdAndKycCase_IdAndSubject_Id(
				consent.getId(), kycCase.getId(), subject.getId())).thenReturn(Optional.of(consent));
		when(aadhaarProvider.requestOtp(any())).thenReturn(new AadhaarEkycProvider.OtpRequestResult(
				"provider-1", "******1234", LocalDateTime.now().plusMinutes(5), "OK"));
		when(aadhaarRepository.save(any(KycAadhaarTransaction.class)))
				.thenAnswer(call -> call.getArgument(0));

		var response = service.requestAadhaarOtp(kycCase.getId(),
				new KycRequests.AadhaarOtpRequest(subject.getId(), consent.getId()), "reviewer-1");

		org.mockito.ArgumentCaptor<AadhaarEkycProvider.OtpRequestCommand> request =
				org.mockito.ArgumentCaptor.forClass(AadhaarEkycProvider.OtpRequestCommand.class);
		verify(aadhaarProvider).requestOtp(request.capture());
		assertEquals("123456789012", request.getValue().aadhaarReference());
		assertEquals("******1234", response.maskedValue());
		assertFalse(response.toString().contains("123456789012"));
	}

	private KycCase organisationCaseWithSubjects(int signatoryCount) {
		KycCase kycCase = caseWithMainSubject(KycCaseStatus.PENDING);
		customer.setType("Organisation");
		customer.setAadhaar("N/A");
		kycCase.setCustomerType("ORGANISATION");
		kycCase.setVerificationMode(KycVerificationMode.HYBRID);
		subjects.getFirst().setSubjectType(KycSubjectType.ORGANISATION);
		KycSubject owner = new KycSubject();
		owner.setId("SUB-OWNER-1");
		owner.setKycCase(kycCase);
		owner.setSubjectType(KycSubjectType.BENEFICIAL_OWNER);
		owner.setSourceEntityId("BEN-1");
		owner.setStatus(KycSubjectStatus.PENDING);
		owner.setCreatedAt(LocalDateTime.now());
		subjects.add(owner);
		for (int i = 1; i <= signatoryCount; i++) {
			KycSubject signatory = new KycSubject();
			signatory.setId("SUB-SIGN-" + i);
			signatory.setKycCase(kycCase);
			signatory.setSubjectType(KycSubjectType.AUTHORISED_SIGNATORY);
			signatory.setSourceEntityId("SIG-" + i);
			signatory.setStatus(KycSubjectStatus.PENDING);
			signatory.setCreatedAt(LocalDateTime.now());
			subjects.add(signatory);
		}
		return kycCase;
	}

	private KycCase caseWithMainSubject(KycCaseStatus status) {
		KycCase kycCase = new KycCase();
		kycCase.setId("KYC-TEST-1");
		kycCase.setCustomer(customer);
		kycCase.setCustomerType("INDIVIDUAL");
		kycCase.setStatus(status);
		kycCase.setVerificationMode(KycVerificationMode.MANUAL);
		kycCase.setCurrentStage(status == KycCaseStatus.IN_REVIEW ? "REVIEW" : "DOCUMENTS");
		kycCase.setActive(true);
		kycCase.setCreatedAt(LocalDateTime.now());
		kycCase.setCreatedBy("reviewer-1");
		kycCase.setVersion(0L);

		KycSubject subject = new KycSubject();
		subject.setId("SUB-TEST-1");
		subject.setKycCase(kycCase);
		subject.setSubjectType(KycSubjectType.CUSTOMER);
		subject.setSourceEntityId(customer.getId());
		subject.setDisplayName(customer.getDisplayName());
		subject.setStatus(status == KycCaseStatus.IN_REVIEW
				? KycSubjectStatus.IN_REVIEW
				: KycSubjectStatus.PENDING);
		subject.setCreatedAt(LocalDateTime.now());
		subject.setVersion(0L);
		subjects.add(subject);
		return kycCase;
	}

	private CustomerDocument uploadedDocument(String id, String status) {
		CustomerDocument document = new CustomerDocument();
		document.setId(id);
		document.setStatus(status);
		return document;
	}

	private List<CustomerDocument> verifiedOrganisationDocuments() {
		return List.of("ID Proof", "GST Registration Certificate", "PAN", "Address Proof").stream()
				.map(type -> {
					CustomerDocument document = uploadedDocument("DOC-ORG-" + type, "Verified");
					document.setType(type);
					return document;
				}).toList();
	}

	private List<CustomerDocument> verifiedKeyPersonDocuments() {
		return List.of("Income Proof", "Identity Proof (PAN Card)", "Identity Proof (Aadhaar Card)",
				"Photograph", "Signature").stream()
				.map(type -> {
					CustomerDocument document = uploadedDocument("DOC-KP-" + type, "Verified");
					document.setType(type);
					return document;
				}).toList();
	}

	private CustomerDocument photoDocument(String id) {
		CustomerDocument photo = uploadedDocument(id, "Pending");
		photo.setType("LIVE_PHOTO");
		return photo;
	}

	private void mockVerifiedMainDocument(KycCase kycCase) {
		when(documentRepository.findByKycCase_IdAndKycSubject_IdOrderByUploadedAtDesc(
				kycCase.getId(), "SUB-TEST-1"))
				.thenReturn(List.of(uploadedDocument("DOC-MAIN-1", "Verified"), photoDocument("DOC-PHOTO-1")));
	}

	@Test
	void aadhaarOtpRejectsLegacyProviderSessionWithoutChangingHistory() {
		KycCase kycCase = otpReadyCase();
		KycAadhaarTransaction pending = new KycAadhaarTransaction();
		pending.setId("ADH-LEGACY-1");
		pending.setStatus("PROVIDER_PENDING");
		when(aadhaarRepository.findByIdAndKycCase_IdAndSubject_Id(
				pending.getId(), kycCase.getId(), "SUB-TEST-1")).thenReturn(Optional.of(pending));
		when(aadhaarRepository.findFirstByKycCase_IdAndSubject_IdOrderByCreatedAtDesc(
				kycCase.getId(), "SUB-TEST-1")).thenReturn(Optional.of(pending));

		KycWorkflowException error = assertThrows(KycWorkflowException.class,
				() -> service.verifyAadhaarOtp(kycCase.getId(),
						new KycRequests.AadhaarOtpVerify("SUB-TEST-1", pending.getId(), "123456"), "reviewer-1"));

		assertTrue(error.getMessage().contains("Request a new Aadhaar OTP"));
		assertEquals("PROVIDER_PENDING", pending.getStatus());
		assertNull(pending.getVerifiedAt());
		verify(aadhaarProvider, never()).verifyOtp(any());
		verify(aadhaarRepository, never()).save(any());
	}

	@Test
	void providerFailureCannotMarkOtpOrCaseVerified() {
		KycCase kycCase = otpReadyCase();
		KycAadhaarTransaction pending = new KycAadhaarTransaction();
		pending.setId("ADH-TEST-1");
		pending.setStatus("OTP_REQUESTED");
		pending.setProviderTransactionId("provider-ref-1");
		pending.setExpiresAt(LocalDateTime.now().plusMinutes(5));
		pending.setAttemptCount(0);
		when(aadhaarRepository.findByIdAndKycCase_IdAndSubject_Id(
				pending.getId(), kycCase.getId(), "SUB-TEST-1")).thenReturn(Optional.of(pending));
		when(aadhaarRepository.findFirstByKycCase_IdAndSubject_IdOrderByCreatedAtDesc(
				kycCase.getId(), "SUB-TEST-1")).thenReturn(Optional.of(pending));
		when(aadhaarProvider.verifyOtp(any())).thenThrow(
				new com.los.kycException.KycProviderRequestException("Sandbox Aadhaar OTP",
						com.los.kycException.KycProviderRequestException.FailureReason.OTP_VERIFICATION_UNAVAILABLE));

		assertThrows(com.los.kycException.KycProviderRequestException.class,
				() -> service.verifyAadhaarOtp(kycCase.getId(),
						new KycRequests.AadhaarOtpVerify("SUB-TEST-1", pending.getId(), "123456"), "reviewer-1"));

		assertEquals("OTP_REQUESTED", pending.getStatus());
		assertNull(pending.getVerifiedAt());
		assertEquals(KycCaseStatus.PENDING, kycCase.getStatus());
		verify(aadhaarRepository, never()).save(any());
	}

	@Test
	void providerExpiredOtpEndsSessionEvenBeforeLocalExpiry() {
		KycCase kycCase = otpReadyCase();
		KycAadhaarTransaction transaction = pendingOtpForResponseTest(kycCase);
		when(aadhaarProvider.verifyOtp(any())).thenReturn(
				new AadhaarEkycProvider.OtpVerifyResult(false, null, "OTP_EXPIRED"));

		var response = service.verifyAadhaarOtp(kycCase.getId(),
				new KycRequests.AadhaarOtpVerify("SUB-TEST-1", transaction.getId(), "123456"), "reviewer-1");

		assertEquals("EXPIRED", response.status());
		assertEquals("EXPIRED", transaction.getStatus());
		assertEquals("OTP_EXPIRED", transaction.getProviderResponseCode());
		assertNull(transaction.getVerifiedAt());
		assertNull(transaction.getUidReference());
		verify(aadhaarRepository).save(transaction);

		var repeated = service.verifyAadhaarOtp(kycCase.getId(),
				new KycRequests.AadhaarOtpVerify("SUB-TEST-1", transaction.getId(), "123456"), "reviewer-1");
		assertEquals("EXPIRED", repeated.status());
		verify(aadhaarProvider).verifyOtp(any());
	}

	@Test
	void invalidProviderOtpCountsAnAttemptWithoutVerifyingCustomer() {
		KycCase kycCase = otpReadyCase();
		KycAadhaarTransaction transaction = pendingOtpForResponseTest(kycCase);
		when(aadhaarProvider.verifyOtp(any())).thenReturn(
				new AadhaarEkycProvider.OtpVerifyResult(false, null, "INVALID_OTP"));

		var response = service.verifyAadhaarOtp(kycCase.getId(),
				new KycRequests.AadhaarOtpVerify("SUB-TEST-1", transaction.getId(), "123456"), "reviewer-1");

		assertEquals("FAILED", response.status());
		assertEquals(1, transaction.getAttemptCount());
		assertEquals("INVALID_OTP", transaction.getProviderResponseCode());
		assertNull(transaction.getVerifiedAt());
		assertEquals(KycCaseStatus.PENDING, kycCase.getStatus());
		verify(aadhaarRepository).save(transaction);
	}

	@Test
	void listDocumentsReturnsMasterNamesAndPreservesLegacyTypes() {
		KycSubject subject = new KycSubject();
		subject.setId("SUB-1");
		when(subjectRepository.findByIdAndKycCase_Id("SUB-1", "CASE-1")).thenReturn(Optional.of(subject));
		CustomerDocument linked = new CustomerDocument();
		linked.setCustomer(customer);
		linked.setType("Additional Document");
		linked.setReference("DOCUMENT_MASTER:DM-1");
		CustomerDocument legacy = new CustomerDocument();
		legacy.setCustomer(customer);
		legacy.setType("Photograph");
		CustomerDocument missing = new CustomerDocument();
		missing.setCustomer(customer);
		missing.setType("Additional Document");
		missing.setReference("DOCUMENT_MASTER:UNKNOWN");
		when(documentRepository.findByKycCase_IdAndKycSubject_IdOrderByUploadedAtDesc("CASE-1", "SUB-1"))
				.thenReturn(List.of(linked, legacy, missing));
		DocumentMaster master = new DocumentMaster();
		master.setId("DM-1");
		master.setDocumentName("VOTER ID");
		when(documentMasterRepository.findAllById(List.of("DM-1", "UNKNOWN"))).thenReturn(List.of(master));
		var result = service.listDocuments("CASE-1", "SUB-1");
		assertEquals("VOTER ID", result.get(0).documentName());
		assertEquals("Additional Document", result.get(0).type());
		assertEquals("Photograph", result.get(1).type());
		assertNull(result.get(1).documentName());
		assertNull(result.get(2).documentName());
	}

	private KycAadhaarTransaction pendingOtpForResponseTest(KycCase kycCase) {
		KycAadhaarTransaction transaction = new KycAadhaarTransaction();
		transaction.setId("ADH-RESPONSE-1");
		transaction.setStatus("OTP_REQUESTED");
		transaction.setProviderTransactionId("1234567");
		transaction.setExpiresAt(LocalDateTime.now().plusMinutes(5));
		transaction.setAttemptCount(0);
		when(aadhaarRepository.findByIdAndKycCase_IdAndSubject_Id(
				transaction.getId(), kycCase.getId(), "SUB-TEST-1")).thenReturn(Optional.of(transaction));
		when(aadhaarRepository.findFirstByKycCase_IdAndSubject_IdOrderByCreatedAtDesc(
				kycCase.getId(), "SUB-TEST-1")).thenReturn(Optional.of(transaction));
		return transaction;
	}
}
