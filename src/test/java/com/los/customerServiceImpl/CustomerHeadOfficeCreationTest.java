package com.los.customerServiceImpl;

import com.los.branchEntity.Branch;
import com.los.branchRepository.BranchRepository;
import com.los.customerEntity.Customer;
import com.los.customerException.DuplicateAadhaarException;
import com.los.customerRepository.CustomerRepository;
import com.los.customerRequest.CustomerCreateRequest;
import org.junit.jupiter.api.Test;
import org.mockito.MockMakers;

import java.math.BigDecimal;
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

class CustomerHeadOfficeCreationTest {
	private final CustomerRepository customers = mock(CustomerRepository.class, withSettings().mockMaker(MockMakers.SUBCLASS));
	private final BranchRepository branches = mock(BranchRepository.class, withSettings().mockMaker(MockMakers.SUBCLASS));
	private final CustomerServiceImpl service = new CustomerServiceImpl(customers, branches);

	@Test
	void headOfficeWithNoBranchNameCanCreateCustomer() {
		Branch headOffice = branch("Head Office");
		when(branches.findByBranchIdIgnoreCase("HO001")).thenReturn(Optional.of(headOffice));
		when(customers.nextCustomerNumber()).thenReturn(1L);
		when(customers.save(any(Customer.class))).thenAnswer(call -> call.getArgument(0));

		var created = service.create(request(""), "admin-id");

		assertEquals("Head Office", created.registeredBranch());
		assertEquals("HO001", created.accountDetails().branchId());
		verify(branches).findByBranchIdIgnoreCase("HO001");
	}

	@Test
	void duplicateAadhaarRejectsCreationBeforeAllocatingAnId() {
		when(branches.findByBranchIdIgnoreCase("HO001"))
				.thenReturn(Optional.of(branch("Head Office")));
		when(customers.existsByAadhaar("123456789012")).thenReturn(true);

		assertThrows(DuplicateAadhaarException.class,
				() -> service.create(request(""), "admin-id"));
		verify(customers, never()).nextCustomerNumber();
	}

	@Test
	void subBranchWithNoRegisteredBranchIsStillRejected() {
		when(branches.findByBranchIdIgnoreCase("HO001"))
				.thenReturn(Optional.of(branch("Sub Branch")));

		IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
				() -> service.create(request(null), "admin-id"));

		assertEquals("registeredBranch is required when source is Branch", error.getMessage());
	}

	@Test
	void unknownBranchWithNoRegisteredBranchIsRejected() {
		when(branches.findByBranchIdIgnoreCase("HO001")).thenReturn(Optional.empty());

		assertThrows(IllegalArgumentException.class, () -> service.create(request(""), "admin-id"));
	}

	private static Branch branch(String type) {
		Branch branch = new Branch();
		branch.setType(type);
		branch.setBranchId("HO001");
		return branch;
	}

	private static CustomerCreateRequest request(String registeredBranch) {
		var address = new CustomerCreateRequest.AddressRequest(
				"Current", "12 Main Road", null, "Mangaluru", null,
				"Karnataka", "India", "575001");
		var permanentAddress = new CustomerCreateRequest.AddressRequest(
				"Permanent", "12 Main Road", null, "Mangaluru", null,
				"Karnataka", "India", "575001");
		return new CustomerCreateRequest(
				"Individual", "Active", null, "Branch", null, registeredBranch,
				"Rajesh", null, "Sharma", LocalDate.of(1990, 1, 15), "Male",
				"ABCDE1234F", "123456789012", "9876543210", "rajesh@example.com",
				null, null, null, null, null, null, null, null,
				null, address, permanentAddress,
				new CustomerCreateRequest.EmploymentRequest(
						"Salaried", "Example Ltd", "Engineer", null, null, null, null),
				new CustomerCreateRequest.FinancialRequest(BigDecimal.ONE, BigDecimal.ZERO, BigDecimal.ZERO),
				"Salaried", null, "Salary", BigDecimal.ONE, null,
				new CustomerCreateRequest.AccountDetailsRequest("", "HO001", "ABCD0123456", "Savings", "Single"),
				new CustomerCreateRequest.NomineeRequest("Priya Sharma", "Spouse"),
				"Not Started",
				new CustomerCreateRequest.LocationVerificationRequest(false, null, null, null, null),
				null, null);
	}
}
