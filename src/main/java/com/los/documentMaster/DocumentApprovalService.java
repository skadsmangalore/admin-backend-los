package com.los.documentMaster;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.los.authEntity.AdminAccount;
import com.los.authRepository.AdminAccountRepository;
import com.los.origination.OriginationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.security.core.context.SecurityContextHolder;
import java.time.LocalDateTime;
import java.util.*;

@Service @Transactional
public class DocumentApprovalService {
    private final DocumentApprovalRepository requests;
    private final DocumentMasterService documents;
    private final AdminAccountRepository admins;
    private final ObjectMapper mapper;
    public DocumentApprovalService(DocumentApprovalRepository requests,DocumentMasterService documents,AdminAccountRepository admins,ObjectMapper mapper) {
        this.requests=requests; this.documents=documents; this.admins=admins; this.mapper=mapper;
    }
    public ObjectNode submit(String documentId,JsonNode input,String maker) {
        requests.lockSubmissions();
        if(documentId!=null && requests.existsByDocumentIdAndStatus(documentId,"PENDING"))
            throw new OriginationException(HttpStatus.CONFLICT,"This document already has a change awaiting approval.");
        documents.validateProposal(documentId,input);
        ObjectNode before=documentId==null?null:documents.get(documentId);
        ObjectNode proposed=((ObjectNode)input).deepCopy();
        proposed.remove("approvalPending");
        if(before!=null) proposed.set("version",before.path("version"));
        DocumentApproval request=new DocumentApproval();
        request.setId(UUID.randomUUID().toString()); request.setDocumentId(documentId);
        request.setAction(documentId==null?"CREATE":"UPDATE"); request.setStatus("PENDING");
        request.setProposedJson(proposed.toString()); request.setBeforeJson(before==null?null:before.toString());
        request.setMakerId(maker); request.setSubmittedAt(LocalDateTime.now());
        return responses(List.of(requests.saveAndFlush(request))).getFirst();
    }
    public ObjectNode submitStatus(String id,String status,String maker) {
        ObjectNode current=documents.get(id); current.put("status",status);
        return submit(id,current,maker);
    }
    @Transactional(readOnly=true)
    public List<ObjectNode> list() { return responses(requests.findAllByOrderBySubmittedAtDesc()); }
    public ObjectNode decide(String id,String checker,boolean approve,String reason) {
        DocumentApproval request=requests.lockRequest(id).orElseThrow(()->new OriginationException(HttpStatus.NOT_FOUND,"Approval request not found."));
        if(!"PENDING".equals(request.getStatus()))throw new OriginationException(HttpStatus.CONFLICT,"This request has already been reviewed.");
        if(request.getMakerId().equals(checker) && !isAuthenticatedAdmin(checker))
            throw new OriginationException(HttpStatus.FORBIDDEN,"You cannot approve or reject your own submission.");
        if(!approve && (reason==null || reason.isBlank() || reason.trim().length()>1000))
            throw new IllegalArgumentException("Enter a rejection reason of up to 1000 characters.");
        if(approve) {
            JsonNode proposal=parse(request.getProposedJson());
            ObjectNode saved=documents.save(request.getDocumentId(),proposal,checker);
            request.setDocumentId(saved.path("id").asText());
        }
        request.setStatus(approve?"APPROVED":"REJECTED"); request.setCheckerId(checker);
        request.setDecidedAt(LocalDateTime.now()); request.setRejectionReason(approve?null:reason.trim());
        return responses(List.of(requests.saveAndFlush(request))).getFirst();
    }
    private JsonNode parse(String json) {
        try{return mapper.readTree(json);}catch(Exception e){throw new IllegalStateException("Invalid stored approval request",e);}
    }
    private boolean isAuthenticatedAdmin(String actor) {
        var authentication=SecurityContextHolder.getContext().getAuthentication();
        return authentication!=null && authentication.isAuthenticated() && actor.equals(authentication.getName())
            && authentication.getAuthorities().stream().anyMatch(role->"ROLE_ADMIN".equals(role.getAuthority()));
    }
    private List<ObjectNode> responses(List<DocumentApproval> rows) {
        Set<String> ids=new HashSet<>();
        for(DocumentApproval row:rows) {
            if(row.getMakerId()!=null)ids.add(row.getMakerId());
            if(row.getCheckerId()!=null)ids.add(row.getCheckerId());
        }
        Map<String,String> emails=new HashMap<>();
        List<String> accountIds=new ArrayList<>(ids);
        for(int offset=0;offset<accountIds.size();offset+=500)
            for(AdminAccount admin:admins.findAllById(accountIds.subList(offset,Math.min(offset+500,accountIds.size()))) )
                emails.put(admin.getId(),admin.getEmail());
        return rows.stream().map(row->response(row,emails)).toList();
    }
    private ObjectNode response(DocumentApproval r,Map<String,String> emails) {
        ObjectNode n=mapper.createObjectNode(); n.put("id",r.getId()); n.put("documentId",r.getDocumentId());
        n.put("action",r.getAction()); n.put("status",r.getStatus()); n.set("proposed",parse(r.getProposedJson()));
        if(r.getBeforeJson()!=null)n.set("before",parse(r.getBeforeJson()));
        n.put("makerId",r.getMakerId()); n.put("submittedAt",r.getSubmittedAt().toString());
        if(emails.get(r.getMakerId())!=null)n.put("makerEmail",emails.get(r.getMakerId()));
        if(r.getCheckerId()!=null)n.put("checkerId",r.getCheckerId());
        if(emails.get(r.getCheckerId())!=null)n.put("checkerEmail",emails.get(r.getCheckerId()));
        if(r.getDecidedAt()!=null)n.put("decidedAt",r.getDecidedAt().toString());
        if(r.getRejectionReason()!=null)n.put("rejectionReason",r.getRejectionReason());
        return n;
    }
}
