package com.los.documentMaster;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.los.customerEntity.Customer;
import com.los.customerEntity.CustomerDocument;
import com.los.customerRepository.CustomerDocumentRepository;
import com.los.customerRepository.CustomerRepository;
import com.los.loanApplication.LoanApplication;
import com.los.loanApplication.LoanApplicationFile;
import com.los.loanApplication.LoanApplicationFileRepository;
import com.los.loanApplication.LoanApplicationRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;

@DataJpaTest(properties = {"spring.flyway.enabled=false", "spring.jpa.hibernate.ddl-auto=create-drop", "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.H2Dialect", "spring.jpa.show-sql=false"})
class DocumentFolderServiceTest {
    @Autowired EntityManager em;
    @Autowired DocumentMasterRepository masters;
    @Autowired CustomerDocumentRepository customers;
    @Autowired CustomerRepository customerRecords;
    @Autowired LoanApplicationFileRepository files;
    @Autowired LoanApplicationRepository applications;

    private DocumentMaster master(String id, String category) {
        var m=new DocumentMaster(); m.setId(id); m.setDocumentCode(id); m.setDocumentName(id); m.setStatus("ACTIVE");
        m.setConfigJson(category == null ? "{}" : "{\"documentCategory\":\""+category+"\"}");
        m.setCreatedBy("test"); m.setUpdatedBy("test"); m.setCreatedAt(LocalDateTime.now()); m.setUpdatedAt(LocalDateTime.now());
        return masters.saveAndFlush(m);
    }
    @Test void foldersCountAndPageCustomerAndLoanDocumentsWithoutLosingLegacyFiles() {
        master("DM-F", "Financial"); master("DM-K", "KYC"); master("DM-OLD", null);
        var customer=new Customer(); customer.setId("C-TEST"); customer.setDisplayName("Test Customer"); customer.setType("Individual");
        customer.setStatus("Active"); customer.setSource("Branch"); customer.setDob(LocalDate.of(1990,1,1));
        customer.setPan("ABCDE1234F"); customer.setAadhaar("234567890123"); customer.setMobile("9000000000"); customer.setEmail("test@example.invalid");
        customer.setCreatedAt(LocalDateTime.now()); customer.setCreatedBy("test"); customer.setKycStatus("Pending");
        em.persist(customer);
        var doc=new CustomerDocument(); doc.setId("DOC-1"); doc.setCustomer(customer); doc.setType("Additional Document"); doc.setOriginalFileName("income.pdf");
        doc.setContentType("application/pdf"); doc.setFileSize(12L); doc.setReference("DOCUMENT_MASTER:DM-F"); doc.setStatus("Pending");
        doc.setUploadedAt(LocalDateTime.now()); doc.setUploadedBy("test"); doc.setStorageObjectName("test-object-1"); em.persist(doc);
        var old=new CustomerDocument(); old.setId("DOC-OLD"); old.setCustomer(customer); old.setType("Other"); old.setOriginalFileName("old.pdf");
        old.setContentType("application/pdf"); old.setFileSize(12L); old.setReference(null); old.setStatus("Pending");
        old.setUploadedAt(LocalDateTime.now()); old.setUploadedBy("test"); old.setStorageObjectName("test-object-2"); em.persist(old);
        var unknown=new CustomerDocument(); unknown.setId("DOC-UNKNOWN"); unknown.setCustomer(customer); unknown.setType("Other"); unknown.setOriginalFileName("unknown.pdf");
        unknown.setContentType("application/pdf"); unknown.setFileSize(12L); unknown.setReference("DOCUMENT_MASTER:DM-OLD"); unknown.setStatus("Pending");
        unknown.setUploadedAt(LocalDateTime.now()); unknown.setUploadedBy("test"); unknown.setStorageObjectName("test-object-4"); em.persist(unknown);
        var pan=new CustomerDocument(); pan.setId("DOC-PAN"); pan.setCustomer(customer); pan.setType("PAN Card"); pan.setOriginalFileName("pan.pdf");
        pan.setContentType("application/pdf"); pan.setFileSize(12L); pan.setReference("legacy-id"); pan.setStatus("Pending");
        pan.setUploadedAt(LocalDateTime.now()); pan.setUploadedBy("test"); pan.setStorageObjectName("test-object-6"); em.persist(pan);
        var bank=new CustomerDocument(); bank.setId("DOC-BANK"); bank.setCustomer(customer); bank.setType("Bank Statement"); bank.setOriginalFileName("bank.pdf");
        bank.setContentType("application/pdf"); bank.setFileSize(12L); bank.setReference(null); bank.setStatus("Pending");
        bank.setUploadedAt(LocalDateTime.now()); bank.setUploadedBy("test"); bank.setStorageObjectName("test-object-7"); em.persist(bank);
        var linked=new CustomerDocument(); linked.setId("DOC-LINKED"); linked.setCustomer(customer); linked.setType("PAN Card"); linked.setOriginalFileName("linked.pdf");
        linked.setContentType("application/pdf"); linked.setFileSize(12L); linked.setReference("DOCUMENT_MASTER:DM-F"); linked.setStatus("Pending");
        linked.setUploadedAt(LocalDateTime.now()); linked.setUploadedBy("test"); linked.setStorageObjectName("test-object-8"); em.persist(linked);
        var missingMaster=new CustomerDocument(); missingMaster.setId("DOC-MISSING"); missingMaster.setCustomer(customer); missingMaster.setType("PAN Card"); missingMaster.setOriginalFileName("missing.pdf");
        missingMaster.setContentType("application/pdf"); missingMaster.setFileSize(12L); missingMaster.setReference("DOCUMENT_MASTER:DM-MISSING"); missingMaster.setStatus("Pending");
        missingMaster.setUploadedAt(LocalDateTime.now()); missingMaster.setUploadedBy("test"); missingMaster.setStorageObjectName("test-object-9"); em.persist(missingMaster);
        var app=new LoanApplication(); app.setId("APP-TEST"); app.setCustomerId("C-TEST"); app.setCustomerName("Test Customer"); app.setStatus("PENDING");
        app.setConfigJson("{}"); app.setCreatedAt(LocalDateTime.now()); app.setUpdatedAt(LocalDateTime.now()); app.setCreatedBy("test"); app.setUpdatedBy("test"); em.persist(app);
        var file=new LoanApplicationFile(); file.setId("FILE-1"); file.setApplicationId("APP-TEST"); file.setDocumentMasterId("DM-F"); file.setDocumentType("Statement");
        file.setOriginalFileName("statement.pdf"); file.setContentType("application/pdf"); file.setFileSize(20L); file.setStorageObjectName("test-object-3"); file.setUploadedAt(LocalDateTime.now()); file.setUploadedBy("test"); em.persist(file);
        var orphan=new LoanApplicationFile(); orphan.setId("FILE-OLD"); orphan.setApplicationId("APP-TEST"); orphan.setDocumentMasterId("DM-MISSING"); orphan.setDocumentType("Old");
        orphan.setOriginalFileName("old-loan.pdf"); orphan.setContentType("application/pdf"); orphan.setFileSize(20L); orphan.setStorageObjectName("test-object-5"); orphan.setUploadedAt(LocalDateTime.now()); orphan.setUploadedBy("test"); em.persist(orphan);
        var bankLoan=new LoanApplicationFile(); bankLoan.setId("FILE-BANK"); bankLoan.setApplicationId("APP-TEST"); bankLoan.setDocumentType("Bank Statement");
        bankLoan.setOriginalFileName("bank.pdf"); bankLoan.setContentType("application/pdf"); bankLoan.setFileSize(20L); bankLoan.setStorageObjectName("test-object-10"); bankLoan.setUploadedAt(LocalDateTime.now()); bankLoan.setUploadedBy("test"); em.persist(bankLoan);
        var stockLoan=new LoanApplicationFile(); stockLoan.setId("FILE-STOCK"); stockLoan.setApplicationId("APP-TEST"); stockLoan.setDocumentMasterId(""); stockLoan.setDocumentType("Stock Statement");
        stockLoan.setOriginalFileName("stock.pdf"); stockLoan.setContentType("application/pdf"); stockLoan.setFileSize(20L); stockLoan.setStorageObjectName("test-object-11"); stockLoan.setUploadedAt(LocalDateTime.now()); stockLoan.setUploadedBy("test"); em.persist(stockLoan);
        var linkedLoan=new LoanApplicationFile(); linkedLoan.setId("FILE-LINKED"); linkedLoan.setApplicationId("APP-TEST"); linkedLoan.setDocumentMasterId("DM-K"); linkedLoan.setDocumentType("Bank Statement");
        linkedLoan.setOriginalFileName("linked-loan.pdf"); linkedLoan.setContentType("application/pdf"); linkedLoan.setFileSize(20L); linkedLoan.setStorageObjectName("test-object-12"); linkedLoan.setUploadedAt(LocalDateTime.now()); linkedLoan.setUploadedBy("test"); em.persist(linkedLoan);
        var missingLoan=new LoanApplicationFile(); missingLoan.setId("FILE-MISSING"); missingLoan.setApplicationId("APP-TEST"); missingLoan.setDocumentMasterId("DM-MISSING"); missingLoan.setDocumentType("Bank Statement");
        missingLoan.setOriginalFileName("missing-loan.pdf"); missingLoan.setContentType("application/pdf"); missingLoan.setFileSize(20L); missingLoan.setStorageObjectName("test-object-13"); missingLoan.setUploadedAt(LocalDateTime.now()); missingLoan.setUploadedBy("test"); em.persist(missingLoan);
        em.flush(); em.clear();
        var service=new DocumentFolderService(masters, customers, customerRecords, files, applications, new ObjectMapper());
        var summary=service.folders().stream().collect(java.util.stream.Collectors.toMap(DocumentFolderService.Folder::category, f->f));
        assertEquals(3,summary.get("Financial").customerFiles()); assertEquals(2,summary.get("Financial").loanFiles());
        assertEquals(3,summary.get("Uncategorised").customerFiles()); assertEquals(2,summary.get("Uncategorised").loanFiles()); assertEquals(1,summary.get("KYC").customerFiles());
        assertEquals(1,summary.get("KYC").loanFiles()); assertEquals(1,summary.get("Security").loanFiles());
        var cust=service.files("Financial","CUSTOMER",1,20); assertEquals("C-TEST",cust.items().get(0).customerId()); assertEquals("Test Customer",cust.items().get(0).customerName());
        assertTrue(cust.items().stream().anyMatch(item -> item.id().equals("DOC-LINKED") && item.documentName().equals("DM-F")));
        assertEquals("DOC-PAN",service.files("KYC","CUSTOMER",1,20).items().get(0).id());
        var loan=service.files("Financial","LOAN",1,20); assertEquals("APP-TEST",loan.items().get(0).applicationId());
        assertEquals("Test Customer",loan.items().get(0).customerName());
        assertTrue(loan.items().stream().anyMatch(item -> item.id().equals("FILE-BANK")));
        assertEquals("FILE-STOCK",service.files("Security","LOAN",1,20).items().get(0).id());
        assertEquals("FILE-LINKED",service.files("KYC","LOAN",1,20).items().get(0).id());
        var uncategorised=service.files("Uncategorised","CUSTOMER",1,1); assertEquals(3,uncategorised.total()); assertEquals(1,uncategorised.items().size());
        var second=service.files("Uncategorised","CUSTOMER",2,1); assertEquals(1,second.items().size()); assertNotEquals(uncategorised.items().get(0).id(),second.items().get(0).id());
        assertEquals(java.util.Set.of("FILE-OLD", "FILE-MISSING"), service.files("Uncategorised","LOAN",1,20).items().stream().map(DocumentFolderService.Item::id).collect(java.util.stream.Collectors.toSet()));
        assertThrows(IllegalArgumentException.class, () -> service.files("Financial","OTHER",1,20));
    }
}
