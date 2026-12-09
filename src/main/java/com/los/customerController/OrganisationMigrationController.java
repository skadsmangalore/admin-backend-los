package com.los.customerController;

import com.los.customerServiceImpl.OrganisationMigrationService;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/organisation-migration")
public class OrganisationMigrationController {
    private final OrganisationMigrationService migration;

    public OrganisationMigrationController(OrganisationMigrationService migration) {
        this.migration = migration;
    }

    @GetMapping(value = "/{customerId}/export", produces = "application/zip")
    public ResponseEntity<byte[]> exportPackage(@PathVariable String customerId) {
        byte[] archive = migration.exportPackage(customerId);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=organisation-" + customerId + "-migration.zip")
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .contentType(MediaType.parseMediaType("application/zip"))
                .body(archive);
    }

    @PostMapping(value = "/import", consumes = "application/zip", produces = "application/json")
    public OrganisationMigrationService.ImportResult importPackage(@RequestBody byte[] archive) {
        return migration.importPackage(archive);
    }
}
