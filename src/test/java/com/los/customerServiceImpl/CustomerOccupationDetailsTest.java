package com.los.customerServiceImpl;

import com.los.customerEntity.Customer;
import com.los.customerRepository.CustomerRepository;
import com.los.customerRequest.CustomerCreateRequest;
import com.los.customerRequest.CustomerUpdateRequest;
import com.los.customerRequest.OccupationDetailsRequest;
import com.los.customerResponse.CustomerResponse;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class CustomerOccupationDetailsTest {

	private CustomerRepository repositoryStub(AtomicReference<Customer> stored) {
		return (CustomerRepository) Proxy.newProxyInstance(
				CustomerRepository.class.getClassLoader(),
				new Class<?>[]{CustomerRepository.class},
				(proxy, method, arguments) -> switch (method.getName()) {
					case "existsByPanIgnoreCase" -> false;
					case "existsByAadhaar", "existsByMobile" -> false;
					case "nextCustomerNumber" -> 1L;
					case "save" -> {
						Customer customer = (Customer) arguments[0];
						stored.set(customer);
						yield customer;
					}
					case "findById" -> Optional.ofNullable(stored.get());
					case "toString" -> "CustomerRepositoryTestProxy";
					case "hashCode" -> System.identityHashCode(proxy);
					case "equals" -> proxy == arguments[0];
					default -> throw new UnsupportedOperationException(
							"Unexpected repository method: " + method.getName()
					);
				}
		);
	}

	private CustomerCreateRequest request(String occupationType, OccupationDetailsRequest occupationDetails) {
		CustomerCreateRequest.AddressRequest address = new CustomerCreateRequest.AddressRequest(
				"Current", "12 Main Road", null, "Mangaluru", "Dakshina Kannada",
				"Karnataka", "India", "575001"
		);
		return new CustomerCreateRequest(
				"Individual", "Active", null, "Branch", null, "BR001",
				"Rajesh", "Kumar", "Hirpara",
				LocalDate.of(1990, 1, 15), "Male", "ABCDE1234F", "123456789012",
				"9876543210", "rajesh@example.com", null, null, null,
				null, null, null, null, null,
				address, address, address,
				new CustomerCreateRequest.EmploymentRequest(
						"Self-Employed", "Rajesh Consulting", "Owner",
						LocalDate.of(2020, 6, 15), null, null, null
				),
				new CustomerCreateRequest.FinancialRequest(
						new BigDecimal("50000"), BigDecimal.ZERO, BigDecimal.ZERO
				),
				occupationType, occupationDetails, "Business Income", new BigDecimal("600000"), null,
				new CustomerCreateRequest.AccountDetailsRequest(
						"Main Branch", "BR001", "ABCD0123456", "Savings", "Single"
				),
				new CustomerCreateRequest.NomineeRequest("Priya Hirpara", "Spouse"),
				"Not Started",
				new CustomerCreateRequest.LocationVerificationRequest(false, null, null, null, null),
				null, null
		);
	}

	private OccupationDetailsRequest selfEmployedDetails(String practiceName, String natureOfWork) {
		return new OccupationDetailsRequest(
				practiceName, natureOfWork, LocalDate.of(2020, 1, 1),
				null, null, null,
				null, null, null, null, null,
				null, null, null,
				null, null, null,
				null
		);
	}

	private OccupationDetailsRequest studentDetails(String institutionName, String courseProgram) {
		return new OccupationDetailsRequest(
				null, null, null,
				null, null, null,
				null, null, null, null, null,
				institutionName, courseProgram, "2027",
				null, null, null,
				null
		);
	}

	/** Builds a PATCH request that only touches occupationType/occupationDetails; every other field is left unset. */
	private CustomerUpdateRequest occupationPatch(String occupationType, OccupationDetailsRequest occupationDetails) {
		return new CustomerUpdateRequest(
				null, null, null, null, null, null,                    // type..registeredBranch
				null, null, null, null, null, null, null, null, null, null, // firstName..alternateMobile
				null, null, null, null, null, null, null,              // memberId..numberOfDependents
				null, null, null,                                      // address, currentAddress, permanentAddress
				null, null,                                            // employment, financial
				occupationType, occupationDetails,
				null, null,                                            // sourceOfIncome, annualIncome
				null, null, null,                                      // organisation, accountDetails, nominee
				null, null, null, null                                 // eSignStatus, locationVerification, kycDetails, alternateEmail
		);
	}

	@Test
	void createRejectsSelfEmployedWithoutRequiredOccupationDetails() {
		CustomerServiceImpl service = new CustomerServiceImpl(repositoryStub(new AtomicReference<>()));

		IllegalArgumentException exception = assertThrows(
				IllegalArgumentException.class,
				() -> service.create(request("Self-Employed", null), "admin-1")
		);

		assertEquals(
				"occupationDetails.practiceName and occupationDetails.natureOfWork are required when occupationType is Self-Employed",
				exception.getMessage()
		);
	}

	@Test
	void createPersistsAndReturnsSelfEmployedOccupationDetails() {
		CustomerServiceImpl service = new CustomerServiceImpl(repositoryStub(new AtomicReference<>()));

		CustomerResponse created = service.create(
				request("Self-Employed", selfEmployedDetails("Rajesh Consulting", "Tax advisory")),
				"admin-1"
		);

		assertEquals("Self-Employed", created.occupationType());
		assertEquals("Rajesh Consulting", created.occupationDetails().practiceName());
		assertEquals("Tax advisory", created.occupationDetails().natureOfWork());
		assertEquals(LocalDate.of(2020, 1, 1), created.occupationDetails().selfEmployedStartDate());
	}

	@Test
	void createLeavesOccupationDetailsNullWhenOccupationTypeDoesNotRequireThem() {
		CustomerServiceImpl service = new CustomerServiceImpl(repositoryStub(new AtomicReference<>()));

		CustomerResponse created = service.create(request("Homemaker", null), "admin-1");

		assertEquals("Homemaker", created.occupationType());
		assertNull(created.occupationDetails());
	}

	@Test
	void patchClearsStaleOccupationDetailsWhenOccupationTypeChanges() {
		AtomicReference<Customer> stored = new AtomicReference<>();
		CustomerServiceImpl service = new CustomerServiceImpl(repositoryStub(stored));
		CustomerResponse created = service.create(
				request("Self-Employed", selfEmployedDetails("Rajesh Consulting", "Tax advisory")),
				"admin-1"
		);

		CustomerResponse updated = service.update(
				created.id(),
				occupationPatch("Student", studentDetails("Mangalore University", "MBA")),
				"admin-1"
		);

		assertEquals("Student", updated.occupationType());
		assertEquals("Mangalore University", updated.occupationDetails().institutionName());
		assertEquals("MBA", updated.occupationDetails().courseProgram());
		assertNull(updated.occupationDetails().practiceName());
		assertNull(updated.occupationDetails().natureOfWork());
	}

	@Test
	void patchRejectsOccupationTypeChangeWithoutTheNewTypesRequiredFields() {
		CustomerServiceImpl service = new CustomerServiceImpl(repositoryStub(new AtomicReference<>()));
		CustomerResponse created = service.create(
				request("Self-Employed", selfEmployedDetails("Rajesh Consulting", "Tax advisory")),
				"admin-1"
		);

		IllegalArgumentException exception = assertThrows(
				IllegalArgumentException.class,
				() -> service.update(
						created.id(),
						occupationPatch("Student", null),
						"admin-1"
				)
		);

		assertEquals(
				"occupationDetails.institutionName and occupationDetails.courseProgram are required when occupationType is Student",
				exception.getMessage()
		);
	}

	@Test
	void patchUpdatesOneOccupationDetailFieldWithoutDisturbingTheRest() {
		CustomerServiceImpl service = new CustomerServiceImpl(repositoryStub(new AtomicReference<>()));
		CustomerResponse created = service.create(
				request("Self-Employed", selfEmployedDetails("Rajesh Consulting", "Tax advisory")),
				"admin-1"
		);

		OccupationDetailsRequest natureOfWorkOnly = new OccupationDetailsRequest(
				null, "Audit and assurance", null,
				null, null, null,
				null, null, null, null, null,
				null, null, null,
				null, null, null,
				null
		);

		CustomerResponse updated = service.update(
				created.id(),
				occupationPatch(null, natureOfWorkOnly),
				"admin-1"
		);

		assertEquals("Rajesh Consulting", updated.occupationDetails().practiceName());
		assertEquals("Audit and assurance", updated.occupationDetails().natureOfWork());
	}
}
