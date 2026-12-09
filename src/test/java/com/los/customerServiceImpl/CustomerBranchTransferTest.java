package com.los.customerServiceImpl;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.los.branchEntity.Branch;
import com.los.branchRepository.BranchRepository;
import com.los.customerEntity.Customer;
import com.los.customerRepository.CustomerRepository;
import com.los.customerRequest.CustomerUpdateRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockMakers;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class CustomerBranchTransferTest {
    private final CustomerRepository customers = mock(CustomerRepository.class, withSettings().mockMaker(MockMakers.SUBCLASS));
    private final BranchRepository branches = mock(BranchRepository.class, withSettings().mockMaker(MockMakers.SUBCLASS));
    private final CustomerServiceImpl service = new CustomerServiceImpl(customers, branches);
    private final Customer customer = new Customer();
    private final Branch destination = new Branch();

    @BeforeEach void setup() {
        customer.setId("C000010");
        customer.setType("Individual");
        customer.setDisplayName("Test Customer");
        customer.setRegisteredBranch("HO-0001");
        customer.setAccountBranchId("HO-0001");
        customer.setAccountBranchName("Head Office");
        customer.setAccountIfscCode("SKAD0000001");
        when(customers.findById("C000010")).thenReturn(Optional.of(customer));
        when(customers.save(any(Customer.class))).thenAnswer(call -> call.getArgument(0));
        destination.setBranchId("BRN-0001");
        destination.setBranchName("Udupi");
        destination.setBankName("SKADS");
        destination.setIfscCode("SKAD0000002");
        destination.setStatus("Active");
        when(branches.findByBranchIdIgnoreCase("BRN-0001")).thenReturn(Optional.of(destination));
    }

    @Test void transferUsesBranchMasterAndRecordsActivity() {
        var result = service.transferBranch("C000010", " BRN-0001 ", "admin-1");
        assertEquals("BRN-0001", result.accountDetails().branchId());
        assertEquals("Udupi", result.accountDetails().branchName());
        assertEquals("SKAD0000002", result.accountDetails().ifscCode());
        assertEquals("BRN-0001", result.registeredBranch());
        assertEquals("admin-1", customer.getUpdatedBy());
        assertEquals(1, customer.getActivity().size());
        assertTrue(customer.getActivity().get(0).getDescription().contains("HO-0001 to BRN-0001"));
    }

    @Test void inactiveBranchCannotBeAssigned() {
        destination.setStatus("Inactive");
        assertThrows(IllegalArgumentException.class, () -> service.transferBranch("C000010", "BRN-0001", "admin-1"));
        verify(customers, never()).save(any());
    }

    @Test void profilePatchCannotBypassBranchTransfer() throws Exception {
        var patch = new ObjectMapper().readValue("{\"accountDetails\":{\"branchId\":\"BRN-0001\"}}", CustomerUpdateRequest.class);
        assertThrows(IllegalArgumentException.class, () -> service.update("C000010", patch, "staff-1"));
        verify(customers, never()).save(any());
    }
}
