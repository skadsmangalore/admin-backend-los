package com.los.documentMaster;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.los.authEntity.AdminAccount;
import com.los.authRepository.AdminAccountRepository;
import com.los.origination.OriginationException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.AfterEach;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import java.time.LocalDateTime;
import java.util.Optional;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class DocumentApprovalServiceTest {
    private final DocumentApprovalRepository repository=mock(DocumentApprovalRepository.class);
    private final DocumentMasterService documents=mock(DocumentMasterService.class);
    private final AdminAccountRepository admins=mock(AdminAccountRepository.class);
    private final ObjectMapper mapper=new ObjectMapper();
    private final DocumentApprovalService service=new DocumentApprovalService(repository,documents,admins,mapper);

    private DocumentApproval pending() {
        var request=new DocumentApproval(); request.setId("r1"); request.setDocumentId("d1");
        request.setAction("UPDATE"); request.setStatus("PENDING"); request.setMakerId("maker");
        request.setSubmittedAt(LocalDateTime.now()); request.setProposedJson("{\"version\":2,\"documentName\":\"New\"}");
        when(repository.lockRequest("r1")).thenReturn(Optional.of(request));
        when(repository.saveAndFlush(any())).thenAnswer(invocation->invocation.getArgument(0));
        return request;
    }
    @AfterEach void clearSecurityContext() { SecurityContextHolder.clearContext(); }
    private void authenticate(String id,String role) {
        SecurityContextHolder.getContext().setAuthentication(new TestingAuthenticationToken(id,null,role));
    }
    @Test void nonAdminMakerCannotApproveTheirOwnRequest() {
        authenticate("maker","ROLE_STAFF");
        var request=pending();
        assertThrows(OriginationException.class,()->service.decide("r1","maker",true,null));
        assertEquals("PENDING",request.getStatus()); verifyNoInteractions(documents);
    }
    @Test void adminCanApproveTheirOwnRequest() {
        authenticate("maker","ROLE_ADMIN");
        var request=pending();
        when(documents.save(eq("d1"),any(),eq("maker"))).thenReturn(mapper.createObjectNode().put("id","d1"));
        var result=service.decide("r1","maker",true,null);
        assertEquals("APPROVED",result.path("status").asText());
        assertEquals(request.getMakerId(),request.getCheckerId());
        verify(documents).save(eq("d1"),any(),eq("maker"));
    }
    @Test void adminCanRejectTheirOwnRequestWithAReason() {
        authenticate("maker","ROLE_ADMIN");
        var request=pending();
        assertThrows(IllegalArgumentException.class,()->service.decide("r1","maker",false," "));
        var result=service.decide("r1","maker",false,"Correction required");
        assertEquals("REJECTED",result.path("status").asText());
        assertEquals(request.getMakerId(),request.getCheckerId());
        assertEquals("Correction required",request.getRejectionReason());
        verifyNoInteractions(documents);
    }
    @Test void anotherAdminsAuthorityCannotAuthorizeSelfApproval() {
        authenticate("another-admin","ROLE_ADMIN");
        var request=pending();
        assertThrows(OriginationException.class,()->service.decide("r1","maker",true,null));
        assertEquals("PENDING",request.getStatus()); verifyNoInteractions(documents);
    }
    @Test void rejectionRequiresReasonAndNeverChangesLiveDocument() {
        var request=pending();
        assertThrows(IllegalArgumentException.class,()->service.decide("r1","checker",false," "));
        var result=service.decide("r1","checker",false,"Missing details");
        assertEquals("REJECTED",result.path("status").asText());
        assertEquals("Missing details",request.getRejectionReason()); verifyNoInteractions(documents);
    }
    @Test void approvalAppliesStoredProposalOnce() {
        var request=pending();
        when(documents.save(eq("d1"),any(),eq("checker"))).thenReturn(mapper.createObjectNode().put("id","d1"));
        var result=service.decide("r1","checker",true,null);
        assertEquals("APPROVED",result.path("status").asText());
        assertEquals("checker",request.getCheckerId());
        assertThrows(OriginationException.class,()->service.decide("r1","checker2",true,null));
        verify(documents,times(1)).save(eq("d1"),any(),eq("checker"));
    }
    @Test void submittingChangeDoesNotApplyIt() {
        when(documents.get("d1")).thenReturn(mapper.createObjectNode().put("id","d1").put("version",2));
        when(repository.saveAndFlush(any())).thenAnswer(invocation->invocation.getArgument(0));
        var result=service.submit("d1",mapper.createObjectNode().put("documentName","New"),"maker");
        assertEquals("PENDING",result.path("status").asText());
        assertEquals(2,result.path("proposed").path("version").asInt());
        verify(documents,never()).save(any(),any(),any());
    }
    @Test void concurrentPendingUpdateIsRejected() {
        when(repository.existsByDocumentIdAndStatus("d1","PENDING")).thenReturn(true);
        assertThrows(OriginationException.class,()->service.submit("d1",mapper.createObjectNode(),"maker"));
        verifyNoInteractions(documents);
    }
    @Test void listShowsAdminEmailsForExistingRequests() {
        var request=pending(); request.setCheckerId("checker");
        var maker=new AdminAccount(); maker.setId("maker"); maker.setEmail("maker@example.com");
        var checker=new AdminAccount(); checker.setId("checker"); checker.setEmail("checker@example.com");
        when(repository.findAllByOrderBySubmittedAtDesc()).thenReturn(List.of(request));
        when(admins.findAllById(any())).thenReturn(List.of(maker,checker));
        var result=service.list().getFirst();
        assertEquals("maker@example.com",result.path("makerEmail").asText());
        assertEquals("checker@example.com",result.path("checkerEmail").asText());
        assertEquals("maker",result.path("makerId").asText());
    }
    @Test void missingAdminDoesNotPreventViewingTheRequest() {
        var request=pending();
        when(repository.findAllByOrderBySubmittedAtDesc()).thenReturn(List.of(request));
        when(admins.findAllById(any())).thenReturn(List.of());
        var result=service.list().getFirst();
        assertFalse(result.has("makerEmail"));
        assertEquals("maker",result.path("makerId").asText());
    }
}
