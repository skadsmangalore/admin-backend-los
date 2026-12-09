package com.los.customerServiceImpl;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.los.customerEntity.Customer;
import com.los.customerRepository.CustomerRepository;
import com.los.customerRequest.CustomerCreateRequest;
import com.los.customerRequest.CustomerUpdateRequest;
import jakarta.validation.Validation;
import org.junit.jupiter.api.Test;
import org.mockito.MockMakers;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.withSettings;

class CustomerOrganisationProfileTest {
	private final CustomerRepository customers = mock(CustomerRepository.class,
			withSettings().mockMaker(MockMakers.SUBCLASS));
	private final CustomerServiceImpl service = new CustomerServiceImpl(customers, null);
	private final ObjectMapper json = new ObjectMapper().findAndRegisterModules();

	@Test
	void organisationSampleMatchesBackendCreateContract() throws Exception {
		CustomerCreateRequest request;
		try (var sample = getClass().getResourceAsStream("/fixtures/organisation-create.json")) {
			assertNotNull(sample, "Organisation create test fixture must be packaged with the tests");
			request = json.readValue(sample, CustomerCreateRequest.class);
		}
		try (var factory = Validation.buildDefaultValidatorFactory()) {
			assertTrue(factory.getValidator().validate(request).isEmpty());
		}
		when(customers.nextCustomerNumber()).thenReturn(23L);
		when(customers.save(any(Customer.class))).thenAnswer(call -> call.getArgument(0));
		var result = service.create(request, "test-admin");
		assertEquals("C000023", result.id());
		assertEquals("Puttur", result.registeredBranch());
		assertEquals("Postman Test Trading", result.organisation().tradeName());
		assertEquals("XXXX-XXXX-3333", result.organisation().keyPersons().getFirst().aadhaar());
		assertEquals("XXXX-XXXX-6666", result.organisation().beneficialOwners().getFirst().aadhaar());
	}

	@Test
	void organisationCanBeCreatedWithoutUboButRequiresGstinAndContactDesignation() throws Exception {
		ObjectNode payload;
		try (var sample = getClass().getResourceAsStream("/fixtures/organisation-create.json")) {
			payload = (ObjectNode) json.readTree(sample);
		}
		ObjectNode organisation = (ObjectNode) payload.get("organisation");
		organisation.remove("beneficialOwners");
		CustomerCreateRequest withoutUbo = json.treeToValue(payload, CustomerCreateRequest.class);
		try (var factory = Validation.buildDefaultValidatorFactory()) {
			assertTrue(factory.getValidator().validate(withoutUbo).isEmpty());
			organisation.put("gstin", "");
			organisation.put("primaryContactDesignation", "");
			CustomerCreateRequest missingRequired = json.treeToValue(payload, CustomerCreateRequest.class);
			assertTrue(factory.getValidator().validate(missingRequired).stream()
					.anyMatch(violation -> violation.getPropertyPath().toString().endsWith("gstin")));
			assertTrue(factory.getValidator().validate(missingRequired).stream()
					.anyMatch(violation -> violation.getPropertyPath().toString().endsWith("primaryContactDesignation")));
		}
		when(customers.nextCustomerNumber()).thenReturn(24L);
		when(customers.save(any(Customer.class))).thenAnswer(call -> call.getArgument(0));
		assertTrue(service.create(withoutUbo, "test-admin").organisation().beneficialOwners().isEmpty());
	}

	@Test
	void organisationFormFieldsSurviveCreateReadAndPatch() throws Exception {
		AtomicReference<Customer> stored = new AtomicReference<>();
		when(customers.nextCustomerNumber()).thenReturn(1L);
		when(customers.save(any(Customer.class))).thenAnswer(call -> {
			Customer value = call.getArgument(0);
			stored.set(value);
			return value;
		});
		when(customers.findById("C000001")).thenAnswer(call -> Optional.ofNullable(stored.get()));

		CustomerCreateRequest request = json.readValue("""
				{
				  "type":"Organisation", "status":"Active", "source":"Branch", "registeredBranch":"Puttur",
				  "dob":"2004-07-07", "pan":"PPPPP3421Q", "aadhaar":"N/A",
				  "mobile":"8888888877", "email":"test@example.com",
				  "currentAddress":{"type":"Current","line1":"Main Road","city":"Mangaluru","state":"Karnataka","country":"India","pincode":"575001"},
				  "permanentAddress":{"type":"Permanent","line1":"Main Road","city":"Mangaluru","state":"Karnataka","country":"India","pincode":"575001"},
				  "employment":{"type":"Business","employerOrBusinessName":"Test Co"},
				  "financial":{"monthlyNetIncome":0,"otherMonthlyIncome":0},
				  "accountDetails":{"branchId":"HO001","ifscCode":"ABCD0123456"},
				  "eSignStatus":"Not Started", "locationVerification":{"verified":false},
				  "organisation":{
				    "entityName":"Test Co", "constitution":"Proprietorship",
				    "mcaRegistrationNo":"123456789012345678901", "industryType":"IT / Software",
				    "annualTurnover":999999,
				    "gstin":"29PPPPP3421Q1Z5",
				    "beneficialOwners":[{"name":"Owner","panOrId":"ABCDE1234F","aadhaar":"123456789012",
				      "dob":"1980-01-01","gender":"Female","nationality":"Indian","address":"Owner Road",
				      "mobile":"9876543210","email":"owner@example.com","sharePercentage":60,
				      "controlPercentage":75,"natureOfControl":"Direct","cersaiRegistrationNo":"CER-01"}],
				    "keyPersons":[{"personId":"KP-client-1","name":"Director","role":"Director","designation":"CEO",
				      "pan":"ABCDE1234G","aadhaar":"987654321012","dob":"1975-01-01","gender":"Male",
				      "nationality":"Indian","address":"Director Road","mobile":"9876543211",
				      "email":"director@example.com","din":"DIN-123","ownershipPercentage":40,
				      "dateOfAppointment":"2020-03-01"}],
				    "authorisedSignatory":"Yes",
				    "tradeName":"Test Trading", "countryOfIncorporation":"India",
				    "stateOfRegistration":"Karnataka", "yearsInBusiness":20,
				    "numberOfEmployees":12, "cin":"CIN123", "llpin":"LLP123",
				    "tanNumber":"TAN123", "udyamRegistrationNo":"UDYAM-123",
				    "subIndustry":"Fintech", "productsServices":"Payments",
				    "operatingLocations":"Mangaluru", "businessDescription":"Software services",
				    "annualRevenue":800000, "annualProfit":120000,
				    "netWorth":500000, "existingDebt":25000,
				    "primaryContactName":"Priya Sharma",
				    "primaryContactDesignation":"Director"
				  }
				}
				""", CustomerCreateRequest.class);

		var created = service.create(request, "admin-1");
		assertEquals("Test Trading", created.organisation().tradeName());
		assertEquals("India", created.organisation().countryOfIncorporation());
		assertEquals("Karnataka", created.organisation().stateOfRegistration());
		assertEquals(20, created.organisation().yearsInBusiness());
		assertEquals(12, created.organisation().numberOfEmployees());
		assertEquals("CIN123", created.organisation().cin());
		assertEquals("LLP123", created.organisation().llpin());
		assertEquals("TAN123", created.organisation().tanNumber());
		assertEquals("UDYAM-123", created.organisation().udyamRegistrationNo());
		assertEquals("Fintech", created.organisation().subIndustry());
		assertEquals("Payments", created.organisation().productsServices());
		assertEquals("Mangaluru", created.organisation().operatingLocations());
		assertEquals("Software services", created.organisation().businessDescription());
		assertEquals(new BigDecimal("800000"), created.organisation().annualRevenue());
		assertEquals(new BigDecimal("120000"), created.organisation().annualProfit());
		assertEquals(new BigDecimal("500000"), created.organisation().netWorth());
		assertEquals(new BigDecimal("25000"), created.organisation().existingDebt());
		assertEquals("Priya Sharma", created.organisation().primaryContactName());
		assertEquals("Director", created.organisation().primaryContactDesignation());
		assertEquals("Yes", created.organisation().authorisedSignatory());
		assertEquals(1, created.organisation().keyPersons().size());
		assertNotEquals("KP-client-1", created.organisation().keyPersons().getFirst().personId());
		assertEquals("CEO", created.organisation().keyPersons().getFirst().designation());
		assertEquals("DIN-123", created.organisation().keyPersons().getFirst().din());
		assertEquals("XXXX-XXXX-1012", created.organisation().keyPersons().getFirst().aadhaar());
		assertEquals("1012", stored.get().getKeyPersons().getFirst().getAadhaarLast4());
		assertEquals("987654321012", stored.get().getKeyPersons().getFirst().getAadhaar());
		assertEquals("XXXX-XXXX-9012", created.organisation().beneficialOwners().getFirst().aadhaar());
		assertEquals("9012", stored.get().getBeneficialOwners().getFirst().getAadhaarLast4());
		assertEquals("123456789012", stored.get().getBeneficialOwners().getFirst().getAadhaar());
		assertEquals(new BigDecimal("75"), created.organisation().beneficialOwners().getFirst().controlPercentage());
		assertEquals("Direct", created.organisation().beneficialOwners().getFirst().natureOfControl());
		assertEquals("CER-01", created.organisation().beneficialOwners().getFirst().cersaiRegistrationNo());
		assertEquals("Test Trading", service.getById("C000001").organisation().tradeName());
		assertEquals("Director", service.getById("C000001").organisation().keyPersons().getFirst().role());
		String originalOwnerId = stored.get().getBeneficialOwners().getFirst().getId();
		String originalPersonId = stored.get().getKeyPersons().getFirst().getPersonId();
		stored.get().getBeneficialOwners().getFirst().setKycStatus("VERIFIED");

		CustomerUpdateRequest patch = json.readValue("""
				{"organisation":{"tradeName":"New Trading","annualRevenue":900000,
				  "numberOfEmployees":15,"primaryContactName":"Updated Contact",
				  "businessDescription":"", "authorisedSignatory":"No",
				  "keyPersons":[{"name":"New Director","role":"Director","pan":"ABCDE1234G",
				     "aadhaar":"XXXX-XXXX-1012","dob":"1975-01-01","mobile":"9876543211",
				     "email":"director@example.com","din":"DIN-456"}],
				  "beneficialOwners":[{"name":"New Owner","panOrId":"ABCDE1234F",
				     "aadhaar":"XXXX-XXXX-9012","sharePercentage":20,"controlPercentage":90,
				     "natureOfControl":"Indirect"}]}}
				""", CustomerUpdateRequest.class);
		var updated = service.update("C000001", patch, "admin-1");
		assertEquals("New Trading", updated.organisation().tradeName());
		assertEquals(new BigDecimal("900000"), updated.organisation().annualRevenue());
		assertEquals(15, updated.organisation().numberOfEmployees());
		assertEquals("Updated Contact", updated.organisation().primaryContactName());
		assertNull(updated.organisation().businessDescription());
		assertEquals("Karnataka", updated.organisation().stateOfRegistration());
		assertEquals("No", updated.organisation().authorisedSignatory());
		assertEquals("New Director", updated.organisation().keyPersons().getFirst().name());
		assertEquals("DIN-456", updated.organisation().keyPersons().getFirst().din());
		assertEquals(originalPersonId, updated.organisation().keyPersons().getFirst().personId());
		assertEquals("XXXX-XXXX-1012", updated.organisation().keyPersons().getFirst().aadhaar());
		assertEquals("987654321012", stored.get().getKeyPersons().getFirst().getAadhaar());
		assertEquals("New Owner", updated.organisation().beneficialOwners().getFirst().name());
		assertEquals(new BigDecimal("90"), updated.organisation().beneficialOwners().getFirst().controlPercentage());
		assertEquals("Indirect", updated.organisation().beneficialOwners().getFirst().natureOfControl());
		assertEquals(originalOwnerId, stored.get().getBeneficialOwners().getFirst().getId());
		assertEquals("Verified", updated.organisation().beneficialOwners().getFirst().kycStatus());
		assertEquals("123456789012", stored.get().getBeneficialOwners().getFirst().getAadhaar());
	}

	@Test
	void linkedPersonUsesStoredIndividualIdentityAndRejectsUnknownCustomer() throws Exception {
		Customer individual = new Customer();
		individual.setId("C000005");
		individual.setType("Individual");
		individual.setDisplayName("Stored Individual");
		individual.setPan("ABCDE1234F");
		individual.setAadhaar("123456789012");
		individual.setMobile("9876543210");
		individual.setEmail("stored@example.com");
		when(customers.findById("C000005")).thenReturn(Optional.of(individual));
		Customer organisation = new Customer();
		organisation.setId("C000010");
		organisation.setType("Organisation");
		organisation.setDisplayName("Organisation");
		when(customers.findById("C000010")).thenReturn(Optional.of(organisation));
		when(customers.save(any(Customer.class))).thenAnswer(call -> call.getArgument(0));

		CustomerUpdateRequest patch = json.readValue("""
				{"organisation":{"keyPersons":[{"personId":"KP-ui","existingCustomerId":"C000005",
				  "name":"Spoofed","role":"Partner","pan":"ZZZZZ9999Z","aadhaar":"999999999999",
				  "ownershipPercentage":25}],
				  "beneficialOwners":[{"existingCustomerId":"C000005","name":"Spoofed",
				  "panOrId":"ZZZZZ9999Z","aadhaar":"999999999999",
				  "sharePercentage":25,"natureOfControl":"Direct"}]}}
				""", CustomerUpdateRequest.class);
		var result = service.update("C000010", patch, "admin-1").organisation();
		assertEquals("C000005", result.keyPersons().getFirst().existingCustomerId());
		assertEquals("Stored Individual", result.keyPersons().getFirst().name());
		assertEquals("ABCDE1234F", result.keyPersons().getFirst().pan());
		assertEquals("XXXX-XXXX-9012", result.keyPersons().getFirst().aadhaar());
		assertEquals("123456789012", organisation.getKeyPersons().getFirst().getAadhaar());
		assertEquals("Stored Individual", result.beneficialOwners().getFirst().name());
		assertEquals("ABCDE1234F", result.beneficialOwners().getFirst().panOrId());

		CustomerUpdateRequest missing = json.readValue("""
				{"organisation":{"keyPersons":[{"name":"Unknown","role":"Partner",
				  "existingCustomerId":"C999999"}]}}
				""", CustomerUpdateRequest.class);
		assertTrue(assertThrows(IllegalArgumentException.class,
				() -> service.update("C000010", missing, "admin-1")).getMessage().contains("was not found"));
	}

	@Test
	void patchAllowsKeyPersonsWhenBeneficialOwnersAreEmpty() throws Exception {
		CustomerUpdateRequest patch = json.readValue("""
				{"organisation":{
				  "keyPersons":[{"name":"Partner","role":"Partner"}],
				  "beneficialOwners":[]}}
				""", CustomerUpdateRequest.class);
		try (var factory = Validation.buildDefaultValidatorFactory()) {
			var violations = factory.getValidator().validate(patch);
			assertTrue(violations.isEmpty(), () -> "Unexpected validation errors: " + violations);
		}
	}

	@Test
	void patchAllowsBeneficialOwnersWhenKeyPersonsAreEmpty() throws Exception {
		CustomerUpdateRequest patch = json.readValue("""
				{"organisation":{
				  "keyPersons":[],
				  "beneficialOwners":[{"name":"Owner"}]}}
				""", CustomerUpdateRequest.class);
		try (var factory = Validation.buildDefaultValidatorFactory()) {
			var violations = factory.getValidator().validate(patch);
			assertTrue(violations.isEmpty(), () -> "Unexpected validation errors: " + violations);
		}
	}

	@Test
	void patchValidatesNestedOrganisationValues() throws Exception {
		CustomerUpdateRequest patch = json.readValue("""
				{"organisation":{"authorisedSignatory":"Maybe",
				 "keyPersons":[{"name":"Director","role":"Director","ownershipPercentage":101}],
				 "beneficialOwners":[{"name":"Owner","controlPercentage":110}]}}
				""", CustomerUpdateRequest.class);
		try (var factory = Validation.buildDefaultValidatorFactory()) {
			var violations = factory.getValidator().validate(patch);
			assertTrue(violations.stream().anyMatch(v -> v.getPropertyPath().toString().contains("authorisedSignatory")));
			assertTrue(violations.stream().anyMatch(v -> v.getPropertyPath().toString().contains("ownershipPercentage")));
			assertTrue(violations.stream().anyMatch(v -> v.getPropertyPath().toString().contains("controlPercentage")));
		}
	}
}
