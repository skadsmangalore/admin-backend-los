package com.los.customerRepository;

import com.los.customerException.CustomerIdCounterUnavailableException;
import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class CustomerNumberAllocatorTest {
    @Test
    void allocatesAfterCurrentMaximumAndPersistsEachNumber() {
        CustomerRepository repository = mock(CustomerRepository.class, CALLS_REAL_METHODS);
        AtomicLong counter = new AtomicLong(42);
        when(repository.lockCustomerNumber()).thenAnswer(invocation -> counter.get());
        when(repository.updateCustomerNumber(anyLong())).thenAnswer(invocation -> {
            counter.set(invocation.getArgument(0));
            return 1;
        });

        assertEquals(43, repository.nextCustomerNumber());
        assertEquals(44, repository.nextCustomerNumber());
        assertEquals(44, counter.get());
    }

    @Test
    void refusesToAllocateWithoutInitializedCounter() {
        CustomerRepository repository = mock(CustomerRepository.class, CALLS_REAL_METHODS);
        assertThrows(CustomerIdCounterUnavailableException.class, repository::nextCustomerNumber);
        verify(repository).lockCustomerNumber();
    }
}
