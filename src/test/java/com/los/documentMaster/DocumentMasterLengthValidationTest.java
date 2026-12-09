package com.los.documentMaster;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.los.customerRepository.CustomerDocumentRepository;
import com.los.loanApplication.LoanApplicationFileRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import java.time.LocalDateTime;
import java.util.Optional;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class DocumentMasterLengthValidationTest {
    private final ObjectMapper mapper = new ObjectMapper();
    private final DocumentMasterRepository repository = mock(DocumentMasterRepository.class);
    private final DocumentMasterService service = new DocumentMasterService(repository,
        mock(LoanApplicationFileRepository.class), mock(CustomerDocumentRepository.class), mapper);

    @BeforeEach void setup() { when(repository.saveAndFlush(any())).thenAnswer(call -> call.getArgument(0)); }

    private ObjectNode request(String name, String description, boolean personPolicy) throws Exception {
        ObjectNode n=(ObjectNode)mapper.readTree("""
            {"documentCode":"DOC1","customerType":"Both","loanProducts":["HOME_LOAN"],
             "workflowStages":["Loan Application"],"mandatory":true,"status":"ACTIVE",
             "documentTypeAssignments":[{"documentType":"Other","documentNames":["X"]}]}
            """);
        ((ObjectNode)n.path("documentTypeAssignments").get(0)).putArray("documentNames").add(name);
        n.put("description",description);
        if(personPolicy) n.put("policyVersion",2).put("documentCategory","KYC").put("documentFormat","Copy")
            .putArray("applicantRoles").add("Primary Applicant");
        return n;
    }
    private void existing(ObjectNode input) {
        var row=new DocumentMaster(); row.setId("DM-1"); row.setDocumentCode("DOC1");
        row.setDocumentName(input.path("documentTypeAssignments").get(0).path("documentNames").get(0).asText());
        row.setStatus("ACTIVE"); row.setConfigJson(input.toString()); row.setCreatedAt(LocalDateTime.now());
        row.setCreatedBy("admin"); row.setVersion(0L);
        when(repository.findById("DM-1")).thenReturn(Optional.of(row));
    }
    @Test void newPersonPolicyAcceptsTwentyCharacterNameAndFiftyCharacterDescription() throws Exception {
        var result=service.save(null,request("N".repeat(20),"D".repeat(50),true),"admin");
        assertEquals(20,result.path("documentName").asText().length());
        assertEquals(50,result.path("description").asText().length());
    }
    @Test void newPersonPolicyRejectsOverlongNameOrDescription() throws Exception {
        assertThrows(IllegalArgumentException.class,()->service.save(null,request("N".repeat(21),"ok",true),"admin"));
        assertThrows(IllegalArgumentException.class,()->service.save(null,request("name","D".repeat(51),true),"admin"));
    }
    @Test void newLegacyPolicyUsesThirtyCharacterNameLimit() throws Exception {
        assertDoesNotThrow(()->service.save(null,request("N".repeat(30),"ok",false),"admin"));
        assertThrows(IllegalArgumentException.class,()->service.save(null,request("N".repeat(31),"ok",false),"admin"));
        assertThrows(IllegalArgumentException.class,()->service.save(null,request("name","D".repeat(51),false),"admin"));
    }
    @Test void existingLongValuesMayRemainAndStatusCanChange() throws Exception {
        var original=request("An Existing Long Document Name","D".repeat(65),true); existing(original);
        var updated=service.save("DM-1",original.deepCopy(),"admin");
        assertEquals("An Existing Long Document Name",updated.path("documentName").asText());
        assertEquals(65,updated.path("description").asText().length());
        assertEquals("INACTIVE",service.status("DM-1","INACTIVE","admin").path("status").asText());
    }
    @Test void existingLongValuesCannotBeReplacedWithAnotherOverlongValue() throws Exception {
        var original=request("An Existing Long Document Name","D".repeat(65),true); existing(original);
        var newName=original.deepCopy();
        ((ObjectNode)newName.path("documentTypeAssignments").get(0)).putArray("documentNames").add("Another Long Document Name");
        assertThrows(IllegalArgumentException.class,()->service.save("DM-1",newName,"admin"));
        var newDescription=original.deepCopy().put("description","E".repeat(60));
        assertThrows(IllegalArgumentException.class,()->service.save("DM-1",newDescription,"admin"));
    }
}
