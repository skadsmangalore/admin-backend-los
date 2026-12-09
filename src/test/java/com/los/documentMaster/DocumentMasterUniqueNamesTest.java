package com.los.documentMaster;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.los.loanApplication.LoanApplicationFileRepository;
import com.los.origination.OriginationException;
import org.junit.jupiter.api.Test;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class DocumentMasterUniqueNamesTest {
    private final ObjectMapper mapper=new ObjectMapper();
    private final DocumentMasterRepository repository=mock(DocumentMasterRepository.class);
    private final com.los.customerRepository.CustomerDocumentRepository customerFiles=mock(com.los.customerRepository.CustomerDocumentRepository.class);
    private final DocumentMasterService service=new DocumentMasterService(repository,mock(LoanApplicationFileRepository.class),customerFiles,mapper);

    private ObjectNode request(String name, String status) throws Exception {
        ObjectNode input=(ObjectNode)mapper.readTree("""
            {"documentCode":"DOC","loanProducts":["HOME_LOAN"],"customerType":"Both",
             "workflowStages":["Loan Application"],"mandatory":true,"status":"ACTIVE",
             "documentTypeAssignments":[{"documentType":"Other","documentNames":["KYC"]}]}
            """);
        input.put("status",status);
        ((ObjectNode)input.path("documentTypeAssignments").get(0)).putArray("documentNames").add(name);
        return input;
    }

    private DocumentMaster existing(String id,String name,String status) throws Exception {
        var row=new DocumentMaster();
        row.setId(id); row.setDocumentCode(id); row.setDocumentName(name); row.setStatus(status);
        row.setConfigJson(request(name,status).toString());
        row.setCreatedAt(LocalDateTime.now()); row.setUpdatedAt(LocalDateTime.now());
        row.setCreatedBy("admin"); row.setUpdatedBy("admin");
        return row;
    }

    @Test void preventsDuplicatesAcrossRecordsRegardlessOfCaseAndStatus() throws Exception {
        when(repository.findAllByOrderByDocumentNameAsc()).thenReturn(List.of(existing("DM-1","KYC","INACTIVE")));
        var error=assertThrows(OriginationException.class,()->service.save(null,request("  kyc  ","ACTIVE"),"admin"));
        assertTrue(error.getMessage().contains("already exists"));
        verify(repository).lockForNameValidation();
        verify(repository,never()).saveAndFlush(any());
    }

    @Test void checksAllAssignedNamesAndLegacyNames() throws Exception {
        var row=existing("DM-1","KYC","ACTIVE");
        var config=(ObjectNode)mapper.readTree(row.getConfigJson());
        ((ObjectNode)config.path("documentTypeAssignments").get(0)).putArray("documentNames").add("PAN").add("KYC");
        row.setConfigJson(config.toString());
        when(repository.findAllByOrderByDocumentNameAsc()).thenReturn(List.of(row));
        assertThrows(OriginationException.class,()->service.save(null,request("pan","ACTIVE"),"admin"));
        config.remove("documentTypeAssignments"); config.put("documentName","Passport"); row.setConfigJson(config.toString());
        assertThrows(OriginationException.class,()->service.save(null,request("passport","ACTIVE"),"admin"));
        config.remove("documentName"); row.setConfigJson(config.toString()); row.setDocumentName("Driving Licence");
        assertThrows(OriginationException.class,()->service.save(null,request("driving licence","ACTIVE"),"admin"));
    }

    @Test void existingDuplicatesCanBeDeactivatedButCannotBeReactivated() throws Exception {
        var row=existing("DM-1","KYC","ACTIVE");
        var duplicate=existing("DM-2","kyc","INACTIVE");
        when(repository.findById("DM-1")).thenReturn(Optional.of(row));
        when(repository.findAllByOrderByDocumentNameAsc()).thenReturn(List.of(row,duplicate));
        when(repository.saveAndFlush(any())).thenAnswer(invocation->invocation.getArgument(0));
        assertEquals("INACTIVE",service.status("DM-1","INACTIVE","admin").path("status").asText());
        assertThrows(OriginationException.class,()->service.status("DM-1","ACTIVE","admin"));
    }

    @Test void updatesMayKeepTheirOwnNameButCannotAddAnotherRecordsName() throws Exception {
        var row=existing("DM-1","KYC","ACTIVE");
        var other=existing("DM-2","PAN","ACTIVE");
        when(repository.findById("DM-1")).thenReturn(Optional.of(row));
        when(repository.findAllByOrderByDocumentNameAsc()).thenReturn(List.of(row,other));
        when(repository.saveAndFlush(any())).thenAnswer(invocation->invocation.getArgument(0));
        assertEquals("KYC",service.save("DM-1",request("KYC","ACTIVE"),"admin").path("documentName").asText());
        var update=request("KYC","ACTIVE");
        ((ObjectNode)update.path("documentTypeAssignments").get(0)).withArray("documentNames").add("pan");
        assertThrows(OriginationException.class,()->service.save("DM-1",update,"admin"));
    }
    @Test void customerReferencedDocumentCannotBeDeleted() throws Exception {
        var row=existing("DM-1","KYC","ACTIVE");
        when(repository.findById("DM-1")).thenReturn(Optional.of(row));
        when(customerFiles.existsByReference("DOCUMENT_MASTER:DM-1")).thenReturn(true);
        assertThrows(OriginationException.class,()->service.delete("DM-1"));
        verify(repository,never()).delete(any());
    }
}
