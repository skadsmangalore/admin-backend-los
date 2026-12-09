package com.los.customerServiceImpl;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.los.customerEntity.Customer;
import com.los.customerException.DuplicatePanException;
import com.los.customerException.DuplicateAadhaarException;
import com.los.customerRepository.CustomerRepository;
import com.los.customerRequest.CustomerUpdateRequest;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;
import org.mockito.MockMakers;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.withSettings;

class CustomerPanUpdateTest {

	private final ObjectMapper json = new ObjectMapper();

	@Test
	void patchUpdatesAndNormalizesPan() throws Exception {
		Customer customer = customer("C000516", "ZZZZZ9999Z");
		CustomerRepository repository = repositoryMock();
		when(repository.findById(customer.getId())).thenReturn(Optional.of(customer));
		when(repository.findByPanIgnoreCase("ABCDE1234Z")).thenReturn(Optional.empty());
		when(repository.save(any(Customer.class))).thenAnswer(invocation -> invocation.getArgument(0));

		CustomerUpdateRequest request = json.readValue(
				"{\"pan\":\"abcde1234z\"}", CustomerUpdateRequest.class);
		var response = new CustomerServiceImpl(repository).update(customer.getId(), request, "admin-1");

		assertEquals("ABCDE1234Z", customer.getPan());
		assertEquals("ABCDE1234Z", response.pan());
	}

	@Test
	void patchRejectsPanBelongingToAnotherCustomer() throws Exception {
		Customer customer = customer("C000516", "ZZZZZ9999Z");
		Customer otherCustomer = customer("C000517", "ABCDE1234Z");
		CustomerRepository repository = repositoryMock();
		when(repository.findById(customer.getId())).thenReturn(Optional.of(customer));
		when(repository.findByPanIgnoreCase("ABCDE1234Z")).thenReturn(Optional.of(otherCustomer));

		CustomerUpdateRequest request = json.readValue(
				"{\"pan\":\"ABCDE1234Z\"}", CustomerUpdateRequest.class);

		assertThrows(DuplicatePanException.class,
				() -> new CustomerServiceImpl(repository).update(customer.getId(), request, "admin-1"));
		assertEquals("ZZZZZ9999Z", customer.getPan());
		verify(repository, never()).save(any(Customer.class));
	}

	@Test
	void patchRejectsAadhaarBelongingToAnotherCustomer() throws Exception {
		Customer customer = customer("C000516", "ZZZZZ9999Z");
		customer.setAadhaar("123456789012");
		CustomerRepository repository = repositoryMock();
		when(repository.findById(customer.getId())).thenReturn(Optional.of(customer));
		when(repository.existsByAadhaarAndIdNot("123456789013", customer.getId())).thenReturn(true);

		CustomerUpdateRequest request = json.readValue(
				"{\"aadhaar\":\"123456789013\"}", CustomerUpdateRequest.class);
		assertThrows(DuplicateAadhaarException.class,
				() -> new CustomerServiceImpl(repository).update(customer.getId(), request, "admin-1"));
		assertEquals("123456789012", customer.getAadhaar());
		verify(repository, never()).save(any(Customer.class));
	}

	@Test
	void patchRejectsAadhaarChangeAfterKycVerification() throws Exception {
		Customer customer = customer("C000516", "ZZZZZ9999Z");
		customer.setAadhaar("123456789012");
		customer.setKycStatus("Verified");
		CustomerRepository repository = repositoryMock();
		when(repository.findById(customer.getId())).thenReturn(Optional.of(customer));

		CustomerUpdateRequest request = json.readValue(
				"{\"aadhaar\":\"123456789013\"}", CustomerUpdateRequest.class);
		IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
				() -> new CustomerServiceImpl(repository).update(customer.getId(), request, "admin-1"));

		assertEquals("Aadhaar cannot be changed after KYC verification", error.getMessage());
		assertEquals("123456789012", customer.getAadhaar());
		verify(repository, never()).save(any(Customer.class));
	}

	@Test
	void patchAllowsOtherChangesAfterKycVerification() throws Exception {
		Customer customer = customer("C000516", "ZZZZZ9999Z");
		customer.setAadhaar("123456789012");
		customer.setKycStatus("Verified");
		CustomerRepository repository = repositoryMock();
		when(repository.findById(customer.getId())).thenReturn(Optional.of(customer));
		when(repository.save(any(Customer.class))).thenAnswer(invocation -> invocation.getArgument(0));

		CustomerUpdateRequest request = json.readValue(
				"{\"aadhaar\":\"123456789012\",\"firstName\":\"Updated\"}", CustomerUpdateRequest.class);
		new CustomerServiceImpl(repository).update(customer.getId(), request, "admin-1");

		assertEquals("123456789012", customer.getAadhaar());
		assertEquals("Updated", customer.getFirstName());
		verify(repository).save(customer);
	}

	@Test
	void patchRejectsInvalidPanFormat() throws Exception {
		CustomerUpdateRequest request = json.readValue(
				"{\"pan\":\"1234\"}", CustomerUpdateRequest.class);
		Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

		assertTrue(validator.validate(request).stream()
				.anyMatch(violation -> "pan".equals(violation.getPropertyPath().toString())));
	}

	private static Customer customer(String id, String pan) {
		Customer customer = new Customer();
		customer.setId(id);
		customer.setType("Individual");
		customer.setStatus("Active");
		customer.setSource("Branch");
		customer.setDisplayName("Test Customer");
		customer.setFirstName("Test");
		customer.setLastName("Customer");
		customer.setPan(pan);
		return customer;
	}

	private static CustomerRepository repositoryMock() {
		return mock(CustomerRepository.class, withSettings().mockMaker(MockMakers.SUBCLASS));
	}
}
