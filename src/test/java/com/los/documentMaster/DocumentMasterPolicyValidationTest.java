package com.los.documentMaster;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.los.loanApplication.LoanApplicationFileRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.BeforeEach;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class DocumentMasterPolicyValidationTest {
    private final ObjectMapper mapper = new ObjectMapper();
    private final DocumentMasterRepository repository = mock(DocumentMasterRepository.class);
    private final DocumentMasterService service = new DocumentMasterService(repository, mock(LoanApplicationFileRepository.class), mock(com.los.customerRepository.CustomerDocumentRepository.class), mapper);

    @BeforeEach void configureRepository() {
        when(repository.saveAndFlush(any())).thenAnswer(invocation -> invocation.getArgument(0));
    }

    private ObjectNode policy() throws Exception {
        return (ObjectNode) mapper.readTree("""
          {"documentCode":"PAN","loanProducts":["HOME_LOAN"],"customerType":"Both",
           "workflowStages":["Loan Application"],"mandatory":true,"status":"ACTIVE",
           "documentTypeAssignments":[{"documentType":"Other","documentNames":["PAN"]}],
           "policyVersion":2,"documentCategory":"KYC","loanCategory":"BUSINESS_LOANS","documentFormat":"Copy",
           "applicantRoles":["Primary Applicant","Co-applicant"],"minimumDocuments":1,"maximumDocuments":2}
          """);
    }

    @Test void automaticallyAssignsCategoryCodeWhenRequested() throws Exception {
        when(repository.lockDocumentCodeCounter("KYC")).thenReturn(0L);
        when(repository.updateDocumentCodeCounter("KYC",1L)).thenReturn(1);
        var input=policy().put("generateDocumentCode",true).put("documentCode","");
        var result=service.save(null,input,"admin");
        assertEquals("KYC00001",result.path("documentCode").asText());
        assertFalse(result.has("generateDocumentCode"));
        verify(repository).lockForNameValidation();
        verify(repository).lockDocumentCodeCounter("KYC");
    }
    @Test void generatedCodeSkipsAnExistingCode() throws Exception {
        when(repository.lockDocumentCodeCounter("LEG")).thenReturn(0L);
        when(repository.existsByDocumentCodeIgnoreCase("LEG00001")).thenReturn(true);
        when(repository.updateDocumentCodeCounter("LEG",2L)).thenReturn(1);
        var input=policy().put("generateDocumentCode",true).put("documentCode","").put("documentCategory","Legal");
        assertEquals("LEG00002",service.save(null,input,"admin").path("documentCode").asText());
    }
    @Test void previewShowsTheNextAvailableCodeWithoutReservingIt() {
        when(repository.readDocumentCodeCounter("KYC")).thenReturn(6L);
        assertEquals("KYC00007",service.previewDocumentCode("KYC"));
        verify(repository,never()).updateDocumentCodeCounter(anyString(),anyLong());
        verify(repository,never()).lockDocumentCodeCounter(anyString());
        when(repository.existsByDocumentCodeIgnoreCase("KYC00007")).thenReturn(true);
        assertEquals("KYC00008",service.previewDocumentCode("KYC"));
    }
    @Test void anotherSaveCanChangeTheFinalCodeAfterAPreview() throws Exception {
        when(repository.readDocumentCodeCounter("KYC")).thenReturn(6L);
        assertEquals("KYC00007",service.previewDocumentCode("KYC"));
        when(repository.lockDocumentCodeCounter("KYC")).thenReturn(7L);
        when(repository.updateDocumentCodeCounter("KYC",8L)).thenReturn(1);
        var input=policy().put("generateDocumentCode",true).put("documentCode","");
        assertEquals("KYC00008",service.save(null,input,"admin").path("documentCode").asText());
    }
    @Test void previewRejectsInvalidCategoryAndMissingOrExhaustedCounters() {
        assertThrows(IllegalArgumentException.class,()->service.previewDocumentCode("Unknown"));
        when(repository.readDocumentCodeCounter("KYC")).thenReturn(null);
        assertThrows(IllegalStateException.class,()->service.previewDocumentCode("KYC"));
        when(repository.readDocumentCodeCounter("KYC")).thenReturn(99999L);
        assertThrows(IllegalStateException.class,()->service.previewDocumentCode("KYC"));
    }
    @Test void changingCategoryAssignsANewCodeAndKeepsDocumentIdentity() throws Exception {
        var old=policy().put("documentCode","KYC00001");
        var row=new DocumentMaster(); row.setId("DM-old"); row.setDocumentCode("KYC00001"); row.setDocumentName("PAN");
        row.setStatus("ACTIVE"); row.setConfigJson(old.toString()); row.setCreatedAt(java.time.LocalDateTime.now()); row.setCreatedBy("admin");
        when(repository.findById("DM-old")).thenReturn(java.util.Optional.of(row));
        when(repository.lockDocumentCodeCounter("LEG")).thenReturn(0L);
        when(repository.updateDocumentCodeCounter("LEG",1L)).thenReturn(1);
        var update=old.deepCopy().put("documentCategory","Legal");
        var result=service.save("DM-old",update,"admin");
        assertEquals("LEG00001",result.path("documentCode").asText());
        assertEquals("DM-old",result.path("id").asText());
        assertEquals("Legal",result.path("documentCategory").asText());
        verify(repository).lockDocumentCodeCounter("LEG");
    }
    @Test void editingWithoutChangingCategoryRetainsExistingCode() throws Exception {
        var old=policy().put("documentCode","KYC00001");
        var row=new DocumentMaster(); row.setId("DM-old"); row.setDocumentCode("KYC00001"); row.setDocumentName("PAN");
        row.setStatus("ACTIVE"); row.setConfigJson(old.toString()); row.setCreatedAt(java.time.LocalDateTime.now()); row.setCreatedBy("admin");
        when(repository.findById("DM-old")).thenReturn(java.util.Optional.of(row));
        assertEquals("KYC00001",service.save("DM-old",old.deepCopy(),"admin").path("documentCode").asText());
        verify(repository,never()).lockDocumentCodeCounter(anyString());
    }
    @Test void rejectsMissingOrExhaustedCodeCounterWithoutSaving() throws Exception {
        var input=policy().put("generateDocumentCode",true).put("documentCode","");
        assertThrows(IllegalStateException.class,()->service.save(null,input,"admin"));
        when(repository.lockDocumentCodeCounter("KYC")).thenReturn(99999L);
        assertThrows(IllegalStateException.class,()->service.save(null,input,"admin"));
        verify(repository,never()).saveAndFlush(any());
    }
    @Test void eachCategoryHasItsOwnPrefix() throws Exception {
        for(String[] item:new String[][]{{"Financial","FIN"},{"Security","SEC"},{"Other","OTH"}}) {
            when(repository.lockDocumentCodeCounter(item[1])).thenReturn(0L);
            when(repository.updateDocumentCodeCounter(item[1],1L)).thenReturn(1);
            var input=policy().put("generateDocumentCode",true).put("documentCode","").put("documentCategory",item[0]);
            assertEquals(item[1]+"00001",service.save(null,input,"admin").path("documentCode").asText());
        }
    }

    @Test void savesAndValidatesMultipleProductCodes() throws Exception {
        var input=policy(); input.putArray("productCodes").add("cc001").add(" CC002 ");
        var result=service.save(null,input,"admin");
        assertEquals("CC001",result.path("productCodes").get(0).asText());
        assertEquals("CC002",result.path("productCodes").get(1).asText());
        assertTrue(DocumentProductMapping.matches(result,mapper.createObjectNode().put("categoryGroup","BUSINESS_LOANS").put("productCode","CC002")));
        assertFalse(DocumentProductMapping.matches(result,mapper.createObjectNode().put("categoryGroup","BUSINESS_LOANS").put("productCode","CC003")));
        var duplicate=policy(); duplicate.putArray("productCodes").add("CC001").add("cc001");
        assertThrows(IllegalArgumentException.class,()->service.save(null,duplicate,"admin"));
        var malformed=policy(); malformed.put("productCodes","CC001");
        assertThrows(IllegalArgumentException.class,()->service.save(null,malformed,"admin"));
        var inconsistent=policy(); inconsistent.putArray("productCodes").add("CC001").add("CC002"); inconsistent.put("productCode","CC001");
        assertThrows(IllegalArgumentException.class,()->service.save(null,inconsistent,"admin"));
    }
    @Test void editingExistingMultipleSelectionsRequiresCurrentClientAndCanExplicitlySelectAll() throws Exception {
        var old=policy(); old.putArray("productCodes").add("CC001").add("CC002"); old.put("productCode","");
        var row=new DocumentMaster(); row.setId("DM-existing"); row.setConfigJson(old.toString()); row.setStatus("ACTIVE");
        row.setDocumentName("PAN"); row.setDocumentCode("PAN"); row.setCreatedAt(java.time.LocalDateTime.now()); row.setCreatedBy("admin"); row.setVersion(0L);
        when(repository.findById("DM-existing")).thenReturn(java.util.Optional.of(row));
        var outdated=old.deepCopy(); outdated.remove("productCodes");
        assertThrows(IllegalArgumentException.class,()->service.save("DM-existing",outdated,"admin"));
        var updated=service.save("DM-existing",old.deepCopy(),"admin");
        assertEquals(2,updated.path("productCodes").size());
        var all=old.deepCopy(); all.putArray("productCodes");
        var result=service.save("DM-existing",all,"admin");
        assertTrue(result.path("productCodes").isEmpty());
        assertTrue(DocumentProductMapping.matches(result,mapper.createObjectNode().put("categoryGroup","BUSINESS_LOANS").put("productCode","CC003")));
    }
    @Test void loanRequirementsIncludeOnlyTheSelectedProductCodes() throws Exception {
        var input=policy(); input.putArray("productCodes").add("CC001").add("CC002");
        var row=new DocumentMaster(); row.setId("DM-1"); row.setStatus("ACTIVE"); row.setDocumentCode("PAN"); row.setDocumentName("PAN");
        row.setCreatedAt(java.time.LocalDateTime.now()); row.setUpdatedAt(java.time.LocalDateTime.now()); row.setCreatedBy("admin"); row.setUpdatedBy("admin");
        when(repository.saveAndFlush(any())).thenAnswer(call->{DocumentMaster saved=call.getArgument(0);row.setConfigJson(saved.getConfigJson());return saved;});
        service.save(null,input,"admin");
        when(repository.findAllByOrderByDocumentNameAsc()).thenReturn(java.util.List.of(row));
        var product=mapper.createObjectNode().put("categoryGroup","BUSINESS_LOANS").put("productCode","CC002");
        assertEquals(1,service.requirements("Individual","P-2","CC002","HOME_LOAN",product,"").size());
        product.put("productCode","CC003");
        assertTrue(service.requirements("Individual","P-3","CC003","HOME_LOAN",product,"").isEmpty());
    }

    @Test void rejectsMissingCategoryForNewPolicy() throws Exception {
        var input=policy(); input.remove("documentCategory");
        assertThrows(IllegalArgumentException.class, () -> service.save(null,input,"admin"));
        verify(repository,never()).saveAndFlush(any());
    }

    @Test void rejectsReversedPerPersonDocumentCounts() throws Exception {
        var input=policy(); input.put("minimumDocuments",3); input.put("maximumDocuments",2);
        assertThrows(IllegalArgumentException.class, () -> service.save(null,input,"admin"));
        verify(repository,never()).saveAndFlush(any());
    }

    @Test void rejectsUnsupportedPersonRole() throws Exception {
        var input=policy(); input.putArray("applicantRoles").add("Unknown");
        assertThrows(IllegalArgumentException.class, () -> service.save(null,input,"admin"));
        verify(repository,never()).saveAndFlush(any());
    }

    @Test void savesValidPersonPolicyWithoutChangingLegacyRecords() throws Exception {
        var result=service.save(null,policy(),"admin");
        assertDoesNotThrow(()->java.util.UUID.fromString(result.path("id").asText()));
        assertEquals("KYC",result.path("documentCategory").asText());
        assertEquals(2,result.path("maximumDocuments").asInt());
        var legacy=policy(); legacy.remove("policyVersion"); legacy.remove("documentCategory");
        assertEquals("ACTIVE",service.save(null,legacy,"admin").path("status").asText());
    }
    @Test void optionalCountsCanBeLeftEmpty() throws Exception {
        var input=policy();input.putNull("minimumDocuments").putNull("maximumDocuments");
        assertDoesNotThrow(()->service.save(null,input,"admin"));
    }
    @Test void loanDocumentFileSizeCanBeConfiguredUpToTenMegabytes() throws Exception {
        var input=policy(); input.put("maxFileSizeMb",10);
        assertEquals(10,service.save(null,input,"admin").path("maxFileSizeMb").asInt());
        input.put("maxFileSizeMb",10.1);
        assertThrows(IllegalArgumentException.class,()->service.save(null,input,"admin"));
    }
    @Test void customerOnlyDocumentStillDefaultsToFiveMegabytes() throws Exception {
        var input=policy(); input.putArray("workflowStages").add("Customer Onboarding");
        input.putArray("loanProducts"); input.remove("maxFileSizeMb");
        assertEquals(5,service.save(null,input,"admin").path("maxFileSizeMb").asInt());
    }
    @Test void loanTypePolicyCanApplyAcrossCategoriesWithoutProductRestriction() throws Exception {
        var input=policy();
        input.remove("loanCategory");
        input.putArray("loanProducts").add("HOME_LOAN").add("ALLIED_AGRICULTURE_LOANS");
        var result=service.save(null,input,"admin");
        assertTrue(DocumentMasterService.applies(result,"Individual","P1","HL001","HOME_LOAN",java.time.LocalDate.now()));
        assertTrue(DocumentMasterService.applies(result,"Individual","P2","AA001","ALLIED_AGRICULTURE_LOANS",java.time.LocalDate.now()));
        assertFalse(DocumentMasterService.applies(result,"Individual","P3","PL001","PERSONAL_LOAN",java.time.LocalDate.now()));
        assertTrue(DocumentProductMapping.matches(result, mapper.createObjectNode().put("categoryGroup","RETAIL_LOANS").put("productCode","HL001")));
        assertTrue(DocumentProductMapping.matches(result, mapper.createObjectNode().put("categoryGroup","AGRICULTURAL_LOANS").put("productCode","AA001")));
        var legacy=policy();
        legacy.put("productCode","HL001");
        assertFalse(DocumentProductMapping.matches(legacy, mapper.createObjectNode().put("categoryGroup","BUSINESS_LOANS").put("productCode","HL002")));
    }
    @Test void invalidLoanCategoryStillRejected() throws Exception {
        var input=policy(); input.put("loanCategory", 123);
        assertThrows(IllegalArgumentException.class, () -> service.save(null,input,"admin"));
    }
    @Test void abbreviatedLoanTypesMatchTheirApplicationCodes() throws Exception {
        for (String code : java.util.List.of("CC","DL","KCC","LAP","OD")) {
            var input=policy();
            input.putArray("loanProducts").add(code);
            var result=service.save(null,input,"admin");
            assertEquals(code,result.path("loanProducts").get(0).asText());
            assertTrue(DocumentMasterService.applies(result,"Individual","P1","CODE",code,java.time.LocalDate.now()),code);
            assertFalse(DocumentMasterService.applies(result,"Individual","P1","CODE","HOME_LOAN",java.time.LocalDate.now()),code);
        }
    }
    @Test void customerOnboardingOnlyDoesNotRequireALoanProduct() throws Exception {
        var input=policy();input.putArray("workflowStages").add("Customer Onboarding");input.putArray("loanProducts");input.remove("loanCategory");
        assertDoesNotThrow(()->service.save(null,input,"admin"));
    }
    @Test void savesBothUsesAndMatchesCustomerAndLoanApplication() throws Exception {
        var input=policy();input.putArray("workflowStages").add("Customer Onboarding").add("Loan Application");
        var result=service.save(null,input,"admin");
        assertEquals(2,result.path("workflowStages").size());
        var today=java.time.LocalDate.now();
        assertTrue(DocumentMasterService.appliesToCustomer(result,"Individual",null,today));
        assertTrue(DocumentMasterService.applies(result,"Individual","P1","HL001","HOME_LOAN",today));
        assertFalse(DocumentMasterService.applies(result,"Individual","P2","PL001","PERSONAL_LOAN",today));
    }
    @Test void bothUsesStillRequireCustomerAndLoanValidation() throws Exception {
        var missingRole=policy();missingRole.putArray("workflowStages").add("Customer Onboarding").add("Loan Application");
        missingRole.putArray("applicantRoles").add("Guarantor");
        assertThrows(IllegalArgumentException.class,()->service.save(null,missingRole,"admin"));
        var missingLoan=policy();missingLoan.putArray("workflowStages").add("Customer Onboarding").add("Loan Application");
        missingLoan.putArray("loanProducts");
        assertThrows(IllegalArgumentException.class,()->service.save(null,missingLoan,"admin"));
    }
    @Test void existingDualUseDocumentCanStillChangeStatusWithoutLosingItsUses() throws Exception {
        var old=policy(); old.putArray("workflowStages").add("Customer Onboarding").add("Loan Application");
        var row=new DocumentMaster(); row.setId("DM-existing"); row.setConfigJson(old.toString()); row.setStatus("ACTIVE"); row.setDocumentName("PAN"); row.setDocumentCode("PAN");
        row.setCreatedAt(java.time.LocalDateTime.now()); row.setCreatedBy("admin"); row.setVersion(0L);
        when(repository.findById("DM-existing")).thenReturn(java.util.Optional.of(row));
        var result=service.status("DM-existing","INACTIVE","admin");
        assertEquals(2,result.path("workflowStages").size());
        assertEquals("INACTIVE",result.path("status").asText());
    }
    @Test void existingSingleUseDocumentCanAddSecondUse() throws Exception {
        var old=policy(); var row=new DocumentMaster(); row.setId("DM-existing"); row.setConfigJson(old.toString()); row.setStatus("ACTIVE"); row.setDocumentName("PAN"); row.setDocumentCode("PAN");
        row.setCreatedAt(java.time.LocalDateTime.now()); row.setCreatedBy("admin"); row.setVersion(0L);
        when(repository.findById("DM-existing")).thenReturn(java.util.Optional.of(row));
        var input=policy(); input.putArray("workflowStages").add("Customer Onboarding").add("Loan Application");
        assertEquals(2,service.save("DM-existing",input,"admin").path("workflowStages").size());
    }
}
