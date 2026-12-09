package com.los.customerServiceImpl;

import com.los.customerEntity.Customer;
import com.los.customerRepository.CustomerRepository;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Path;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyChar;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

@SuppressWarnings("unchecked")
class CustomerMemberSearchTest {
    private final CustomerRepository customers = mock(CustomerRepository.class);
    private final CustomerServiceImpl service = new CustomerServiceImpl(customers);
    private final Root<Customer> root = mock(Root.class);
    private final CriteriaBuilder builder = mock(CriteriaBuilder.class);
    private final CriteriaQuery<Customer> query = mock(CriteriaQuery.class);
    private final Map<String, Path<String>> paths = new HashMap<>();
    private final Map<String, Predicate> matches = new HashMap<>();

    @BeforeEach
    void setUp() {
        when(root.get(anyString())).thenAnswer(call -> paths.computeIfAbsent(call.getArgument(0),
                name -> mock(Path.class, name)));
        when(builder.lower(any())).thenAnswer(call -> call.getArgument(0));
        when(builder.like(any(Expression.class), anyString(), anyChar())).thenAnswer(call -> {
            Path<String> path = call.getArgument(0);
            String property = paths.entrySet().stream().filter(entry -> entry.getValue() == path)
                    .findFirst().orElseThrow().getKey();
            return matches.computeIfAbsent(property, name -> mock(Predicate.class, name));
        });
        when(customers.findAll(any(Specification.class), any(Pageable.class))).thenReturn(Page.empty());
        when(customers.findAll(any(Specification.class), any(Sort.class))).thenReturn(List.of());
    }

    @Test
    void generalSearchIncludesMemberIdAndMembershipNumber() {
        search(" MEM032 ", null);
        assertBothMemberPredicatesAreInSearch();
        verify(builder).like(paths.get("memberId"), "%mem032%", '\\');
        verify(builder).like(paths.get("membershipNumber"), "%mem032%", '\\');
    }

    @ParameterizedTest
    @ValueSource(strings = {"memberId", "membershipNumber"})
    void specificMemberSearchIsSupportedAndEscapesWildcards(String field) {
        search(" MEM_32% ", field);
        verify(builder).like(paths.get(field), "%mem\\_32\\%%", '\\');
    }

    @Test
    void memberSearchKeepsCustomerTypeAndStatusFilters() {
        search("MEM032", null);
        verify(builder).equal(paths.get("type"), "individual");
        verify(builder).equal(paths.get("kycStatus"), "pending");
        verify(builder).equal(paths.get("status"), "active");
    }

    @Test
    void exportUsesTheSameMemberSearchAsCustomerLists() {
        service.exportCsv("MEM032", null, null, null, null, null, null, null);
        ArgumentCaptor<Specification<Customer>> spec = ArgumentCaptor.forClass(Specification.class);
        verify(customers).findAll(spec.capture(), any(Sort.class));
        spec.getValue().toPredicate(root, query, builder);
        assertBothMemberPredicatesAreInSearch();
    }

    private void search(String text, String field) {
        service.search(1, 100, text, field, "Individual", null, "Pending", "Active", null, null, null, null);
        ArgumentCaptor<Specification<Customer>> spec = ArgumentCaptor.forClass(Specification.class);
        verify(customers).findAll(spec.capture(), any(Pageable.class));
        spec.getValue().toPredicate(root, query, builder);
    }

    private void assertBothMemberPredicatesAreInSearch() {
        ArgumentCaptor<Predicate[]> alternatives = ArgumentCaptor.forClass(Predicate[].class);
        verify(builder).or(alternatives.capture());
        List<Predicate> combined = java.util.Arrays.asList(alternatives.getValue());
        assertTrue(matches.containsKey("memberId") && combined.contains(matches.get("memberId")));
        assertTrue(matches.containsKey("membershipNumber") && combined.contains(matches.get("membershipNumber")));
    }
}
