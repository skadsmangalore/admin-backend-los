package com.los.config;

import com.los.authEntity.AdminAccount;
import com.los.authRepository.AdminAccountRepository;
import com.los.common.exception.GlobalExceptionHandler;
import com.los.customerRepository.CustomerRepository;
import com.los.security.JwtAuthenticationFilter;
import com.los.security.JwtService;
import io.jsonwebtoken.Jwts;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration;
import org.springframework.boot.autoconfigure.orm.jpa.HibernateJpaAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.dao.InvalidDataAccessApiUsageException;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.CALLS_REAL_METHODS;

@SpringBootTest(classes = CustomerErrorSecurityTest.TestApplication.class,
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "spring.config.name=customer-error-security-test")
class CustomerErrorSecurityTest {
    @Autowired private TestRestTemplate client;
    @MockitoBean private JwtService jwtService;
    @MockitoBean private AdminAccountRepository admins;
    @Autowired private CustomerRepository customers;

    @BeforeEach
    void authenticateAdmin() {
        when(jwtService.isValid("admin-token")).thenReturn(true);
        when(jwtService.parseClaims("admin-token")).thenReturn(
                Jwts.claims().subject("ADMIN-1").add("userType", "ADMIN").build());
        when(admins.findById("ADMIN-1")).thenReturn(Optional.of(new AdminAccount()));
    }

    @Test
    void unhandledCustomerFailureReturnsServerErrorAndTokenRemainsUsable() {
        var response = client.exchange("/api/test/customers/unhandled", HttpMethod.POST,
                authenticatedRequest(), Map.class);

        assertEquals(HttpStatus.INTERNAL_SERVER_ERROR, response.getStatusCode());
        assertEquals(HttpStatus.OK, client.exchange("/api/test/session", HttpMethod.GET,
                authenticatedRequest(), String.class).getStatusCode());
    }

    @Test
    void missingCounterReturnsActionableErrorAndTokenRemainsUsable() {
        when(customers.lockCustomerNumber()).thenReturn(null);
        var response = client.exchange("/api/test/customers/counter", HttpMethod.POST,
                authenticatedRequest(), Map.class);

        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, response.getStatusCode());
        assertEquals("CUSTOMER_ID_COUNTER_UNAVAILABLE", response.getBody().get("errorCode"));
        assertEquals(HttpStatus.OK, client.exchange("/api/test/session", HttpMethod.GET,
                authenticatedRequest(), String.class).getStatusCode());
    }

    @Test
    void restoredCounterStartsAtOne() {
        when(customers.lockCustomerNumber()).thenReturn(0L);
        when(customers.updateCustomerNumber(1L)).thenReturn(1);
        var response = client.exchange("/api/test/customers/counter", HttpMethod.POST,
                authenticatedRequest(), Map.class);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertEquals(1, response.getBody().get("customerNumber"));
    }

    @Test
    void customerEndpointsStillRequireAuthentication() {
        assertEquals(HttpStatus.UNAUTHORIZED, client.postForEntity(
                "/api/test/customers/unhandled", null, String.class).getStatusCode());
        assertEquals(HttpStatus.UNAUTHORIZED, client.getForEntity(
                "/api/test/session", String.class).getStatusCode());
    }

    @Test
    void directErrorEndpointStillRequiresAuthentication() {
        assertEquals(HttpStatus.UNAUTHORIZED, client.getForEntity(
                "/error", String.class).getStatusCode());
    }

    private HttpEntity<Void> authenticatedRequest() {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth("admin-token");
        return new HttpEntity<>(headers);
    }

    @Configuration(proxyBeanMethods = false)
    @EnableAutoConfiguration(exclude = {DataSourceAutoConfiguration.class, HibernateJpaAutoConfiguration.class})
    @Import({SecurityConfig.class, JwtAuthenticationFilter.class, GlobalExceptionHandler.class, FailureController.class})
    static class TestApplication {
        @Bean
        CustomerRepository customerRepository() {
            return mock(CustomerRepository.class, CALLS_REAL_METHODS);
        }
    }

    @RestController
    static class FailureController {
        private final CustomerRepository customers;

        FailureController(CustomerRepository customers) {
            this.customers = customers;
        }

        @PostMapping("/api/test/customers/counter")
        Map<String, Long> allocateCustomerNumber() {
            return Map.of("customerNumber", customers.nextCustomerNumber());
        }

        @PostMapping("/api/test/customers/unhandled")
        void failCustomerCreation() {
            throw new InvalidDataAccessApiUsageException("Customer ID counter is not initialized",
                    new IllegalStateException("Customer ID counter is not initialized"));
        }

        @GetMapping("/api/test/session")
        Map<String, Boolean> session() {
            return Map.of("authenticated", true);
        }
    }
}
