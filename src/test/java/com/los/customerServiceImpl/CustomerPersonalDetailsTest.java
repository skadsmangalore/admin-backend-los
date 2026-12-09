package com.los.customerServiceImpl;

import com.los.customerEntity.Customer;
import com.los.customerRepository.CustomerRepository;
import com.los.customerRequest.CustomerCreateRequest;
import com.los.customerRequest.CustomerUpdateRequest;
import com.los.customerRequest.EmploymentUpdateRequest;
import com.los.customerResponse.CustomerResponse;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.lang.reflect.Proxy;
import java.time.LocalDate;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CustomerPersonalDetailsTest {
	@Test
	void employmentJsonReadsExistingLoansAnswer() throws Exception {
		ObjectMapper mapper = new ObjectMapper();
		EmploymentUpdateRequest update = mapper.readValue("{\"hasExistingLoans\":\"Yes\"}", EmploymentUpdateRequest.class);
		CustomerCreateRequest.EmploymentRequest create = mapper.readValue("{\"type\":\"Salaried\",\"employerOrBusinessName\":\"Example\",\"hasExistingLoans\":\"No\"}", CustomerCreateRequest.EmploymentRequest.class);
		assertEquals("Yes", update.hasExistingLoans());
		assertEquals("No", create.hasExistingLoans());
	}

	@Test
	void createAndGetReturnAllPersonalDetailFields() throws Exception {
		AtomicReference<Customer> stored = new AtomicReference<>();
		CustomerRepository repository = (CustomerRepository) Proxy.newProxyInstance(
				CustomerRepository.class.getClassLoader(),
				new Class<?>[]{CustomerRepository.class},
				(proxy, method, arguments) -> switch (method.getName()) {
					case "existsByPanIgnoreCase" -> false;
					case "existsByAadhaar", "existsByMobile" -> false;
					case "countByNormalizedMemberId", "countByNormalizedMembershipNumber" -> 0L;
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

		CustomerCreateRequest.AddressRequest currentAddress = new CustomerCreateRequest.AddressRequest(
				"Current", "12 Main Road", null, "Mangaluru", "Dakshina Kannada",
				"Karnataka", "India", "575001"
		);
		CustomerCreateRequest.AddressRequest permanentAddress = new CustomerCreateRequest.AddressRequest(
				"Permanent", "12 Main Road", null, "Mangaluru", "Dakshina Kannada",
				"Karnataka", "India", "575001"
		);
		CustomerCreateRequest request = new CustomerCreateRequest(
				"Individual", "Active", null, "Branch", null, "BR001",
				"Rajesh", "Kumar", "Hirpara",
				LocalDate.of(1990, 1, 15), "Male", "ABCDE1234F", "123456789012",
				"9876543210", "rajesh@example.com", "9123456780", "MEM-1", "MSHIP-1",
				"Married", "Mahesh Hirpara", "Indian", "Resident", 2,
				null, currentAddress, permanentAddress,
				new CustomerCreateRequest.EmploymentRequest(
						"Salaried", "Example Ltd", "Engineer",
						LocalDate.of(2020, 6, 15), "EMP-1001", "Engineering",
						new BigDecimal("12500.50"), "Yes"
				),
				new CustomerCreateRequest.FinancialRequest(
						new BigDecimal("50000"), BigDecimal.ZERO, new BigDecimal("3000")
				),
				"Salaried", null, "Salary", new BigDecimal("600000"), null,
				new CustomerCreateRequest.AccountDetailsRequest(
						"Main Branch", "BR001", "ABCD0123456", "Savings", "Single"
				),
				new CustomerCreateRequest.NomineeRequest("Priya Hirpara", "Spouse"),
				"Not Started",
				new CustomerCreateRequest.LocationVerificationRequest(false, null, null, null, null),
				null, " alternate@example.com "
		);

		CustomerServiceImpl service = new CustomerServiceImpl(repository);
		CustomerResponse created = service.create(request, "admin-id");
		CustomerResponse fetched = service.getById(created.id());

		assertEquals("Rajesh Kumar Hirpara", fetched.name());
		assertEquals("Rajesh", fetched.firstName());
		assertEquals("Kumar", fetched.middleName());
		assertEquals("Hirpara", fetched.lastName());
		assertEquals("9123456780", fetched.alternateMobile());
		assertEquals("alternate@example.com", fetched.alternateEmail());
		assertEquals("MEM-1", fetched.memberId());
		assertEquals("MSHIP-1", fetched.membershipNumber());
		assertEquals("Married", fetched.maritalStatus());
		assertEquals("Mahesh Hirpara", fetched.fatherOrSpouseName());
		assertEquals("Indian", fetched.nationality());
		assertEquals("Resident", fetched.residentialStatus());
		assertEquals(2, fetched.numberOfDependents());
		assertEquals(LocalDate.of(2020, 6, 15), fetched.employment().startDate());
		assertEquals("EMP-1001", fetched.employment().employeeId());
		assertEquals("Engineering", fetched.employment().department());
		assertEquals(new BigDecimal("12500.50"), fetched.employment().existingEmployerLoans());
		assertEquals("Yes", fetched.employment().hasExistingLoans());
		assertEquals(new BigDecimal("3000"), fetched.financial().existingMonthlyObligations());

		CustomerResponse updated = service.update(
				created.id(),
				new CustomerUpdateRequest(
						null, null, null, null, null, null,
						null, null, null, null, null,
						null, null, null,
						new EmploymentUpdateRequest(
								null, null, null, LocalDate.of(2021, 7, 1),
								"EMP-2002", "Product", new BigDecimal("8500.00"), "No"
						),
						null, null, null, null, null, null, null, null, null, null
				),
				"admin-id"
		);

		assertEquals(LocalDate.of(2021, 7, 1), updated.employment().startDate());
		assertEquals("EMP-2002", updated.employment().employeeId());
		assertEquals("Product", updated.employment().department());
		assertEquals(new BigDecimal("8500.00"), updated.employment().existingEmployerLoans());
		assertEquals("No", updated.employment().hasExistingLoans());
		assertEquals(0, BigDecimal.ZERO.compareTo(updated.financial().existingMonthlyObligations()));
		assertEquals("alternate@example.com", updated.alternateEmail());
		ObjectMapper mapper = new ObjectMapper();
		CustomerUpdateRequest change = mapper.readValue("{\"alternateEmail\":\"NEW@EXAMPLE.COM\"}", CustomerUpdateRequest.class);
		assertEquals("new@example.com", service.update(created.id(), change, "admin-id").alternateEmail());
		CustomerUpdateRequest clear = mapper.readValue("{\"alternateEmail\":\"\"}", CustomerUpdateRequest.class);
		assertEquals(null, service.update(created.id(), clear, "admin-id").alternateEmail());
	}
}
