package com.los.customerServiceImpl;

import com.los.customerRepository.CustomerRepository;
import com.los.customerRequest.CustomerIdentityAvailabilityRequest;
import org.junit.jupiter.api.Test;
import org.mockito.MockMakers;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.withSettings;

class CustomerIdentityAvailabilityTest {
    private final CustomerRepository customers = mock(CustomerRepository.class, withSettings().mockMaker(MockMakers.SUBCLASS));
    private final CustomerServiceImpl service = new CustomerServiceImpl(customers);

    @Test
    void checksPanAndAadhaarAgainstAllStoredCustomers() {
        when(customers.existsByPanIgnoreCase("ABCDE1234F")).thenReturn(true);
        when(customers.existsByAadhaar("123456789012")).thenReturn(true);

        var result = service.checkIdentityAvailability(
                new CustomerIdentityAvailabilityRequest(" abcde1234f ", "123456789012"));

        assertTrue(result.panExists());
        assertTrue(result.aadhaarExists());
        verify(customers).existsByPanIgnoreCase("ABCDE1234F");
        verify(customers).existsByAadhaar("123456789012");
    }

    @Test
    void organisationDoesNotTreatPlaceholderAadhaarAsDuplicate() {
        var result = service.checkIdentityAvailability(
                new CustomerIdentityAvailabilityRequest("ABCDE1234F", null));

        assertFalse(result.aadhaarExists());
    }
}
