package com.los.customerServiceImpl;

import com.los.customerEntity.Customer;
import com.los.customerEntity.CustomerBeneficialOwner;
import com.los.customerEntity.CustomerKeyPerson;
import com.los.customerException.CustomerImportFileTooLargeException;
import com.los.customerRepository.CustomerRepository;
import com.los.kycEntity.CustomerAuthSignatory;
import com.los.kycRepository.CustomerAuthSignatoryRepository;
import com.los.customerResponse.CustomerImportResponse;
import com.los.customerResponse.CustomerResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.mock.web.MockMultipartFile;

import java.math.BigDecimal;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class CustomerImportExportTest {

    private CustomerRepository repository;
    private CustomerServiceImpl service;
    private RepositoryStub repositoryStub;

    @BeforeEach
    void setUp() {
        repositoryStub = new RepositoryStub();
        repository = (CustomerRepository) Proxy.newProxyInstance(
                CustomerRepository.class.getClassLoader(),
                new Class<?>[]{CustomerRepository.class},
                repositoryStub::invoke
        );
        service = new CustomerServiceImpl(repository, null);
    }

    @Test
    void importSupportsQuotedCommasAndMapsExportedValues() {
		String csv = "firstName,middleName,lastName,pan,mobile,email,dob,aadhaar,address.pincode,"
                + "financial.monthlyNetIncome,kycStatus\n"
				+ "Jane,\"Doe, Marie\",Smith,ABCDE1234F,9876543210,JANE@EXAMPLE.COM,"
                + "1990-01-01,123456789012,360001,25000.50,In Review";
        MockMultipartFile file = new MockMultipartFile(
                "file", "customers.csv", "text/csv", csv.getBytes(StandardCharsets.UTF_8));

        repositoryStub.nextNumber = 101L;

        CustomerImportResponse response = service.importCsv(file, "admin-1");

        assertEquals(1, response.importedCount());
        assertTrue(response.skipped().isEmpty());
        assertEquals("C000101", response.imported().getFirst().id());
		assertEquals("Jane", response.imported().getFirst().firstName());
		assertEquals("Doe, Marie", response.imported().getFirst().middleName());
		assertEquals("Smith", response.imported().getFirst().lastName());
        assertEquals("jane@example.com", response.imported().getFirst().email());
        assertEquals(new BigDecimal("25000.50"),
                response.imported().getFirst().financial().monthlyNetIncome());
        assertEquals("In Review", response.imported().getFirst().kycStatus());
    }

    @Test
    void importValidatesExistingLoansAndPreservesLegacyUnknown() {
        String header = "firstName,lastName,pan,mobile,email,dob,aadhaar,employment.hasExistingLoans,financial.existingMonthlyObligations\n";
        String customer = "Jane,Doe,ABCDE1234F,9876543210,jane@example.com,1990-01-01,123456789012,";
        for (String answer : List.of("Yes,3000", "No,0", ",")) {
            CustomerImportResponse result = service.importCsv(new MockMultipartFile("file", "customers.csv", "text/csv", (header + customer + answer).getBytes(StandardCharsets.UTF_8)), "admin-1");
            assertEquals(1, result.importedCount());
            assertEquals(answer.startsWith("Yes") ? "Yes" : answer.startsWith("No") ? "No" : null, result.imported().getFirst().employment().hasExistingLoans());
        }
        for (String answer : List.of("Maybe,3000", "Yes,", "Yes,-1")) {
            CustomerImportResponse result = service.importCsv(new MockMultipartFile("file", "customers.csv", "text/csv", (header + customer + answer).getBytes(StandardCharsets.UTF_8)), "admin-1");
            assertEquals(0, result.importedCount());
            assertEquals(1, result.skipped().size());
        }
    }

    @Test
    void importSkipsDuplicatePanWithoutSaving() {
		String csv = "firstName,lastName,pan,mobile,email,dob,aadhaar\n"
				+ "Jane,Doe,ABCDE1234F,9876543210,jane@example.com,1990-01-01,123456789012";
        MockMultipartFile file = new MockMultipartFile(
                "file", "customers.csv", "text/csv", csv.getBytes(StandardCharsets.UTF_8));

        repositoryStub.existingPan = true;

        CustomerImportResponse response = service.importCsv(file, "admin-1");

        assertEquals(0, response.importedCount());
        assertEquals(1, response.skipped().size());
        assertEquals(2, response.skipped().getFirst().row());
        assertEquals("Duplicate PAN ABCDE1234F", response.skipped().getFirst().reason());
        assertEquals(0, repositoryStub.savedCount);
        assertEquals(0, repositoryStub.sequenceCalls);
    }

    @Test
    void importSkipsExistingAadhaarWithoutAllocatingAnId() {
        String csv = "firstName,lastName,pan,mobile,email,dob,aadhaar\n"
                + "Jane,Doe,ABCDE1234F,9876543210,jane@example.com,1990-01-01,123456789012";
        repositoryStub.existingAadhaar = true;

        CustomerImportResponse response = service.importCsv(new MockMultipartFile(
                "file", "customers.csv", "text/csv", csv.getBytes(StandardCharsets.UTF_8)), "admin-1");

        assertEquals(0, response.importedCount());
        assertEquals(1, response.skipped().size());
        assertEquals("Duplicate Aadhaar", response.skipped().getFirst().reason());
        assertEquals(0, repositoryStub.sequenceCalls);
    }

    @Test
    void importSkipsRepeatedAadhaarWithinTheSameFile() {
        String csv = "firstName,lastName,pan,mobile,email,dob,aadhaar\n"
                + "Jane,Doe,ABCDE1234F,9876543210,jane@example.com,1990-01-01,123456789012\n"
                + "John,Doe,FGHIJ5678K,9876543211,john@example.com,1990-01-01,123456789012";

        CustomerImportResponse response = service.importCsv(new MockMultipartFile(
                "file", "customers.csv", "text/csv", csv.getBytes(StandardCharsets.UTF_8)), "admin-1");

        assertEquals(1, response.importedCount());
        assertEquals(1, response.skipped().size());
        assertEquals(3, response.skipped().getFirst().row());
        assertEquals("Duplicate Aadhaar", response.skipped().getFirst().reason());
        assertEquals(1, repositoryStub.sequenceCalls);
    }

    @Test
    void importSkipsRepeatedMemberIdWithDifferentCustomerIdentities() {
        String csv = "firstName,lastName,pan,mobile,email,dob,aadhaar,memberId,membershipNumber\n"
                + "Jane,Doe,ABCDE1234F,9876543210,jane@example.com,1990-01-01,123456789012,MEM001,MS001\n"
                + "John,Doe,FGHIJ5678K,9876543211,john@example.com,1990-01-01,123456789013,mem001,MS002";

        CustomerImportResponse response = service.importCsv(new MockMultipartFile(
                "file", "customers.csv", "text/csv", csv.getBytes(StandardCharsets.UTF_8)), "admin-1");

        assertEquals(1, response.importedCount());
        assertEquals(1, response.skipped().size());
        assertEquals("Duplicate Member ID", response.skipped().getFirst().reason());
        assertEquals(1, repositoryStub.sequenceCalls);
    }

    @Test
    void importSkipsRepeatedMembershipNumberWithDifferentMemberIds() {
        String csv = "firstName,lastName,pan,mobile,email,dob,aadhaar,memberId,membershipNumber\n"
                + "Jane,Doe,ABCDE1234F,9876543210,jane@example.com,1990-01-01,123456789012,MEM001,MS001\n"
                + "John,Doe,FGHIJ5678K,9876543211,john@example.com,1990-01-01,123456789013,MEM002,ms001";

        CustomerImportResponse response = service.importCsv(new MockMultipartFile(
                "file", "customers.csv", "text/csv", csv.getBytes(StandardCharsets.UTF_8)), "admin-1");

        assertEquals(1, response.importedCount());
        assertEquals(1, response.skipped().size());
        assertEquals("Duplicate Membership Number", response.skipped().getFirst().reason());
        assertEquals(1, repositoryStub.sequenceCalls);
    }

    @Test
    void importSkipsMemberIdAlreadyInDatabase() {
        String csv = "firstName,lastName,pan,mobile,email,dob,aadhaar,memberId,membershipNumber\n"
                + "Jane,Doe,ABCDE1234F,9876543210,jane@example.com,1990-01-01,123456789012,MEM001,MS001";
        repositoryStub.existingMemberId = true;

        CustomerImportResponse response = service.importCsv(new MockMultipartFile(
                "file", "customers.csv", "text/csv", csv.getBytes(StandardCharsets.UTF_8)), "admin-1");

        assertEquals(0, response.importedCount());
        assertEquals("Duplicate Member ID", response.skipped().getFirst().reason());
        assertEquals(0, repositoryStub.sequenceCalls);
    }

    @Test
    void importSkipsMembershipNumberAlreadyInDatabase() {
        String csv = "firstName,lastName,pan,mobile,email,dob,aadhaar,memberId,membershipNumber\n"
                + "Jane,Doe,ABCDE1234F,9876543210,jane@example.com,1990-01-01,123456789012,MEM001,MS001";
        repositoryStub.existingMembershipNumber = true;

        CustomerImportResponse response = service.importCsv(new MockMultipartFile(
                "file", "customers.csv", "text/csv", csv.getBytes(StandardCharsets.UTF_8)), "admin-1");

        assertEquals(0, response.importedCount());
        assertEquals("Duplicate Membership Number", response.skipped().getFirst().reason());
        assertEquals(0, repositoryStub.sequenceCalls);
    }

    @Test
    void importAssignsConsecutiveIdsAfterHighestExistingCustomer() {
        String csv = "firstName,lastName,pan,mobile,email,dob,aadhaar\n"
                + "Jane,Doe,ABCDE1234F,9876543210,jane@example.com,1990-01-01,123456789012\n"
                + "Jane,Doe,ABCDE1234F,9876543210,jane@example.com,1990-01-01,123456789012\n"
                + "John,Doe,FGHIJ5678K,9876543211,john@example.com,1990-01-01,123456789013";
        MockMultipartFile file = new MockMultipartFile(
                "file", "customers.csv", "text/csv", csv.getBytes(StandardCharsets.UTF_8));
        repositoryStub.nextNumber = 8L;

        CustomerImportResponse response = service.importCsv(file, "admin-1");

        assertEquals(2, response.importedCount());
        assertEquals(List.of("C000008", "C000009"),
                response.imported().stream().map(CustomerResponse::id).toList());
        assertEquals(1, response.skipped().size());
        assertEquals(3, response.skipped().getFirst().row());
        assertEquals(2, repositoryStub.sequenceCalls);
    }

    @Test
    void importRejectsMalformedQuotedCsv() {
		String csv = "firstName,lastName,pan,mobile,email\n\"Jane,Doe,ABCDE1234F,9876543210,jane@example.com";
        MockMultipartFile file = new MockMultipartFile(
                "file", "customers.csv", "text/csv", csv.getBytes(StandardCharsets.UTF_8));

        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> service.importCsv(file, "admin-1"));

        assertTrue(exception.getMessage().contains("unclosed quoted field"));
    }

    @Test
    void importRejectsFilesLargerThanFiveMegabytes() {
        byte[] content = new byte[(5 * 1024 * 1024) + 1];
        MockMultipartFile file = new MockMultipartFile("file", "customers.csv", "text/csv", content);

        assertThrows(CustomerImportFileTooLargeException.class,
                () -> service.importCsv(file, "admin-1"));
    }

    @Test
    void exportEscapesCommasQuotesAndNewLines() {
        Customer customer = new Customer();
        customer.setId("C000001");
		customer.setDisplayName("Doe, Jane Jr");
		customer.setFirstName("Doe, \"Jane\"\nJr");
		customer.setLastName("Smith");
        customer.setType("Individual");
        customer.setStatus("Active");
        customer.setSource("Branch");
        customer.setDob(LocalDate.of(1990, 1, 1));
        customer.setPan("ABCDE1234F");
        customer.setAadhaar("123456789012");
        customer.setMobile("9876543210");
        customer.setEmail("jane@example.com");
        customer.setKycStatus("Pending");
        customer.setCreatedAt(LocalDateTime.of(2026, 9, 9, 10, 0));
        customer.setCreatedBy("admin-1");

        repositoryStub.exportCustomers = List.of(customer);

        String csv = new String(
                service.exportCsv(null, null, null, null, null, null, null, null),
                StandardCharsets.UTF_8);

		assertTrue(csv.startsWith("id,type,status"));
        assertTrue(csv.contains("\"Doe, \"\"Jane\"\"\nJr\""));
    }

	@Test
	void organisationImportRequiresKeyPersonBeforeAllocatingId() {
		String csv = "type,organisation.entityName,pan,mobile,email,dob,aadhaar,organisation.gstin,organisation.primaryContactDesignation,organisation.annualRevenue,organisation.annualProfit,organisation.netWorth\n"
				+ "Organisation,Acme,ABCDE1234F,9876543210,accounts@acme.example,2010-01-01,N/A,29ABCDE1234F1Z5,Director,100,10,50";
		CustomerImportResponse response = service.importCsv(new MockMultipartFile(
				"file", "customers.csv", "text/csv", csv.getBytes(StandardCharsets.UTF_8)), "admin-1");

		assertEquals(0, response.importedCount());
		assertEquals("organisation.keyPersons is required", response.skipped().getFirst().reason());
		assertEquals(0, repositoryStub.sequenceCalls);
	}

	@Test
	void organisationImportRejectsMissingOrZeroFinancialValuesBeforeAllocatingId() {
		String csv = "type,organisation.entityName,pan,mobile,email,dob,aadhaar,organisation.gstin,organisation.primaryContactDesignation,organisation.annualRevenue,organisation.annualProfit,organisation.netWorth\n"
				+ "Organisation,Acme,ABCDE1234F,9876543210,accounts@acme.example,2010-01-01,N/A,29ABCDE1234F1Z5,Director,,10,50\n"
				+ "Organisation,Beta,BCDEF1234G,9876543211,accounts@beta.example,2010-01-01,N/A,29BCDEF1234G1Z5,Director,100,0,50\n"
				+ "Organisation,Gamma,CDEFG1234H,9876543212,accounts@gamma.example,2010-01-01,N/A,29CDEFG1234H1Z5,Director,100,10,0";
		CustomerImportResponse response = service.importCsv(new MockMultipartFile(
				"file", "customers.csv", "text/csv", csv.getBytes(StandardCharsets.UTF_8)), "admin-1");

		assertEquals(0, response.importedCount());
		assertEquals(3, response.skipped().size());
		assertEquals("organisation.annualRevenue must be greater than 0", response.skipped().get(0).reason());
		assertEquals("organisation.annualProfit must be greater than 0", response.skipped().get(1).reason());
		assertEquals("organisation.netWorth must be greater than 0", response.skipped().get(2).reason());
		assertEquals(0, repositoryStub.sequenceCalls);
	}

	@Test
	void exportedOrganisationProfileOmitsHiddenUboAndImportsVisibleFields() {
		Customer customer = new Customer();
		customer.setId("C000001");
		customer.setDisplayName("Acme, Private Limited");
		customer.setType("Organisation");
		customer.setStatus("Active");
		customer.setSource("Branch");
		customer.setDob(LocalDate.of(2010, 1, 1));
		customer.setPan("ABCDE1234F");
		customer.setAadhaar("N/A");
		customer.setMobile("9876543210");
		customer.setEmail("accounts@acme.example");
		customer.setPermanentAddressLine1("42 Export Road");
		customer.setPermanentCity("Mangaluru");
		customer.setPermanentState("Karnataka");
		customer.setPermanentCountry("India");
		customer.setPermanentPincode("575001");
		customer.setEmploymentType("Business");
		customer.setEmployerName("Acme");
		customer.setDesignation("Manufacturing");
		customer.setEmploymentStartDate(LocalDate.of(2010, 1, 1));
		customer.setEmployeeId("EMP-42");
		customer.setDepartment("Operations");
		customer.setExistingEmployerLoans(new BigDecimal("125000.50"));
		customer.setOrganisationOperationType("Single");
		customer.setOrganisationConstitution("Private Limited");
		customer.setMcaRegistrationNumber("U12345KA2010PTC123456");
		customer.setIndustryType("Manufacturing");
		customer.setAnnualTurnover(new BigDecimal("5000000.00"));
		customer.setGstin("29ABCDE1234F1Z5");
		customer.setOrganisationTradeName("Acme Works");
		customer.setOrganisationCountryOfIncorporation("India");
		customer.setOrganisationStateOfRegistration("Karnataka");
		customer.setOrganisationYearsInBusiness(16);
		customer.setOrganisationNumberOfEmployees(125);
		customer.setOrganisationBusinessDescription("Manufactures tools, parts and equipment");
		customer.setOrganisationAnnualRevenue(new BigDecimal("4900000.00"));
		customer.setOrganisationAnnualProfit(new BigDecimal("250000.00"));
		customer.setOrganisationNetWorth(new BigDecimal("8000000.00"));
		customer.setOrganisationExistingDebt(new BigDecimal("100000.00"));
		customer.setOrganisationPrimaryContactName("Jane Doe");
		customer.setOrganisationPrimaryContactDesignation("Director");
		customer.setOrganisationAuthorisedSignatory("Yes");
		CustomerBeneficialOwner owner = new CustomerBeneficialOwner();
		owner.setId("BEN-1");
		owner.setCustomer(customer);
		owner.setName("Doe, Jane");
		owner.setPanOrId("ABCDE1234F");
		owner.setSharePercentage(new BigDecimal("75.50"));
		owner.setAadhaarLast4("9012");
		owner.setDob(LocalDate.of(1980, 1, 1));
		owner.setControlPercentage(new BigDecimal("80"));
		owner.setNatureOfControl("Direct");
		owner.setCersaiRegistrationNo("CER-01");
		customer.getBeneficialOwners().add(owner);
		CustomerKeyPerson person = new CustomerKeyPerson();
		person.setPersonId("KP-1");
		person.setCustomer(customer);
		person.setSortOrder(0);
		person.setName("Jane Director");
		person.setRole("Director");
		person.setPan("ABCDE1234F");
		person.setAadhaarLast4("9012");
		person.setDob(LocalDate.of(1980, 1, 1));
		person.setMobile("9876543210");
		person.setEmail("jane@example.com");
		person.setDin("DIN-42");
		person.setOwnershipPercentage(new BigDecimal("30"));
		customer.getKeyPersons().add(person);
		customer.setAccountBranchName("Main Branch");
		customer.setAccountBranchId("BRN-0001");
		customer.setAccountIfscCode("ABCD0123456");
		customer.setAccountType("Current");
		customer.setAccountHoldingType("Single");
		customer.setESignStatus("Signed");
		customer.setLocationVerified(true);
		customer.setLocationLatitude(new BigDecimal("-12.3456789"));
		customer.setLocationLongitude(new BigDecimal("74.1234567"));
		customer.setLocationCheckedAt(LocalDateTime.of(2026, 9, 1, 10, 30));
		customer.setKycStatus("Verified");
		customer.setKycVerificationDate(LocalDate.of(2026, 9, 1));
		customer.setKycVerificationSource("Branch Review");
		customer.setKycReferenceNumber("KYC-42");
		customer.setKycRemarks("Reviewed, approved");
		customer.setCreatedAt(LocalDateTime.of(2026, 9, 1, 10, 0));
		customer.setCreatedBy("admin-1");
		CustomerAuthSignatory signatory = new CustomerAuthSignatory();
		signatory.setId("SIG-old");
		signatory.setCustomer(customer);
		signatory.setFullName("Jane Director");
		signatory.setAadhaar("123456789012");
		signatory.setActive(true);
		CustomerAuthSignatoryRepository signatoryRepository = mock(CustomerAuthSignatoryRepository.class);
		when(signatoryRepository.findByCustomer_IdAndActiveTrueOrderByFullNameAsc("C000001"))
				.thenReturn(List.of(signatory));
		service = new CustomerServiceImpl(repository, null, signatoryRepository);

		repositoryStub.exportCustomers = List.of(customer);
		String csv = new String(
				service.exportCsv(null, null, null, null, null, null, null, null),
				StandardCharsets.UTF_8);

		assertTrue(csv.contains("employment.startDate"));
		assertTrue(csv.contains("employment.employeeId"));
		assertTrue(csv.contains("employment.department"));
		assertTrue(csv.contains("employment.existingEmployerLoans"));
		assertFalse(csv.contains("organisation.beneficialOwners"));
		assertTrue(csv.contains("organisation.keyPersons"));
		assertTrue(csv.contains("organisation.authorisedSignatory"));
		assertTrue(csv.contains("organisation.authorizedSignatories"));

		repositoryStub.nextNumber = 202L;
		String legacyCsv = csv.replaceFirst("\\n", ",organisation.beneficialOwners\n") + ",not-json";
		MockMultipartFile file = new MockMultipartFile(
				"file", "customers.csv", "text/csv",
				legacyCsv.replace("XXXX-XXXX-9012", "123456789012").getBytes(StandardCharsets.UTF_8));
		CustomerImportResponse result = service.importCsv(file, "admin-2");

		assertEquals(1, result.importedCount());
		assertTrue(result.skipped().isEmpty());
		CustomerResponse imported = result.imported().getFirst();
		assertEquals(LocalDate.of(2010, 1, 1), imported.employment().startDate());
		assertEquals("EMP-42", imported.employment().employeeId());
		assertEquals("Operations", imported.employment().department());
		assertEquals(new BigDecimal("125000.50"), imported.employment().existingEmployerLoans());
		assertEquals("575001", imported.permanentAddress().pincode());
		assertEquals("Acme Works", imported.organisation().tradeName());
		assertEquals(16, imported.organisation().yearsInBusiness());
		assertEquals("Manufactures tools, parts and equipment",
				imported.organisation().businessDescription());
		assertTrue(imported.organisation().beneficialOwners().isEmpty());
		assertEquals("29ABCDE1234F1Z5", imported.organisation().gstin());
		assertEquals("Yes", imported.organisation().authorisedSignatory());
		verify(signatoryRepository).save(argThat(saved ->
				saved.getCustomer().getId().equals("C000202")
					&& !saved.getId().equals("SIG-old")
					&& "123456789012".equals(saved.getAadhaar())));
		assertEquals("Jane Director", imported.organisation().keyPersons().getFirst().name());
		assertEquals("DIN-42", imported.organisation().keyPersons().getFirst().din());
		assertEquals("XXXX-XXXX-9012", imported.organisation().keyPersons().getFirst().aadhaar());
		assertEquals("ABCD0123456", imported.accountDetails().ifscCode());
		assertEquals(new BigDecimal("-12.3456789"), imported.locationVerification().latitude());
		assertEquals("Pending", imported.kycStatus());
		assertNull(imported.kycDetails().referenceNumber());
		assertEquals("Imported via CSV; KYC evidence must be verified.", imported.kycDetails().remarks());
	}

	@Test
	void exportedExtendedIndividualProfileCanBeImportedWithoutLosingValues() {
		Customer customer = new Customer();
		customer.setId("C000010");
		customer.setType("Individual");
		customer.setStatus("Active");
		customer.setSource("Branch");
		customer.setFirstName("Asha");
		customer.setMiddleName("Rani");
		customer.setLastName("K");
		customer.setDisplayName("Asha Rani K");
		customer.setDob(LocalDate.of(1994, 6, 15));
		customer.setGender("Female");
		customer.setPan("FGHIJ5678K");
		customer.setAadhaar("123456789012");
		customer.setMobile("9876501234");
		customer.setEmail("asha@example.com");
		customer.setAlternateMobile("9123456780");
		customer.setMemberId("MEM-10");
		customer.setMembershipNumber("MS-20");
		customer.setMaritalStatus("Married");
		customer.setFatherOrSpouseName("Ravi K");
		customer.setNationality("Indian");
		customer.setResidentialStatus("Resident");
		customer.setNumberOfDependents(2);
		customer.setEmploymentType("Self-Employed");
		customer.setHasExistingLoans("Yes");
		customer.setExistingMonthlyObligations(new BigDecimal("3000.00"));
		customer.setEmployerName("Asha Consulting");
		customer.setDesignation("Consulting");
		customer.setOccupationType("Self-Employed");
		customer.setPracticeName("Asha Consulting");
		customer.setNatureOfWork("Technology consulting");
		customer.setSelfEmployedStartDate(LocalDate.of(2020, 2, 1));
		customer.setSourceOfIncome("Business Income");
		customer.setAnnualIncome(new BigDecimal("900000.00"));
		customer.setNomineeName("Ravi K");
		customer.setNomineeRelationship("Spouse");
		customer.setKycStatus("Pending");
		customer.setCreatedAt(LocalDateTime.of(2026, 9, 1, 10, 0));
		customer.setCreatedBy("admin-1");

		repositoryStub.exportCustomers = List.of(customer);
		String csv = new String(
				service.exportCsv(null, null, null, null, null, null, null, null),
				StandardCharsets.UTF_8);
		repositoryStub.nextNumber = 303L;
		CustomerImportResponse result = service.importCsv(new MockMultipartFile(
				"file", "customers.csv", "text/csv", csv.getBytes(StandardCharsets.UTF_8)), "admin-2");

		assertEquals(1, result.importedCount());
		assertTrue(result.skipped().isEmpty());
		CustomerResponse imported = result.imported().getFirst();
		assertEquals("Asha Rani K", imported.name());
		assertTrue(csv.contains("employment.hasExistingLoans"));
		assertEquals("Yes", imported.employment().hasExistingLoans());
		assertEquals(new BigDecimal("3000.00"), imported.financial().existingMonthlyObligations());
		assertEquals("9123456780", imported.alternateMobile());
		assertEquals("MEM-10", imported.memberId());
		assertEquals("Ravi K", imported.fatherOrSpouseName());
		assertEquals(2, imported.numberOfDependents());
		assertEquals("Self-Employed", imported.occupationType());
		assertEquals("Technology consulting", imported.occupationDetails().natureOfWork());
		assertEquals(new BigDecimal("900000.00"), imported.annualIncome());
		assertEquals("Ravi K", imported.nominee().name());
		assertEquals("Spouse", imported.nominee().relationship());
	}

    private static final class RepositoryStub {
        private boolean existingPan;
        private boolean existingAadhaar;
        private boolean existingMemberId;
        private boolean existingMembershipNumber;
        private long nextNumber = 1L;
        private int sequenceCalls;
        private int savedCount;
        private List<Customer> exportCustomers = List.of();

        private Object invoke(Object proxy, java.lang.reflect.Method method, Object[] arguments) {
            return switch (method.getName()) {
                case "existsByPanIgnoreCase" -> existingPan;
                case "existsByAadhaar" -> existingAadhaar;
                case "existsByMobile" -> false;
                case "countByNormalizedMemberId" -> existingMemberId ? 1L : 0L;
                case "countByNormalizedMembershipNumber" -> existingMembershipNumber ? 1L : 0L;
                case "nextCustomerNumber" -> {
                    sequenceCalls++;
                    yield nextNumber++;
                }
                case "save" -> {
                    savedCount++;
                    yield arguments[0];
                }
                case "findAll" -> {
                    if (arguments != null && arguments.length == 2
                            && arguments[0] instanceof Specification
                            && arguments[1] instanceof Sort) {
                        yield exportCustomers;
                    }
                    throw new UnsupportedOperationException("Unexpected findAll overload");
                }
                case "toString" -> "CustomerRepositoryImportExportTestProxy";
                case "hashCode" -> System.identityHashCode(proxy);
                case "equals" -> proxy == arguments[0];
                default -> throw new UnsupportedOperationException(
                        "Unexpected repository method: " + method.getName());
            };
        }
    }
}
