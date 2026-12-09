package com.los.validation;

import com.los.branchRequest.BranchCreateRequest;
import com.los.branchRequest.BranchUpdateRequest;
import com.los.customerEntity.Customer;
import com.los.customerRepository.CustomerRepository;
import com.los.customerRequest.AccountDetailsUpdateRequest;
import com.los.customerRequest.AddressUpdateRequest;
import com.los.customerRequest.CustomerCreateRequest;
import com.los.customerRequest.CustomerUpdateRequest;
import com.los.customerRequest.EmploymentUpdateRequest;
import com.los.customerRequest.NomineeUpdateRequest;
import com.los.customerRequest.OrganisationUpdateRequest;
import com.los.customerServiceImpl.CustomerServiceImpl;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.lang.reflect.Proxy;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BranchAndCustomerValidationTest {

    private static Validator validator;

    @BeforeAll
    static void createValidator() {
        validator = Validation.buildDefaultValidatorFactory().getValidator();
    }

    @Test
    void alternateEmailIsOptionalAndValidatedOnCreateAndUpdate() throws Exception {
        ObjectMapper mapper = new ObjectMapper();
        CustomerCreateRequest badCreate = mapper.readValue("{\"alternateEmail\":\"not-an-email\"}", CustomerCreateRequest.class);
        CustomerUpdateRequest badUpdate = mapper.readValue("{\"alternateEmail\":\"not-an-email\"}", CustomerUpdateRequest.class);
        CustomerUpdateRequest emptyUpdate = mapper.readValue("{\"alternateEmail\":\"\"}", CustomerUpdateRequest.class);
        CustomerUpdateRequest validUpdate = mapper.readValue("{\"alternateEmail\":\"alternate@example.com\"}", CustomerUpdateRequest.class);
        assertTrue(hasViolation(validator.validate(badCreate), "alternateEmail"));
        assertTrue(hasViolation(validator.validate(badUpdate), "alternateEmail"));
        assertTrue(!hasViolation(validator.validate(emptyUpdate), "alternateEmail"));
        assertTrue(!hasViolation(validator.validate(validUpdate), "alternateEmail"));
    }

    @Test
    void branchCreateRejectsInvalidIfsc() {
        BranchCreateRequest request = new BranchCreateRequest(
                "Head Office",
                "BR001",
                "Example Bank",
                "Main Branch",
                "INVALID",
                "Rajkot",
                "9876543210",
                "branch@example.com",
                "Manager",
                "manager@example.com",
                "Password@1",
                "9876543210",
                "09:00-17:00",
                LocalDate.now(),
                "Main Road",
                "Rajkot",
                "Gujarat",
                "360001",
                "India"
        );

        assertTrue(hasViolation(validator.validate(request), "ifscCode"));
    }

    @Test
    void branchUpdateRejectsInvalidIfsc() {
        BranchUpdateRequest request = new BranchUpdateRequest(
                null, null, null, "ABCD0123", null, null, null, null,
                null, null, null, null, null, null, null, null, null
        );

        assertTrue(hasViolation(validator.validate(request), "ifscCode"));
    }

    @Test
    void customerUpdateRejectsInvalidTopLevelValues() {
        CustomerUpdateRequest request = new CustomerUpdateRequest(
                "Unknown",
                "Deleted",
                null,
                "Unknown",
                null,
                null,
                LocalDate.now().plusDays(1),
                null,
                "abc",
                "phone",
                "not-an-email",
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null
        );

        var violations = validator.validate(request);
        assertTrue(hasViolation(violations, "type"));
        assertTrue(hasViolation(violations, "status"));
        assertTrue(hasViolation(violations, "source"));
        assertTrue(hasViolation(violations, "dob"));
        assertTrue(hasViolation(violations, "aadhaar"));
        assertTrue(hasViolation(violations, "mobile"));
        assertTrue(hasViolation(violations, "email"));
    }

    @Test
    void customerUpdateAcceptsEveryFrontendOccupationType() {
        List.of(
                "Salaried Employee",
                "Self-Employed",
                "Professional",
                "Government Employee",
                "Farmer / Agriculturist",
                "Homemaker",
                "Student",
                "Retired / Pensioner",
                "Other"
        ).forEach(occupationType -> assertTrue(
                validator.validate(customerUpdateWithOccupation(occupationType)).isEmpty(),
                () -> "Expected occupationType to be accepted: " + occupationType
        ));

        assertTrue(hasViolation(
                validator.validate(customerUpdateWithOccupation("Invalid occupation")),
                "occupationType"
        ));
    }

    @Test
    void partialAddressPatchPreservesOmittedAddressFields() {
        Customer customer = new Customer();
        customer.setId("C000001");
        customer.setAddressLine1("Old line 1");
        customer.setAddressLine2("Old line 2");
        customer.setCity("Old city");
        CustomerRepository repository = repositoryFor(customer);

        CustomerUpdateRequest request = new CustomerUpdateRequest(
				null, null, null, null, null, null, null,
                null, null, null, null,
                new AddressUpdateRequest(null, null, null, "New city", null, null, null, null),
                null, null, null, null, null, null, null, null, null, null, null, null, null
        );

        new CustomerServiceImpl(repository).update("C000001", request, "admin-id");

        assertEquals("Old line 1", customer.getAddressLine1());
        assertEquals("Old line 2", customer.getAddressLine2());
        assertEquals("New city", customer.getCity());
    }

    @Test
    void partialPatchRejectsWhitespaceOnlyRequiredValues() {
        assertTrue(hasViolation(
                validator.validate(new AddressUpdateRequest(null, " ", null, null, null, null, null, null)),
                "line1"
        ));
        assertTrue(hasViolation(
				validator.validate(new EmploymentUpdateRequest(null, " ", null, null, null, null, null)),
                "employerOrBusinessName"
        ));
        assertTrue(hasViolation(
                validator.validate(new AccountDetailsUpdateRequest(" ", null, null, null, null)),
                "branchName"
        ));
        assertTrue(hasViolation(
                validator.validate(new NomineeUpdateRequest(" ", null)),
                "name"
        ));
        assertTrue(hasViolation(
                validator.validate(new OrganisationUpdateRequest(
                        " ", null, null, null, null, null, null, null
                )),
                "entityName"
        ));
    }

	@Test
	void customerAccountDetailsAllowMissingHeadOfficeBranchName() {
		assertTrue(validator.validate(new CustomerCreateRequest.AccountDetailsRequest(
				"", "HO-0001", "ABCD0123456", "Savings", "Single"
		)).isEmpty());
		assertTrue(validator.validate(new CustomerCreateRequest.AccountDetailsRequest(
				null, "HO-0001", "ABCD0123456", "Savings", "Single"
		)).isEmpty());
		assertTrue(hasViolation(
				validator.validate(new CustomerCreateRequest.AccountDetailsRequest(
						"   ", "BRN-0001", "ABCD0123456", "Savings", "Single"
				)),
				"branchName"
		));
	}

    private static CustomerRepository repositoryFor(Customer customer) {
        return (CustomerRepository) Proxy.newProxyInstance(
                CustomerRepository.class.getClassLoader(),
                new Class<?>[]{CustomerRepository.class},
                (proxy, method, arguments) -> switch (method.getName()) {
                    case "findById" -> Optional.of(customer);
                    case "save" -> arguments[0];
                    case "toString" -> "CustomerRepositoryTestProxy";
                    case "hashCode" -> System.identityHashCode(proxy);
                    case "equals" -> proxy == arguments[0];
                    default -> throw new UnsupportedOperationException(
                            "Unexpected repository method: " + method.getName()
                    );
                }
        );
    }

    private static CustomerUpdateRequest customerUpdateWithOccupation(String occupationType) {
        return new CustomerUpdateRequest(
				null, null, null, null, null, null, null,
                null, null, null, null, null, null, null, null,
                null, occupationType, null, null, null, null, null, null,
                null, null
        );
    }

    private static boolean hasViolation(
            java.util.Set<? extends jakarta.validation.ConstraintViolation<?>> violations,
            String field
    ) {
        return violations.stream().anyMatch(violation -> violation.getPropertyPath().toString().equals(field));
    }
}
