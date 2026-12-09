package com.los.customerServiceImpl;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.los.customerEntity.Customer;
import com.los.customerException.DuplicateMemberIdException;
import com.los.customerException.DuplicateMembershipNumberException;
import com.los.customerRepository.CustomerRepository;
import com.los.customerRequest.CustomerUpdateRequest;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

class CustomerMemberUniquenessTest {
    private final CustomerRepository customers = mock(CustomerRepository.class);
    private final CustomerServiceImpl service = new CustomerServiceImpl(customers);
    private final ObjectMapper mapper = new ObjectMapper();

    @Test
    void editCannotAssignAnotherCustomersMemberId() throws Exception {
        Customer customer = individual("C000001");
        when(customers.findById(customer.getId())).thenReturn(Optional.of(customer));
        when(customers.countByNormalizedMemberIdExcluding("MEM001", customer.getId())).thenReturn(1L);

        CustomerUpdateRequest request = mapper.readValue("{\"memberId\":\" MEM001 \"}", CustomerUpdateRequest.class);

        assertThrows(DuplicateMemberIdException.class, () -> service.update(customer.getId(), request, "admin"));
        verify(customers, never()).save(any(Customer.class));
    }

    @Test
    void editCannotAssignAnotherCustomersMembershipNumber() throws Exception {
        Customer customer = individual("C000002");
        when(customers.findById(customer.getId())).thenReturn(Optional.of(customer));
        when(customers.countByNormalizedMembershipNumberExcluding("MS001", customer.getId())).thenReturn(1L);

        CustomerUpdateRequest request = mapper.readValue("{\"membershipNumber\":\" MS001 \"}", CustomerUpdateRequest.class);

        assertThrows(DuplicateMembershipNumberException.class, () -> service.update(customer.getId(), request, "admin"));
        verify(customers, never()).save(any(Customer.class));
    }

    private Customer individual(String id) {
        Customer customer = new Customer();
        customer.setId(id);
        customer.setType("Individual");
        customer.setMemberId("OLD-ID");
        customer.setMembershipNumber("OLD-NO");
        return customer;
    }
}
