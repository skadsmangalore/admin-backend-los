package com.los.documentMaster;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.los.customerRepository.CustomerDocumentRepository;
import com.los.loanApplication.LoanApplicationFileRepository;
import org.junit.jupiter.api.Test;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class PendingDocumentVisibilityTest {
    private final ObjectMapper mapper=new ObjectMapper();
    private final DocumentMasterRepository repository=mock(DocumentMasterRepository.class);
    private final DocumentMasterService service=new DocumentMasterService(repository,mock(LoanApplicationFileRepository.class),mock(CustomerDocumentRepository.class),mapper);
    private DocumentMaster row(String id,String name) {
        var row=new DocumentMaster(); row.setId(id); row.setDocumentCode(id); row.setDocumentName(name); row.setStatus("ACTIVE");
        row.setConfigJson("{\"documentName\":\""+name+"\",\"status\":\"ACTIVE\",\"customerType\":\"Both\",\"workflowStages\":[\"Customer Onboarding\",\"Loan Application\"],\"loanProducts\":[\"HOME_LOAN\"]}");
        row.setCreatedAt(LocalDateTime.now()); row.setUpdatedAt(LocalDateTime.now()); row.setCreatedBy("maker"); row.setUpdatedBy("maker");
        return row;
    }
    @Test void pendingEditIsHiddenFromCustomerAndLoanRequirementsButNotMaster() {
        var pending=row("d1","ITR"); var active=row("d2","PAN");
        when(repository.findAllByOrderByDocumentNameAsc()).thenReturn(List.of(pending,active));
        when(repository.pendingApprovalDocumentIds()).thenReturn(List.of("d1"));
        var records=service.list("","ACTIVE",1,500);
        assertEquals(2,records.size());
        assertTrue(records.stream().filter(n->n.path("id").asText().equals("d1")).findFirst().orElseThrow().path("approvalPending").asBoolean());
        assertFalse(records.stream().filter(n->n.path("id").asText().equals("d2")).findFirst().orElseThrow().path("approvalPending").asBoolean());
        assertEquals(List.of("d2"),service.customerRequirements("Individual","").stream().map(n->n.path("id").asText()).toList());
        assertEquals(List.of("d2"),service.requirements("Individual","","HOME_LOAN").stream().map(n->n.path("id").asText()).toList());
    }
    @Test void rejectionOrApprovalRestoresAvailableVersion() {
        var document=row("d1","ITR");
        when(repository.findAllByOrderByDocumentNameAsc()).thenReturn(List.of(document));
        when(repository.pendingApprovalDocumentIds()).thenReturn(List.of("d1"),List.of());
        assertTrue(service.customerRequirements("Individual","").isEmpty());
        assertEquals("d1",service.customerRequirements("Individual","").getFirst().path("id").asText());
    }
    @Test void pendingDocumentCannotBeUploadedAsAnActiveCustomerRequirement() {
        var document=row("d1","ITR");
        when(repository.findById("d1")).thenReturn(Optional.of(document));
        when(repository.pendingApprovalDocumentIds()).thenReturn(List.of("d1"));
        assertThrows(IllegalArgumentException.class,()->service.customerRequirementForUpload("d1","Individual",""));
    }
}
