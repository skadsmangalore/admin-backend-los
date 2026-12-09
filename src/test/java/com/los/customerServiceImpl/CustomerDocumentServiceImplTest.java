package com.los.customerServiceImpl;

import com.los.customerEntity.Customer;
import com.los.customerEntity.CustomerDocument;
import com.los.customerEntity.CustomerKeyPerson;
import com.los.kycEntity.KycCase;
import com.los.kycEntity.KycCaseStatus;
import com.los.kycEntity.KycSubject;
import com.los.kycEntity.KycSubjectType;
import com.los.kycException.KycWorkflowException;
import com.los.kycRepository.KycCaseRepository;
import com.los.kycRepository.KycSubjectRepository;
import com.los.customerRepository.CustomerDocumentRepository;
import com.los.customerRepository.CustomerRepository;
import com.los.customerRequest.CustomerDocumentReviewRequest;
import com.los.customerResponse.CustomerDocumentResponse;
import com.los.customerResponse.CustomerResponse;
import com.los.customerService.CustomerDocumentService;
import com.los.documentStorage.DocumentStorageService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.*;

class CustomerDocumentServiceImplTest {

	private static final String CUSTOMER_ID = "C000221";

	private final Map<String, CustomerDocument> documents = new LinkedHashMap<>();
	private Customer customer;
	private StubDocumentStorage storage;
	private CustomerRepository customerRepository;
	private CustomerDocumentService service;
	private KycCase activeCase;
	private KycSubject mainSubject;
	private KycSubject keyPersonSubject;
	private final com.los.documentMaster.DocumentMasterService documentMaster=mock(com.los.documentMaster.DocumentMasterService.class);

	@BeforeEach
	void setUp() {
		customer = new Customer();
		customer.setId(CUSTOMER_ID);
		customer.setLocationVerified(false);
		customerRepository = customerRepositoryStub();
		storage = new StubDocumentStorage();
		service = new CustomerDocumentServiceImpl(
				customerRepository,
				documentRepositoryStub(),
				storage,
				caseRepositoryStub(),
				subjectRepositoryStub(),
				documentMaster,
				"customers"
		);
	}

	@Test
	void customerMasterUploadRequiresAnApplicableActiveRequirementAndRespectsMaximum() throws Exception {
		customer.setType("Individual");
		var mapper=new com.fasterxml.jackson.databind.ObjectMapper();
		var requirement=(com.fasterxml.jackson.databind.node.ObjectNode)mapper.readTree("""
			{"id":"DM-X","maximumDocuments":1,"maxFileSizeMb":5,"allowedFileTypes":["PDF"]}
			""");
		when(documentMaster.customerRequirementForUpload("DM-X","Individual",null)).thenReturn(requirement);
		when(documentMaster.customerRequirementForUpload("WRONG","Individual",null)).thenThrow(new IllegalArgumentException("Invalid document"));
		assertThrows(IllegalArgumentException.class,()->service.upload(CUSTOMER_ID,"Additional Document","DOCUMENT_MASTER:WRONG",pdf("proof.pdf"),"admin"));
		var uploaded=service.upload(CUSTOMER_ID,"Additional Document","DOCUMENT_MASTER:DM-X",pdf("proof.pdf"),"admin");
		assertEquals("DOCUMENT_MASTER:DM-X",uploaded.reference());
		assertThrows(IllegalArgumentException.class,()->service.upload(CUSTOMER_ID,"Additional Document","DOCUMENT_MASTER:DM-X",pdf("second.pdf"),"admin"));
	}

	@Test
	void customerUploadLinksToActiveIndividualKycCaseForManualReview() {
		configureActiveCase(KycSubjectType.CUSTOMER);
		CustomerDocumentResponse uploaded = service.upload(
				CUSTOMER_ID, "Identity Proof", null, pdf("identity.pdf"), "admin-1");
		assertEquals(activeCase.getId(), uploaded.kycCaseId());
		assertEquals(mainSubject.getId(), uploaded.subjectId());
		assertEquals("CUSTOMER", uploaded.subjectType());
	}

	@Test
	void deletedAndReuploadedCustomerDocumentHasNewUploadTime() {
		var first = service.upload(CUSTOMER_ID, "Income Proof", null, pdf("income.pdf"), "admin-1");
		var oldTime = LocalDateTime.of(2020, 1, 1, 9, 30);
		documents.get(first.id()).setUploadedAt(oldTime);
		service.delete(CUSTOMER_ID, first.id(), "admin-1");
		var replacement = service.upload(CUSTOMER_ID, "Income Proof", null, pdf("income.pdf"), "admin-1");
		assertFalse(first.id().equals(replacement.id()));
		assertTrue(replacement.uploadedDate().isAfter(oldTime));
		assertEquals(replacement.uploadedDate(), documents.get(replacement.id()).getUploadedAt());
	}

	@Test
	void customerUploadLinksToOrganisationSubjectRatherThanPerson() {
		configureActiveCase(KycSubjectType.ORGANISATION);
		CustomerDocumentResponse uploaded = service.upload(
				CUSTOMER_ID, "Identity Proof", null, pdf("business.pdf"), "admin-1");
		assertEquals(activeCase.getId(), uploaded.kycCaseId());
		assertEquals(mainSubject.getId(), uploaded.subjectId());
		assertEquals("ORGANISATION", uploaded.subjectType());
	}

	@Test
	void keyPersonUploadLinksToThatPersonsKycSubject() {
		configureActiveCase(KycSubjectType.ORGANISATION);
		CustomerKeyPerson person = new CustomerKeyPerson();
		person.setPersonId("KP-1");
		customer.getKeyPersons().add(person);
		keyPersonSubject = new KycSubject();
		keyPersonSubject.setId("SUB-KP-1");
		keyPersonSubject.setKycCase(activeCase);
		keyPersonSubject.setSubjectType(KycSubjectType.KEY_PERSON);
		keyPersonSubject.setSourceEntityId("KP-1");

		CustomerDocumentResponse uploaded = service.upload(
				CUSTOMER_ID, "Signature", "KEY_PERSON:KP-1", pdf("signature.pdf"), "admin-1");
		assertEquals("SUB-KP-1", uploaded.subjectId());
		assertEquals("KEY_PERSON", uploaded.subjectType());
	}

	@Test
	void importedCustomerCannotUploadIntoAnOlderKycCase() {
		configureActiveCase(KycSubjectType.ORGANISATION);
		customer.setCreatedAt(LocalDateTime.of(2026, 10, 27, 14, 56));
		activeCase.setCreatedAt(LocalDateTime.of(2026, 10, 26, 14, 39));
		CustomerKeyPerson person = new CustomerKeyPerson();
		person.setPersonId("KP-NEW");
		customer.getKeyPersons().add(person);

		KycWorkflowException exception = assertThrows(KycWorkflowException.class, () -> service.upload(
				CUSTOMER_ID, "Income Proof", "KEY_PERSON:KP-NEW", pdf("income.pdf"), "admin-1"));
		assertEquals("The active KYC case belongs to an earlier customer record", exception.getMessage());
		assertFalse(storage.uploaded);
	}

	@Test
	void rejectsDocumentForUnknownKeyPersonBeforeStorage() {
		configureActiveCase(KycSubjectType.ORGANISATION);
		assertThrows(IllegalArgumentException.class, () -> service.upload(
				CUSTOMER_ID, "Signature", "KEY_PERSON:KP-OTHER", pdf("signature.pdf"), "admin-1"));
		assertFalse(storage.uploaded);
	}

	@Test
	void customerUploadDoesNotLinkToClosedKycCase() {
		configureActiveCase(KycSubjectType.CUSTOMER);
		activeCase.setStatus(KycCaseStatus.VERIFIED);
		CustomerDocumentResponse uploaded = service.upload(
				CUSTOMER_ID, "Identity Proof", null, pdf("identity.pdf"), "admin-1");
		assertNull(uploaded.kycCaseId());
		assertNull(uploaded.subjectId());
	}

	@Test
	void genericLivePhotoUploadDoesNotJoinManualKycDocuments() {
		configureActiveCase(KycSubjectType.CUSTOMER);
		MockMultipartFile photo = new MockMultipartFile(
				"file", "photo.jpg", "image/jpeg", com.los.documentStorage.DocumentTestFiles.image("jpeg"));
		CustomerDocumentResponse uploaded = service.upload(
				CUSTOMER_ID, "LIVE_PHOTO", null, photo, "admin-1");
		assertNull(uploaded.kycCaseId());
		assertNull(uploaded.subjectId());
	}

	@Test
	void uploadsDocumentToStorageAndSavesMetadata() {
		CustomerDocumentResponse response = service.upload(
				CUSTOMER_ID,
				"Aadhaar",
				"123456789012",
				pdf("aadhaar.pdf"),
				"admin-1"
		);

		assertEquals("Aadhaar", response.type());
		assertEquals("Pending", response.status());
		assertEquals("aadhaar.pdf", response.originalFileName());
		assertEquals("application/pdf", response.contentType());
		assertTrue(storage.objectName.startsWith("customers/C000221/DOC-"));
		assertTrue(storage.objectName.endsWith(".pdf"));
		assertEquals(1, documents.size());
		assertEquals(1, customer.getActivity().size());
	}

	@Test
	void rejectsTheSameFileForTheSameCustomerAndDocumentEvenIfRenamed() {
		byte[] content = com.los.documentStorage.DocumentTestFiles.pdf();
		service.upload(CUSTOMER_ID, "Income Proof", null, new MockMultipartFile("file", "first.pdf", "application/pdf", content), "admin");
		var error = assertThrows(IllegalArgumentException.class, () -> service.upload(CUSTOMER_ID, "Income Proof", null, new MockMultipartFile("file", "renamed.pdf", "application/pdf", content), "admin"));
		assertTrue(error.getMessage().contains("already been uploaded"));
		assertEquals(1, documents.size());
	}

	@Test
	void permitsTheSameFileForADifferentCustomerDocumentType() {
		byte[] content = com.los.documentStorage.DocumentTestFiles.pdf();
		service.upload(CUSTOMER_ID, "Income Proof", null, new MockMultipartFile("file", "file.pdf", "application/pdf", content), "admin");
		service.upload(CUSTOMER_ID, "Address Proof", null, new MockMultipartFile("file", "file.pdf", "application/pdf", content), "admin");
		assertEquals(2, documents.size());
	}

	@Test
	void preventsDuplicateForOneKeyPersonButAllowsTheSameFileForAnother() {
		customer.setType("Organisation");
		var first = new CustomerKeyPerson(); first.setPersonId("KP-1");
		var second = new CustomerKeyPerson(); second.setPersonId("KP-2");
		customer.setKeyPersons(new ArrayList<>(List.of(first, second)));
		byte[] content = com.los.documentStorage.DocumentTestFiles.pdf();
		service.upload(CUSTOMER_ID, "Signature", "KEY_PERSON:KP-1", new MockMultipartFile("file", "proof.pdf", "application/pdf", content), "admin");
		assertThrows(IllegalArgumentException.class, () -> service.upload(CUSTOMER_ID, "Signature", "KEY_PERSON:KP-1", new MockMultipartFile("file", "other.pdf", "application/pdf", content), "admin"));
		service.upload(CUSTOMER_ID, "Signature", "KEY_PERSON:KP-2", new MockMultipartFile("file", "proof.pdf", "application/pdf", content), "admin");
		assertEquals(2, documents.size());
	}

	@Test
	void permitsDifferentContentWithTheSameFilenameAndAllowsReuploadAfterDeletion() {
		byte[] first = com.los.documentStorage.DocumentTestFiles.pdf();
		byte[] second = java.util.Arrays.copyOf(first, first.length + 1);
		second[second.length - 1] = '\n';
		var uploaded = service.upload(CUSTOMER_ID, "Income Proof", null, new MockMultipartFile("file", "proof.pdf", "application/pdf", first), "admin");
		service.upload(CUSTOMER_ID, "Income Proof", null, new MockMultipartFile("file", "proof.pdf", "application/pdf", second), "admin");
		service.delete(CUSTOMER_ID, uploaded.id(), "admin");
		service.upload(CUSTOMER_ID, "Income Proof", null, new MockMultipartFile("file", "proof.pdf", "application/pdf", first), "admin");
		assertEquals(2, documents.size());
	}

	@Test
	void rejectsAFileWhoseExtensionDoesNotMatchItsContent() {
		MockMultipartFile disguisedFile = new MockMultipartFile(
				"file",
				"fake.pdf",
				"application/pdf",
				new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 0x01}
		);

		IllegalArgumentException exception = assertThrows(
				IllegalArgumentException.class,
				() -> service.upload(CUSTOMER_ID, "Aadhaar", null, disguisedFile, "admin-1")
		);

		assertEquals("Only genuine PDF, JPG, PNG and WebP documents are supported", exception.getMessage());
		assertFalse(storage.uploaded);
		assertEquals(0, documents.size());
	}

	@Test
	void rejectsCorruptPdfEvenWhenItsHeaderMatches() {
		MockMultipartFile corrupt = new MockMultipartFile("file", "broken.pdf", "application/pdf", "%PDF-1.7 broken".getBytes(StandardCharsets.US_ASCII));
		assertThrows(IllegalArgumentException.class, () -> service.upload(CUSTOMER_ID, "Aadhaar", null, corrupt, "admin"));
		assertFalse(storage.uploaded);
		assertTrue(documents.isEmpty());
	}

	@Test
	void rejectsCorruptImageForBothCustomerTypes() {
		byte[] valid = com.los.documentStorage.DocumentTestFiles.image("png");
		byte[] truncated = java.util.Arrays.copyOf(valid, valid.length / 2);
		for (String type : List.of("Individual", "Organisation")) {
			customer.setType(type);
			var file = new MockMultipartFile("file", "broken.png", "image/png", truncated);
			assertThrows(IllegalArgumentException.class, () -> service.upload(CUSTOMER_ID, "Identity Proof", null, file, "admin"));
		}
		assertFalse(storage.uploaded);
		assertTrue(documents.isEmpty());
	}

	@Test
	void livePhotoRejectsPdfBeforeWritingToStorage() {
		IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
				() -> service.upload(CUSTOMER_ID, "LIVE_PHOTO", "CON-PHOTO-1", pdf("photo.pdf"), "admin-1"));

		assertEquals("A live photo must be a genuine JPG or PNG image", exception.getMessage());
		assertFalse(storage.uploaded);
		assertEquals(0, documents.size());
	}

	@Test
	void acceptsAGenuineWebpImage() {
		CustomerDocumentResponse response = service.upload(
				CUSTOMER_ID,
				"Photo",
				null,
				webp("photo.webp", "WEBP"),
				"admin-1"
		);

		assertEquals("image/webp", response.contentType());
		assertTrue(storage.objectName.endsWith(".webp"));
		assertEquals(1, documents.size());
	}

	@Test
	void rejectsAWebpFileWhoseContentIsNotWebp() {
		IllegalArgumentException exception = assertThrows(
				IllegalArgumentException.class,
				() -> service.upload(CUSTOMER_ID, "Photo", null, webp("photo.webp", "WAVE"), "admin-1")
		);

		assertEquals("Only genuine PDF, JPG, PNG and WebP documents are supported", exception.getMessage());
		assertFalse(storage.uploaded);
		assertEquals(0, documents.size());
	}

	@Test
	void listsAndEmbedsTheSameDocumentMetadata() {
		CustomerDocumentResponse uploaded = service.upload(
				CUSTOMER_ID,
				"PAN",
				"ABCDE1234F",
				pdf("pan.pdf"),
				"admin-1"
		);

		List<CustomerDocumentResponse> listed = service.list(CUSTOMER_ID);
		CustomerResponse customerResponse = new CustomerServiceImpl(customerRepository).getById(CUSTOMER_ID);

		assertEquals(List.of(uploaded), listed);
		assertEquals(List.of(uploaded), customerResponse.documents());
	}

	@Test
	void verifiesAndDownloadsDocument() {
		CustomerDocumentResponse uploaded = service.upload(
				CUSTOMER_ID,
				"Address Proof",
				null,
				pdf("address.pdf"),
				"admin-1"
		);

		CustomerDocumentResponse verified = service.review(
				CUSTOMER_ID,
				uploaded.id(),
				new CustomerDocumentReviewRequest("Verified", "Address confirmed"),
				"reviewer-1"
		);
		CustomerDocumentService.CustomerDocumentContent content =
				service.download(CUSTOMER_ID, uploaded.id());

		assertEquals("Verified", verified.status());
		assertEquals("reviewer-1", verified.verifiedBy());
		assertNotNull(verified.verifiedDate());
		assertArrayEquals(storage.content, content.content());
		assertEquals("address.pdf", content.originalFileName());
	}

	@Test
	void rejectionRequiresRemarksAndDeleteRemovesBothCopies() {
		CustomerDocumentResponse uploaded = service.upload(
				CUSTOMER_ID,
				"Income Proof",
				null,
				pdf("income.pdf"),
				"admin-1"
		);

		IllegalArgumentException exception = assertThrows(
				IllegalArgumentException.class,
				() -> service.review(
						CUSTOMER_ID,
						uploaded.id(),
						new CustomerDocumentReviewRequest("Rejected", null),
						"reviewer-1"
				)
		);
		assertEquals("remarks are required when rejecting a document", exception.getMessage());

		service.delete(CUSTOMER_ID, uploaded.id(), "admin-1");

		assertTrue(storage.deleted);
		assertEquals(0, documents.size());
		assertEquals(0, customer.getDocuments().size());
	}

	@Test
	void listAllReturnsDocumentsFromEveryCustomerWithBorrowerName() {
		customer.setDisplayName("Rajesh Kumar Hirpara");

		service.upload(CUSTOMER_ID, "PAN", null, pdf("pan.pdf"), "admin-1");
		service.upload(CUSTOMER_ID, "Aadhaar", null, pdf("aadhaar.pdf"), "admin-1");

		List<CustomerDocumentResponse> all = service.listAll();

		assertEquals(2, all.size());
		assertTrue(all.stream().allMatch(d -> d.customerId().equals(CUSTOMER_ID)));
		assertTrue(all.stream().allMatch(d -> "Rajesh Kumar Hirpara".equals(d.customerName())));
	}

	@Test
	void completedKycDocumentsCannotBeReviewedOrDeleted() {
		CustomerDocumentResponse uploaded = service.upload(CUSTOMER_ID, "PAN", null, pdf("pan.pdf"), "admin-1");
		KycCase completed = new KycCase();
		completed.setStatus(KycCaseStatus.VERIFIED);
		completed.setActive(false);
		documents.get(uploaded.id()).setKycCase(completed);

		assertThrows(KycWorkflowException.class, () -> service.review(
				CUSTOMER_ID, uploaded.id(), new CustomerDocumentReviewRequest("Rejected", "changed"), "admin-1"
		));
		assertThrows(KycWorkflowException.class, () -> service.delete(CUSTOMER_ID, uploaded.id(), "admin-1"));
		assertEquals(1, documents.size());
		assertFalse(storage.deleted);
	}

	@Test
	void rejectedKycDocumentsCannotBeReviewedOrDeletedUntilCaseReopens() {
		CustomerDocumentResponse uploaded = service.upload(CUSTOMER_ID, "PAN", null, pdf("pan.pdf"), "admin-1");
		KycCase rejected = new KycCase();
		rejected.setStatus(KycCaseStatus.REJECTED);
		rejected.setActive(true);
		documents.get(uploaded.id()).setKycCase(rejected);

		assertThrows(KycWorkflowException.class, () -> service.review(
				CUSTOMER_ID, uploaded.id(), new CustomerDocumentReviewRequest("Verified", null), "admin-1"));
		assertThrows(KycWorkflowException.class, () -> service.delete(CUSTOMER_ID, uploaded.id(), "admin-1"));
		assertEquals(1, documents.size());
		assertFalse(storage.deleted);
	}

	private void configureActiveCase(KycSubjectType type) {
		customer.setType(type == KycSubjectType.ORGANISATION ? "Organisation" : "Individual");
		activeCase = new KycCase();
		activeCase.setId("KYC-1");
		activeCase.setCustomer(customer);
		activeCase.setActive(true);
		activeCase.setCustomerType(type == KycSubjectType.ORGANISATION ? "ORGANISATION" : "INDIVIDUAL");
		activeCase.setStatus(KycCaseStatus.PENDING);
		mainSubject = new KycSubject();
		mainSubject.setId("SUB-1");
		mainSubject.setKycCase(activeCase);
		mainSubject.setSubjectType(type);
		mainSubject.setSourceEntityId(CUSTOMER_ID);
	}

	private KycCaseRepository caseRepositoryStub() {
		return (KycCaseRepository) Proxy.newProxyInstance(
				KycCaseRepository.class.getClassLoader(), new Class<?>[]{KycCaseRepository.class},
				(proxy, method, args) -> switch (method.getName()) {
					case "findFirstByCustomer_IdAndActiveTrueOrderByCreatedAtDesc" -> Optional.ofNullable(activeCase);
					case "toString" -> "KycCaseRepositoryStub";
					default -> throw new UnsupportedOperationException(method.getName());
				});
	}

	private KycSubjectRepository subjectRepositoryStub() {
		return (KycSubjectRepository) Proxy.newProxyInstance(
				KycSubjectRepository.class.getClassLoader(), new Class<?>[]{KycSubjectRepository.class},
				(proxy, method, args) -> switch (method.getName()) {
					case "findByKycCase_IdOrderByCreatedAtAsc" -> mainSubject == null ? List.of()
							: keyPersonSubject == null ? List.of(mainSubject) : List.of(mainSubject, keyPersonSubject);
					case "toString" -> "KycSubjectRepositoryStub";
					default -> throw new UnsupportedOperationException(method.getName());
				});
	}

	private MockMultipartFile webp(String filename, String formatTag) {
		byte[] content = com.los.documentStorage.DocumentTestFiles.webp();
		System.arraycopy(formatTag.getBytes(StandardCharsets.US_ASCII), 0, content, 8, 4);
		return new MockMultipartFile(
				"file",
				filename,
				"image/webp",
				content
		);
	}

	private MockMultipartFile pdf(String filename) {
		return new MockMultipartFile(
				"file",
				filename,
				"application/pdf",
				com.los.documentStorage.DocumentTestFiles.pdf()
		);
	}

	private CustomerRepository customerRepositoryStub() {
		return (CustomerRepository) Proxy.newProxyInstance(
				CustomerRepository.class.getClassLoader(),
				new Class<?>[]{CustomerRepository.class},
				(proxy, method, args) -> switch (method.getName()) {
					case "findById", "findByIdForDocumentUpdate" -> Optional.ofNullable(
							CUSTOMER_ID.equals(args[0]) ? customer : null
					);
					case "existsById" -> CUSTOMER_ID.equals(args[0]);
					case "save", "saveAndFlush" -> args[0];
					case "toString" -> "CustomerRepositoryStub";
					case "hashCode" -> System.identityHashCode(proxy);
					case "equals" -> proxy == args[0];
					default -> throw new UnsupportedOperationException(
							"Unexpected customer repository method: " + method.getName()
					);
				}
		);
	}

	private CustomerDocumentRepository documentRepositoryStub() {
		return (CustomerDocumentRepository) Proxy.newProxyInstance(
				CustomerDocumentRepository.class.getClassLoader(),
				new Class<?>[]{CustomerDocumentRepository.class},
				(proxy, method, args) -> switch (method.getName()) {
					case "save", "saveAndFlush" -> {
						CustomerDocument document = (CustomerDocument) args[0];
						documents.put(document.getId(), document);
						yield document;
					}
					case "findByIdAndCustomer_Id" -> Optional.ofNullable(documents.get(args[0]))
							.filter(document -> document.getCustomer().getId().equals(args[1]));
					case "findByCustomer_IdOrderByUploadedAtDesc" -> documents.values().stream()
							.filter(document -> document.getCustomer().getId().equals(args[0]))
							.sorted(Comparator.comparing(CustomerDocument::getUploadedAt).reversed())
							.toList();
					case "findAllByOrderByUploadedAtDesc" -> documents.values().stream()
							.sorted(Comparator.comparing(CustomerDocument::getUploadedAt).reversed())
							.toList();
					case "delete" -> {
						documents.remove(((CustomerDocument) args[0]).getId());
						yield null;
					}
					case "toString" -> "CustomerDocumentRepositoryStub";
					case "hashCode" -> System.identityHashCode(proxy);
					case "equals" -> proxy == args[0];
					default -> throw new UnsupportedOperationException(
							"Unexpected document repository method: " + method.getName()
					);
				}
		);
	}

	private static final class StubDocumentStorage implements DocumentStorageService {
		private boolean uploaded;
		private boolean deleted;
		private String objectName;
		private byte[] content;
		private String contentType;

		@Override
		public StoredObject upload(String objectName, byte[] content, String contentType) {
			this.uploaded = true;
			this.objectName = objectName;
			this.content = content.clone();
			this.contentType = contentType;
			return new StoredObject(objectName, "123456789");
		}

		@Override
		public StoredContent download(String objectName, String version) {
			return new StoredContent(content.clone(), contentType);
		}

		@Override
		public void delete(String objectName, String version) {
			deleted = true;
			content = null;
		}
	}
}
