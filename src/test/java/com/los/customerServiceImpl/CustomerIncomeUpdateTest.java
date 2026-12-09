package com.los.customerServiceImpl;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.los.customerEntity.Customer;
import com.los.customerRepository.CustomerRepository;
import com.los.customerRequest.CustomerUpdateRequest;
import org.junit.jupiter.api.Test;
import org.mockito.MockMakers;
import java.util.Optional;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class CustomerIncomeUpdateTest {
    @Test void individualIncomeUpdatesRejectZeroAndAllowPositiveValues() throws Exception {
        var repo=mock(CustomerRepository.class,withSettings().mockMaker(MockMakers.PROXY));
        var customer=new Customer();customer.setId("C1");customer.setType("Individual");
        when(repo.findById("C1")).thenReturn(Optional.of(customer));
        when(repo.save(any(Customer.class))).thenAnswer(call->call.getArgument(0));
        var service=new CustomerServiceImpl(repo);
        var mapper=new ObjectMapper();
        var zeroMonthly=mapper.readValue("{\"annualIncome\":100000,\"financial\":{\"monthlyNetIncome\":0}}",CustomerUpdateRequest.class);
        var zeroAnnual=mapper.readValue("{\"annualIncome\":0,\"financial\":{\"monthlyNetIncome\":10000}}",CustomerUpdateRequest.class);
        assertThrows(IllegalArgumentException.class,()->service.update("C1",zeroMonthly,"admin"));
        assertThrows(IllegalArgumentException.class,()->service.update("C1",zeroAnnual,"admin"));
        verify(repo,never()).save(any(Customer.class));
        var positive=mapper.readValue("{\"annualIncome\":120000,\"financial\":{\"monthlyNetIncome\":10000,\"otherMonthlyIncome\":0}}",CustomerUpdateRequest.class);
        assertDoesNotThrow(()->service.update("C1",positive,"admin"));
    }
}
