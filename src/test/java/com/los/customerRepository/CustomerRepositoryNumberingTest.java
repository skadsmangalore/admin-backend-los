package com.los.customerRepository;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Answers.CALLS_REAL_METHODS;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;

class CustomerRepositoryNumberingTest {
	@Test
	void skipsCustomerIdsStillReferencedByOldKycCasesOrDocuments() {
		CustomerRepository repository = mock(CustomerRepository.class, CALLS_REAL_METHODS);
		doReturn(0L).when(repository).lockCustomerNumber();
		doReturn(false).when(repository).existsById("C000001");
		doReturn(1L).when(repository).countHistoricalReferences("C000001");
		doReturn(false).when(repository).existsById("C000002");
		doReturn(0L).when(repository).countHistoricalReferences("C000002");
		doReturn(1).when(repository).updateCustomerNumber(2L);

		assertEquals(2L, repository.nextCustomerNumber());
	}
}
