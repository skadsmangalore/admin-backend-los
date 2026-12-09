package com.los.customerServiceImpl;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.los.customerEntity.Customer;
import com.los.customerException.DuplicateMobileException;
import com.los.customerRepository.CustomerRepository;
import com.los.customerRequest.CustomerCreateRequest;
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

class CustomerMobileAndAgeValidationTest {
    private final ObjectMapper json = new ObjectMapper().findAndRegisterModules();
    private final CustomerRepository customers = mock(CustomerRepository.class,
            withSettings().mockMaker(MockMakers.SUBCLASS));
    private final CustomerServiceImpl service = new CustomerServiceImpl(customers, null);

    @Test
    void editRejectsAnotherCustomersMobile() throws Exception {
        Customer customer = individual();
        when(customers.findById(customer.getId())).thenReturn(Optional.of(customer));
        when(customers.existsByMobileAndIdNot("9876543210", customer.getId())).thenReturn(true);
        CustomerUpdateRequest patch = json.readValue("{\"mobile\":\"9876543210\"}", CustomerUpdateRequest.class);

        assertThrows(DuplicateMobileException.class, () -> service.update(customer.getId(), patch, "admin"));
        verify(customers, never()).save(any(Customer.class));
    }

    @Test
    void editRejectsUnderageDateOfBirth() throws Exception {
        Customer customer = individual();
        when(customers.findById(customer.getId())).thenReturn(Optional.of(customer));
        String underage = LocalDate.now().minusYears(18).plusDays(1).toString();
        CustomerUpdateRequest patch = json.readValue("{\"dob\":\"" + underage + "\"}", CustomerUpdateRequest.class);

        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> service.update(customer.getId(), patch, "admin"));
        assertEquals("Customer must be at least 18 years old", error.getMessage());
        verify(customers, never()).save(any(Customer.class));
    }

    @Test
    void createRejectsUnderageIndividual() throws Exception {
        String underage = LocalDate.now().minusYears(18).plusDays(1).toString();
        CustomerCreateRequest request = json.readValue("{\"type\":\"Individual\",\"dob\":\""
                + underage + "\",\"currentAddress\":{}}", CustomerCreateRequest.class);

        assertThrows(IllegalArgumentException.class, () -> service.create(request, "admin"));
        verify(customers, never()).save(any(Customer.class));
    }

    private Customer individual() {
        Customer customer = new Customer();
        customer.setId("C000014");
        customer.setType("Individual");
        customer.setDob(LocalDate.of(1990, 1, 1));
        customer.setMobile("9123456780");
        return customer;
    }
}
