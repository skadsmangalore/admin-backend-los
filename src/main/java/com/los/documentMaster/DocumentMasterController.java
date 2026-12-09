package com.los.documentMaster;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import java.security.Principal;
import java.util.List;

@RestController @RequestMapping(value="/api/document-master", produces="application/json")
public class DocumentMasterController {
    private final DocumentMasterService service;
    private final DocumentApprovalService approvals;
    public DocumentMasterController(DocumentMasterService service,DocumentApprovalService approvals){this.service=service;this.approvals=approvals;}
    @GetMapping public List<? extends JsonNode> list(@RequestParam(defaultValue="") String search,@RequestParam(defaultValue="") String status,@RequestParam(defaultValue="1") int page,@RequestParam(defaultValue="500") int pageSize){return service.list(search,status,page,pageSize);}
    @GetMapping("/next-code") public java.util.Map<String,String> nextCode(@RequestParam String category){return java.util.Map.of("code",service.previewDocumentCode(category));}
    @GetMapping("/customer-requirements") public List<? extends JsonNode> customerRequirements(@RequestParam String customerType,@RequestParam(defaultValue="") String constitution){return service.customerRequirements(customerType,constitution);}
    @GetMapping("/{id}") public JsonNode get(@PathVariable String id){return service.get(id);}
    @PostMapping @ResponseStatus(HttpStatus.ACCEPTED) public JsonNode create(@RequestBody JsonNode body,Principal actor){return approvals.submit(null,body,actor.getName());}
    @PutMapping("/{id}") @ResponseStatus(HttpStatus.ACCEPTED) public JsonNode update(@PathVariable String id,@RequestBody JsonNode body,Principal actor){return approvals.submit(id,body,actor.getName());}
    @PatchMapping("/{id}/status") @ResponseStatus(HttpStatus.ACCEPTED) public JsonNode status(@PathVariable String id,@RequestBody JsonNode body,Principal actor){return approvals.submitStatus(id,body.path("status").asText(),actor.getName());}
    @DeleteMapping("/{id}") public void delete(@PathVariable String id){throw new com.los.origination.OriginationException(HttpStatus.CONFLICT,"Deletion is unavailable during the approval workflow. Submit an inactive status instead.");}
}
