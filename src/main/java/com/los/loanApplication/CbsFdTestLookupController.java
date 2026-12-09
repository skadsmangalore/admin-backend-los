package com.los.loanApplication;

import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/loan-applications/fd-test-lookup")
class CbsFdTestLookupController {
    private final CbsFdTestLookupService service;
    CbsFdTestLookupController(CbsFdTestLookupService service) { this.service = service; }
    @GetMapping
    ResponseEntity<CbsFdTestLookupService.Result> get(@RequestParam String customerId, @RequestParam String fdAccountNo) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.lookup(customerId, fdAccountNo));
    }
}
