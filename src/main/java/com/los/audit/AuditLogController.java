package com.los.audit;

import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

@RestController
@RequestMapping("/api/audit-logs")
public class AuditLogController {
    private final AuditLogService service;

    public AuditLogController(AuditLogService service) { this.service = service; }

    @GetMapping
    public Object search(@RequestParam(required = false) String customerId,
                         @RequestParam(required = false) String moduleName,
                         @RequestParam(required = false) String fromDate,
                         @RequestParam(required = false) String toDate,
                         @RequestParam(required = false) String status,
                         @RequestParam(required = false) String recordType,
                         @RequestParam(required = false) String search,
                         @RequestParam(defaultValue = "true") boolean all,
                         @RequestParam(defaultValue = "1") int page,
                         @RequestParam(defaultValue = "100") int pageSize) {
        var query = new AuditLogQuery(customerId, moduleName, fromDate, toDate, all, page, pageSize,
                status, recordType, search);
        return all ? service.all(query) : service.search(query);
    }

    @GetMapping(value = "/export", produces = "text/csv")
    public ResponseEntity<org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody> export(
            @RequestParam(required = false) String customerId,
            @RequestParam(required = false) String moduleName,
            @RequestParam(required = false) String fromDate,
            @RequestParam(required = false) String toDate,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String recordType,
            @RequestParam(required = false) String search) {
        var query = new AuditLogQuery(customerId, moduleName, fromDate, toDate, false, 1, 500,
                status, recordType, search);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=los-audit-" + LocalDate.now() + ".csv")
                .contentType(MediaType.parseMediaType("text/csv;charset=UTF-8"))
                .body(service.export(query));
    }
}
