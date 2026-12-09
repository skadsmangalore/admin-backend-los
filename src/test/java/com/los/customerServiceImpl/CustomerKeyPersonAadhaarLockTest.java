package com.los.customerServiceImpl;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.los.customerEntity.Customer;
import com.los.customerEntity.CustomerKeyPerson;
import com.los.customerRepository.CustomerRepository;
import com.los.customerRequest.CustomerUpdateRequest;
import org.junit.jupiter.api.Test;
import org.mockito.MockMakers;

import java.time.LocalDate;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.withSettings;

class CustomerKeyPersonAadhaarLockTest {
	private final ObjectMapper json = new ObjectMapper().findAndRegisterModules();
	private final CustomerRepository customers = mock(CustomerRepository.class,
			withSettings().mockMaker(MockMakers.SUBCLASS));
	private final CustomerServiceImpl service = new CustomerServiceImpl(customers, null);

	@Test
	void verifiedOrganisationRejectsKeyPersonAadhaarChange() throws Exception {
		Customer customer = organisation("Verified", "PENDING");
		CustomerUpdateRequest request = patch("123456789013");

		IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
				() -> service.update(customer.getId(), request, "admin-1"));

		assertEquals("Key person Aadhaar cannot be changed after KYC verification", error.getMessage());
		assertEquals("123456789012", customer.getKeyPersons().getFirst().getAadhaar());
		verify(customers, never()).save(any(Customer.class));
	}

	@Test
	void verifiedKeyPersonRejectsAadhaarChangeWhileOrganisationIsPending() throws Exception {
		Customer customer = organisation("Pending", "VERIFIED");

		assertThrows(IllegalArgumentException.class,
				() -> service.update(customer.getId(), patch("123456789013"), "admin-1"));
		verify(customers, never()).save(any(Customer.class));
	}

	@Test
	void verifiedOrganisationAllowsUnchangedMaskedAadhaar() throws Exception {
		Customer customer = organisation("Verified", "VERIFIED");
		when(customers.save(any(Customer.class))).thenAnswer(call -> call.getArgument(0));

		service.update(customer.getId(), patch("XXXX-XXXX-9012"), "admin-1");

		assertEquals("123456789012", customer.getKeyPersons().getFirst().getAadhaar());
		verify(customers).save(customer);
	}

	@Test
	void verifiedKeyPersonCannotBeRemovedToReplaceAadhaar() throws Exception {
		Customer customer = organisation("Verified", "VERIFIED");
		CustomerUpdateRequest request = json.readValue("{\"organisation\":{\"keyPersons\":[]}}",
				CustomerUpdateRequest.class);

		assertThrows(IllegalArgumentException.class,
				() -> service.update(customer.getId(), request, "admin-1"));
		verify(customers, never()).save(any(Customer.class));
	}

	private Customer organisation(String customerKycStatus, String personKycStatus) {
		Customer customer = new Customer();
		customer.setId("C000016");
		customer.setType("Organisation");
		customer.setDisplayName("Test Organisation");
		customer.setKycStatus(customerKycStatus);
		CustomerKeyPerson person = new CustomerKeyPerson();
		person.setPersonId("KP-1");
		person.setCustomer(customer);
		person.setSortOrder(0);
		person.setName("Test Person");
		person.setRole("Partner");
		person.setPan("ABCDE1234F");
		person.setAadhaar("123456789012");
		person.setAadhaarLast4("9012");
		person.setDob(LocalDate.of(1980, 1, 1));
		person.setMobile("9876543210");
		person.setEmail("person@example.com");
		person.setKycStatus(personKycStatus);
		customer.getKeyPersons().add(person);
		when(customers.findById(customer.getId())).thenReturn(Optional.of(customer));
		return customer;
	}

	private CustomerUpdateRequest patch(String aadhaar) throws Exception {
		return json.readValue("""
				{"organisation":{"keyPersons":[{"personId":"KP-1","name":"Test Person",
				"role":"Partner","pan":"ABCDE1234F","aadhaar":"%s",
				"dob":"1980-01-01","mobile":"9876543210","email":"person@example.com"}]}}
				""".formatted(aadhaar), CustomerUpdateRequest.class);
	}
}
