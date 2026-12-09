package com.los.documentMaster;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.web.bind.annotation.*;
import java.security.Principal;
import java.util.List;

@RestController @RequestMapping(value="/api/document-master/approvals",produces="application/json")
public class DocumentApprovalController {
    private final DocumentApprovalService service;
    public DocumentApprovalController(DocumentApprovalService service){this.service=service;}
    @GetMapping public List<? extends JsonNode> list(){return service.list();}
    @PostMapping("/{id}/approve") public JsonNode approve(@PathVariable String id,Principal actor){return service.decide(id,actor.getName(),true,null);}
    @PostMapping("/{id}/reject") public JsonNode reject(@PathVariable String id,@RequestBody JsonNode body,Principal actor){return service.decide(id,actor.getName(),false,body.path("reason").asText());}
}
