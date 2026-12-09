package com.los.loanApplication;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.los.origination.JsonFields;
import com.los.audit.AuditRequestInterceptor;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import java.security.Principal;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

@RestController @RequestMapping(value="/api/loan-applications", produces=MediaType.APPLICATION_JSON_VALUE)
public class LoanApplicationController {
    private final LoanApplicationService service;
    private final ObjectMapper mapper;
    public LoanApplicationController(LoanApplicationService service,ObjectMapper mapper){this.service=service;this.mapper=mapper;}
    @GetMapping public LoanApplicationService.Page list(@RequestParam(defaultValue="1") int page,@RequestParam(defaultValue="10") int pageSize,@RequestParam(defaultValue="") String search,@RequestParam(defaultValue="") String status){return service.list(page,pageSize,search,status);}
    @GetMapping("/stats") public Map<String,Long> stats(){return service.stats();}
    @GetMapping("/{id}") public JsonNode get(@PathVariable String id){return service.get(id);}
    @PostMapping(consumes=MediaType.APPLICATION_JSON_VALUE) @ResponseStatus(HttpStatus.CREATED)
    public JsonNode create(@RequestBody JsonNode body,Principal actor,HttpServletRequest request){return audited(service.create(body,List.of(),actor.getName()),request);}
    @PostMapping(consumes=MediaType.MULTIPART_FORM_DATA_VALUE) @ResponseStatus(HttpStatus.CREATED)
    public JsonNode upload(@RequestParam String payload,@RequestParam(required=false,name="loanDocuments") List<MultipartFile> files,Principal actor,HttpServletRequest request){return audited(service.create(JsonFields.read(mapper,payload),files==null?List.of():files,actor.getName()),request);}
    @PutMapping(value="/{id}",consumes=MediaType.APPLICATION_JSON_VALUE)
    public JsonNode update(@PathVariable String id,@RequestBody JsonNode body,Principal actor,HttpServletRequest request){return audited(service.update(id,body,List.of(),actor.getName()),request);}
    @PutMapping(value="/{id}",consumes=MediaType.MULTIPART_FORM_DATA_VALUE)
    public JsonNode updateWithFiles(@PathVariable String id,@RequestParam String payload,
        @RequestParam(required=false,name="loanDocuments") List<MultipartFile> files,Principal actor,HttpServletRequest request){
        return audited(service.update(id,JsonFields.read(mapper,payload),files==null?List.of():files,actor.getName()),request);
    }
    private JsonNode audited(JsonNode saved,HttpServletRequest request){
        String customerId=saved.path("customerDetails").path("customerId").asText("");
        if(!customerId.isBlank())request.setAttribute(AuditRequestInterceptor.CUSTOMER_ID,customerId);
        return saved;
    }
    @GetMapping(value="/{id}/documents/{fileId}/download", produces=MediaType.ALL_VALUE)
    public ResponseEntity<byte[]> download(@PathVariable String id,@PathVariable String fileId){
        var file=service.download(id,fileId);
        return ResponseEntity.ok().contentType(MediaType.parseMediaType(file.type()))
            .header(HttpHeaders.CONTENT_DISPOSITION,ContentDisposition.attachment().filename(file.name(),StandardCharsets.UTF_8).build().toString())
            .header("X-Content-Type-Options","nosniff").cacheControl(CacheControl.noStore()).body(file.content());
    }
    @DeleteMapping("/{id}/documents/{fileId}")
    public JsonNode deleteDocument(@PathVariable String id,@PathVariable String fileId,Principal actor,HttpServletRequest request){
        return audited(service.deleteDocument(id,fileId,actor.getName()),request);
    }
}
