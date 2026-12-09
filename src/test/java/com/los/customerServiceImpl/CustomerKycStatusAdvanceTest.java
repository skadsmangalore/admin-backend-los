package com.los.customerServiceImpl;

import com.los.customerEntity.Customer;
import com.los.customerRepository.CustomerRepository;
import com.los.kycResponse.KycCaseResponse;
import com.los.kycService.KycService;
import org.junit.jupiter.api.Test;
import org.mockito.MockMakers;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.withSettings;

class CustomerKycStatusAdvanceTest {
    private static final String CUSTOMER_ID = "C000007";
    private static final String CASE_ID = "KYC-TEST-7";

    private final CustomerRepository customers = mock(CustomerRepository.class,
            withSettings().mockMaker(MockMakers.SUBCLASS));
    private final KycService kyc = mock(KycService.class);
    private final CustomerServiceImpl service = new CustomerServiceImpl(customers, null, null, null, kyc);

    @Test
    void markingPendingCustomerInReviewAdvancesBothRecords() {
        Customer customer = customer("Pending");
        when(kyc.currentCase(CUSTOMER_ID)).thenReturn(kycCase("PENDING"));
        when(kyc.submit(CASE_ID, 0L, "reviewer-1")).thenReturn(kycCase("IN_REVIEW"));

        assertEquals("In Review", service.advanceKycStatus(CUSTOMER_ID, "reviewer-1").kycStatus());
        verify(kyc).syncUnassignedDocuments(CASE_ID);
        verify(kyc).submit(CASE_ID, 0L, "reviewer-1");
        verify(customers).save(customer);
    }

    @Test
    void repairsLegacyCustomerInReviewAndCasePendingMismatch() {
        customer("In Review");
        when(kyc.currentCase(CUSTOMER_ID)).thenReturn(kycCase("PENDING"));
        when(kyc.submit(CASE_ID, 0L, "reviewer-1")).thenReturn(kycCase("IN_REVIEW"));

        assertEquals("In Review", service.advanceKycStatus(CUSTOMER_ID, "reviewer-1").kycStatus());
        verify(kyc).syncUnassignedDocuments(CASE_ID);
        verify(kyc).submit(CASE_ID, 0L, "reviewer-1");
        verify(customers, never()).save(org.mockito.ArgumentMatchers.any(Customer.class));
    }

    private Customer customer(String status) {
        Customer customer = new Customer();
        customer.setId(CUSTOMER_ID);
        customer.setType("Individual");
        customer.setKycStatus(status);
        when(customers.findById(CUSTOMER_ID)).thenReturn(Optional.of(customer));
        return customer;
    }

    private KycCaseResponse kycCase(String status) {
        return new KycCaseResponse(CASE_ID, CUSTOMER_ID, "INDIVIDUAL", status,
                "HYBRID", null, null, true, null, null, null, null, null,
                null, null, null, null, 0L, List.of(), List.of());
    }
}
