package com.los.underwriting;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.los.customerEntity.Customer;
import com.los.customerRepository.CustomerRepository;
import com.los.loanApplication.LoanApplication;
import com.los.loanApplication.LoanApplicationRepository;
import com.los.loanProductEntity.LoanProduct;
import com.los.loanProductRepository.LoanProductRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import java.math.BigDecimal;
import java.util.Optional;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class AiUnderwritingRecordsTest {
    private final LoanApplicationRepository applications = mock(LoanApplicationRepository.class);
    private final LoanProductRepository products = mock(LoanProductRepository.class);
    private final CustomerRepository customers = mock(CustomerRepository.class);
    private final UnderwritingAssessmentRepository assessments = mock(UnderwritingAssessmentRepository.class);
    private final EntityManager em = mock(EntityManager.class);
    private final ObjectMapper mapper = new ObjectMapper();
    private final AiUnderwritingRecords records = new AiUnderwritingRecords(applications, products, customers, assessments, em, mapper);
    private LoanApplication app;
    private LoanProduct product;
    private Customer customer;
    @BeforeEach void setUp() {
        app = new LoanApplication(); app.setId("APP-1"); app.setCustomerId("C-1"); app.setProductId("P-1");
        app.setStatus("PENDING"); app.setVersion(1L); app.setAmount(new BigDecimal("100000")); app.setConfigJson("{}");
        product = new LoanProduct(); product.setId("P-1"); product.setStatus("APPROVED"); product.setVersion(1L); product.setConfigJson("{}");
        customer = new Customer(); customer.setType("Individual");
        when(applications.findById("APP-1")).thenReturn(Optional.of(app));
        when(products.findById("P-1")).thenReturn(Optional.of(product));
        when(customers.findById("C-1")).thenReturn(Optional.of(customer));
        when(em.find(LoanApplication.class, "APP-1")).thenReturn(app);
        when(em.find(LoanProduct.class, "P-1")).thenReturn(product);
    }
    @Test void detectsProductEditsDuringProviderCallAndDoesNotSaveStaleAssessment() {
        var snapshot = records.load("APP-1"); product.setConfigJson("{\"maxAmount\":1}");
        assertThrows(RuntimeException.class, () -> records.save(snapshot, mapper.createObjectNode(), "staff"));
        verify(assessments, never()).saveAndFlush(any());
    }
    @Test void detectsApplicationEditsEvenWithoutVersionBump() {
        var snapshot = records.load("APP-1"); app.setAmount(BigDecimal.ONE);
        assertThrows(RuntimeException.class, () -> records.save(snapshot, mapper.createObjectNode(), "staff"));
        verify(assessments, never()).saveAndFlush(any());
    }
    @Test void rejectsUnapprovedProductsAndDraftApplications() {
        product.setStatus("PENDING"); assertThrows(RuntimeException.class, () -> records.load("APP-1"));
        product.setStatus("APPROVED"); app.setStatus("DRAFT"); assertThrows(RuntimeException.class, () -> records.load("APP-1"));
    }
    @Test void olderCalculationPolicyIsMarkedHistorical() {
        var snapshot=records.load("APP-1");
        var result=mapper.createObjectNode().put("assessmentType","OPENAI_ADVISORY").put("applicationId","APP-1")
                .put("applicationFingerprint",snapshot.applicationFingerprint()).put("productFingerprint",snapshot.productFingerprint())
                .put("policyVersion","PROVISIONAL_MONTHLY_V5").put("organisation",false);
        assertFalse(records.annotateFreshness(result).path("current").asBoolean());
        result.put("policyVersion",AiUnderwritingPolicy.VERSION);
        assertTrue(records.annotateFreshness(result).path("current").asBoolean());
    }
    @Test void savesCurrentResultWithoutUpdatingApplicationOrProduct() {
        var snapshot = records.load("APP-1");
        var response = records.save(snapshot, mapper.createObjectNode().put("assessmentType", "OPENAI_ADVISORY"), "staff");
        assertTrue(response.path("assessmentId").asText().startsWith("UW-"));
        verify(assessments).saveAndFlush(argThat(row -> row.getCreatedBy().equals("staff") && row.getStatus().equals("MANUAL_REVIEW")));
        verify(applications, never()).save(any()); verify(products, never()).save(any());
    }
    @Test void organisationIsSupportedButCustomerTypeChangesInvalidateTheResult() {
        customer.setType("Organisation");
        var snapshot = records.load("APP-1");
        assertTrue(snapshot.organisation());
        var prior = mapper.createObjectNode().put("assessmentType", "OPENAI_ADVISORY").put("applicationId", "APP-1")
                .put("applicationFingerprint", snapshot.applicationFingerprint()).put("productFingerprint", snapshot.productFingerprint())
                .put("policyVersion", AiUnderwritingPolicy.VERSION).put("organisation", true);
        assertTrue(records.annotateFreshness(prior).path("current").asBoolean());
        customer.setType("Individual");
        assertFalse(records.annotateFreshness(prior).path("current").asBoolean());
        assertThrows(RuntimeException.class, () -> records.save(snapshot, mapper.createObjectNode(), "staff"));
        verify(assessments, never()).saveAndFlush(any());
    }
}
