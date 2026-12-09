package com.los.documentMaster;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.los.authRepository.AdminAccountRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

/** Opt-in only: all test writes are rolled back against the configured Oracle database. */
@SpringBootTest(properties={"spring.mail.from=local-test@example.invalid", "spring.mail.username=local-test", "spring.mail.password=unused", "jwt.secret=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=", "gcp.storage.enabled=false"})
@Transactional
@EnabledIfSystemProperty(named="test.documentApprovalOracle",matches="true")
class DocumentApprovalOracleIntegrationTest {
    @Autowired DocumentApprovalService approvals;
    @Autowired DocumentMasterService documents;
    @Autowired AdminAccountRepository admins;
    @Autowired ObjectMapper mapper;

    @AfterEach void clearSecurityContext() { SecurityContextHolder.clearContext(); }
    @Test void adminCanApproveAndRejectOwnRequests() throws Exception {
        String name="Test"+UUID.randomUUID().toString().substring(0,8);
        ObjectNode input=(ObjectNode)mapper.readTree("""
            {"documentCode":"","generateDocumentCode":true,"loanProducts":["HOME_LOAN"],
             "customerType":"Both","workflowStages":["Loan Application"],"mandatory":true,"status":"ACTIVE",
             "documentTypeAssignments":[{"documentType":"Other","documentNames":["placeholder"]}],
             "policyVersion":2,"documentCategory":"KYC","loanCategory":"RETAIL_LOANS","documentFormat":"Copy",
             "applicantRoles":["Primary Applicant"],"minimumDocuments":1,"maximumDocuments":1}
            """);
        ((ObjectNode)input.path("documentTypeAssignments").get(0)).putArray("documentNames").add(name);
        input.put("documentName",name);
        int before=documents.list(name,"",1,500).size();
        var maker=admins.findAll(PageRequest.of(0,1)).stream().findFirst().orElseThrow();
        SecurityContextHolder.getContext().setAuthentication(new TestingAuthenticationToken(maker.getId(),null,"ROLE_ADMIN"));
        var pending=approvals.submit(null,input,maker.getId());
        assertEquals(maker.getEmail(),pending.path("makerEmail").asText());
        assertEquals(before,documents.list(name,"",1,500).size());
        var approved=approvals.decide(pending.path("id").asText(),maker.getId(),true,null);
        assertEquals(maker.getId(),approved.path("checkerId").asText());
        String id=approved.path("documentId").asText();
        ObjectNode current=documents.get(id);
        assertEquals(name,current.path("documentName").asText());
        ObjectNode changed=current.deepCopy().put("description","Proposed change");
        var update=approvals.submit(id,changed,maker.getId());
        assertNotEquals("Proposed change",documents.get(id).path("description").asText());
        approvals.decide(update.path("id").asText(),maker.getId(),true,null);
        assertEquals("Proposed change",documents.get(id).path("description").asText());
        var rejected=approvals.submit(id,documents.get(id).deepCopy().put("description","Rejected change"),maker.getId());
        approvals.decide(rejected.path("id").asText(),maker.getId(),false,"Needs correction");
        assertEquals("Proposed change",documents.get(id).path("description").asText());
    }
}
