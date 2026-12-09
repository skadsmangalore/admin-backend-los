package com.los.customerServiceImpl;

import com.los.customerEntity.Customer;
import com.los.customerEntity.CustomerBeneficialOwner;
import com.los.customerEntity.CustomerKeyPerson;
import com.los.customerEntity.CustomerDocument;
import com.los.customerRepository.CustomerActivityRepository;
import com.los.customerRepository.CustomerDocumentRepository;
import com.los.customerRepository.CustomerRepository;
import com.los.documentStorage.DocumentStorageService;
import com.los.kycEntity.CustomerAuthSignatory;
import com.los.kycEntity.KycAadhaarTransaction;
import com.los.kycEntity.KycCase;
import com.los.kycEntity.KycCaseStatus;
import com.los.kycEntity.KycConsent;
import com.los.kycEntity.KycSubject;
import com.los.kycEntity.KycSubjectStatus;
import com.los.kycEntity.KycSubjectType;
import com.los.kycEntity.KycVerificationMode;
import com.los.kycRepository.CustomerAuthSignatoryRepository;
import com.los.kycRepository.KycAadhaarTransactionRepository;
import com.los.kycRepository.KycAuditRepository;
import com.los.kycRepository.KycCaseRepository;
import com.los.kycRepository.KycCkycRepository;
import com.los.kycRepository.KycConsentRepository;
import com.los.kycRepository.KycFaceTransactionRepository;
import com.los.kycRepository.KycSubjectRepository;
import com.los.kycService.KycService;
import com.los.kycResponse.KycCaseResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.time.LocalDateTime;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

class OrganisationMigrationServiceTest {
    private CustomerRepository customers;
    private CustomerAuthSignatoryRepository signatories;
    private KycCaseRepository cases;
    private CustomerDocumentRepository documents;
    private KycSubjectRepository subjects;
    private KycConsentRepository consents;
    private KycAadhaarTransactionRepository aadhaarTransactions;
    private DocumentStorageService storage;
    private KycService kycService;
    private OrganisationMigrationService service;
    private Customer source;

    @BeforeEach
    void setUp() {
        customers = mock(CustomerRepository.class);
        signatories = mock(CustomerAuthSignatoryRepository.class);
        cases = mock(KycCaseRepository.class);
        documents = mock(CustomerDocumentRepository.class);
        subjects = mock(KycSubjectRepository.class);
        consents = mock(KycConsentRepository.class);
        aadhaarTransactions = mock(KycAadhaarTransactionRepository.class);
        storage = mock(DocumentStorageService.class);
        kycService = mock(KycService.class);
        service = new OrganisationMigrationService(customers, mock(CustomerActivityRepository.class),
                documents, signatories, cases, subjects,
                consents, aadhaarTransactions,
                mock(KycFaceTransactionRepository.class), mock(KycCkycRepository.class),
                mock(KycAuditRepository.class), storage,
                kycService, "customers", "migration-test-secret-at-least-32-chars");

        source = new Customer();
        source.setId("C000008");
        source.setType("Organisation");
        source.setStatus("Active");
        source.setSource("Branch");
        source.setDisplayName("Acme Limited");
        source.setPan("AAAAA1234Q");
        source.setAadhaar("N/A");
        source.setDob(LocalDate.of(2004, 6, 6));
        source.setMobile("9876543210");
        source.setEmail("acme@example.com");
        source.setKycStatus("Pending");
        when(customers.findById(source.getId())).thenReturn(Optional.of(source));
        when(cases.findByCustomer_IdOrderByCreatedAtAsc(source.getId())).thenReturn(List.of());
        when(documents.findByCustomer_IdOrderByUploadedAtDesc(source.getId())).thenReturn(List.of());
        when(customers.findByPanIgnoreCase(source.getPan())).thenReturn(Optional.empty());
        when(customers.nextCustomerNumber()).thenReturn(42L);
    }

    @Test
    void pendingPackageAllocatesFreshIdsAndLinksPeopleToNewCustomer() {
        CustomerKeyPerson keyPerson = new CustomerKeyPerson();
        keyPerson.setPersonId("KP-old");
        keyPerson.setCustomer(source);
        keyPerson.setName("Anita Rao");
        keyPerson.setRole("Director");
        keyPerson.setSortOrder(0);
        keyPerson.setAadhaar("123456789012");
        keyPerson.setAadhaarLast4("9012");
        source.getKeyPersons().add(keyPerson);

        CustomerBeneficialOwner owner = new CustomerBeneficialOwner();
        owner.setId("BEN-old");
        owner.setCustomer(source);
        owner.setName("Anita Rao");
        owner.setSortOrder(0);
        owner.setAadhaar("123456789012");
        owner.setAadhaarLast4("9012");
        source.getBeneficialOwners().add(owner);

        CustomerAuthSignatory signatory = new CustomerAuthSignatory();
        signatory.setId("SIG-old");
        signatory.setCustomer(source);
        signatory.setFullName("Anita Rao");
        signatory.setAadhaar("123456789012");
        signatory.setActive(true);
        signatory.setKycStatus("PENDING");
        when(signatories.findByCustomer_IdOrderByFullNameAsc(source.getId())).thenReturn(List.of(signatory));

        byte[] archive = service.exportPackage(source.getId());
        OrganisationMigrationService.ImportResult result = service.importPackage(archive);

        assertEquals("C000042", result.customerId());
        assertEquals("Pending", result.kycStatus());
        assertFalse(result.alreadyPresent());
        assertEquals(1, source.getKeyPersons().size());
        ArgumentCaptor<Customer> customerCaptor = ArgumentCaptor.forClass(Customer.class);
        verify(customers, atLeastOnce()).saveAndFlush(customerCaptor.capture());
        Customer imported = customerCaptor.getValue();
        assertEquals("C000042", imported.getId());
        assertEquals("Pending", imported.getKycStatus());
        assertEquals(1, imported.getKeyPersons().size());
        assertEquals(1, imported.getBeneficialOwners().size());
        assertNotEquals("KP-old", imported.getKeyPersons().getFirst().getPersonId());
        assertNotEquals("BEN-old", imported.getBeneficialOwners().getFirst().getId());
        assertEquals(imported, imported.getKeyPersons().getFirst().getCustomer());
        assertEquals(imported, imported.getBeneficialOwners().getFirst().getCustomer());
        assertEquals("123456789012", imported.getKeyPersons().getFirst().getAadhaar());
        ArgumentCaptor<CustomerAuthSignatory> signatoryCaptor = ArgumentCaptor.forClass(CustomerAuthSignatory.class);
        verify(signatories).save(signatoryCaptor.capture());
        assertNotEquals("SIG-old", signatoryCaptor.getValue().getId());
        assertEquals(imported, signatoryCaptor.getValue().getCustomer());
    }

    @Test
    void verifiedCustomerWithoutVerifiedCaseCannotBeExported() {
        source.setKycStatus("Verified");
        assertThrows(IllegalStateException.class, () -> service.exportPackage(source.getId()));
    }

    @Test
    void verifiedPackageCopiesDocumentsAndOtpWithRemappedSubjects() {
        source.setKycStatus("Verified");
        CustomerKeyPerson person = new CustomerKeyPerson();
        person.setPersonId("KP-old");
        person.setCustomer(source);
        person.setName("Anita Rao");
        person.setRole("Director");
        person.setSortOrder(0);
        person.setAadhaar("123456789012");
        source.getKeyPersons().add(person);

        LocalDateTime now = LocalDateTime.of(2026, 10, 1, 10, 0);
        KycCase sourceCase = new KycCase();
        sourceCase.setId("KYC-old");
        sourceCase.setCustomer(source);
        sourceCase.setCustomerType("ORGANISATION");
        sourceCase.setStatus(KycCaseStatus.VERIFIED);
        sourceCase.setVerificationMode(KycVerificationMode.HYBRID);
        sourceCase.setCurrentStage("APPROVED");
        sourceCase.setActive(true);
        sourceCase.setCreatedAt(now);
        sourceCase.setCreatedBy("admin");
        when(cases.findByCustomer_IdOrderByCreatedAtAsc(source.getId())).thenReturn(List.of(sourceCase));

        KycSubject organisation = new KycSubject();
        organisation.setId("SUB-org");
        organisation.setKycCase(sourceCase);
        organisation.setSubjectType(KycSubjectType.ORGANISATION);
        organisation.setSourceEntityId(source.getId());
        organisation.setDisplayName("Acme Limited");
        organisation.setStatus(KycSubjectStatus.VERIFIED);
        organisation.setCreatedAt(now);
        KycSubject director = new KycSubject();
        director.setId("SUB-director");
        director.setKycCase(sourceCase);
        director.setSubjectType(KycSubjectType.KEY_PERSON);
        director.setSourceEntityId(person.getPersonId());
        director.setDisplayName(person.getName());
        director.setStatus(KycSubjectStatus.VERIFIED);
        director.setCreatedAt(now.plusSeconds(1));
        when(subjects.findByKycCase_IdOrderByCreatedAtAsc(sourceCase.getId()))
                .thenReturn(List.of(organisation, director));

        KycConsent consent = new KycConsent();
        consent.setId("CON-old");
        consent.setKycCase(sourceCase);
        consent.setSubject(director);
        consent.setConsentType("AADHAAR_OTP");
        consent.setConsentTextVersion("v1");
        consent.setGranted(true);
        consent.setGrantedAt(now);
        consent.setCapturedBy("admin");
        when(consents.findByKycCase_IdAndSubject_Id(sourceCase.getId(), director.getId()))
                .thenReturn(List.of(consent));

        KycAadhaarTransaction otp = new KycAadhaarTransaction();
        otp.setId("ADH-old");
        otp.setKycCase(sourceCase);
        otp.setSubject(director);
        otp.setConsent(consent);
        otp.setProviderTransactionId("provider-old");
        otp.setStatus("OTP_VERIFIED");
        otp.setRequestedAt(now);
        otp.setExpiresAt(now.plusMinutes(10));
        otp.setVerifiedAt(now.plusMinutes(1));
        otp.setAttemptCount(1);
        otp.setResendCount(0);
        otp.setCreatedAt(now);
        when(aadhaarTransactions.findByKycCase_IdAndSubject_Id(sourceCase.getId(), director.getId()))
                .thenReturn(List.of(otp));

        CustomerDocument registration = document("DOC-11111111-1111-1111-1111-111111111111",
                sourceCase, organisation, "REGISTRATION", "Verified", now);
        CustomerDocument photo = document("DOC-22222222-2222-2222-2222-222222222222",
                sourceCase, director, "LIVE_PHOTO", "Pending", now.plusMinutes(1));
        when(documents.findByCustomer_IdOrderByUploadedAtDesc(source.getId()))
                .thenReturn(List.of(photo, registration));
        when(storage.download(anyString(), any())).thenAnswer(call ->
                new DocumentStorageService.StoredContent(
                        call.getArgument(0).toString().getBytes(StandardCharsets.UTF_8), "image/png"));
        when(storage.upload(anyString(), any(byte[].class), anyString())).thenAnswer(call ->
                new DocumentStorageService.StoredObject(call.getArgument(0), "v1"));
        KycCaseResponse response = new KycCaseResponse(sourceCase.getId(), source.getId(),
                "ORGANISATION", "VERIFIED", "HYBRID", null, "APPROVED", true,
                null, null, null, null, null, null, null, null, null, null,
                List.of(), List.of());
        when(kycService.getCase(anyString())).thenReturn(response);

        byte[] archive = service.exportPackage(source.getId());
        TransactionSynchronizationManager.initSynchronization();
        try {
            OrganisationMigrationService.ImportResult result = service.importPackage(archive);
            assertEquals("Verified", result.kycStatus());
        } finally {
            TransactionSynchronizationManager.clearSynchronization();
        }

        ArgumentCaptor<CustomerDocument> documentCaptor = ArgumentCaptor.forClass(CustomerDocument.class);
        verify(documents, times(2)).save(documentCaptor.capture());
        assertTrue(documentCaptor.getAllValues().stream().allMatch(value ->
                value.getCustomer().getId().equals("C000042")
                        && value.getKycCase() != null && value.getKycSubject() != null
                        && value.getStorageObjectName().startsWith("customers/C000042/")));
        ArgumentCaptor<KycAadhaarTransaction> otpCaptor = ArgumentCaptor.forClass(KycAadhaarTransaction.class);
        verify(aadhaarTransactions).save(otpCaptor.capture());
        assertNotEquals("SUB-director", otpCaptor.getValue().getSubject().getId());
        assertNotEquals("KP-old", otpCaptor.getValue().getSubject().getSourceEntityId());
        assertEquals("OTP_VERIFIED", otpCaptor.getValue().getStatus());
        verify(storage, times(2)).upload(anyString(), any(byte[].class), anyString());
    }

    private CustomerDocument document(String id, KycCase sourceCase, KycSubject subject,
            String type, String status, LocalDateTime uploadedAt) {
        CustomerDocument value = new CustomerDocument();
        value.setId(id);
        value.setCustomer(source);
        value.setKycCase(sourceCase);
        value.setKycSubject(subject);
        value.setSubjectType(subject.getSubjectType().name());
        value.setType(type);
        value.setOriginalFileName(type + ".png");
        value.setContentType("image/png");
        value.setFileSize(10L);
        value.setStatus(status);
        value.setUploadedAt(uploadedAt);
        value.setUploadedBy("admin");
        value.setStorageObjectName("customers/" + source.getId() + "/" + id);
        return value;
    }

    @Test
    void packageWithoutManifestIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> service.importPackage(new byte[] {1, 2, 3}));
    }

    @Test
    void packageSignedByAnotherSystemIsRejectedBeforeSaving() {
        byte[] archive = service.exportPackage(source.getId());
        OrganisationMigrationService other = new OrganisationMigrationService(customers,
                mock(CustomerActivityRepository.class), documents, signatories, cases, subjects,
                consents, aadhaarTransactions, mock(KycFaceTransactionRepository.class),
                mock(KycCkycRepository.class), mock(KycAuditRepository.class), storage,
                kycService, "customers", "different-migration-secret-at-least-32-chars");
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> other.importPackage(archive));
        assertTrue(error.getMessage().contains("signature"));
        verify(customers, never()).saveAndFlush(any(Customer.class));
    }
}
