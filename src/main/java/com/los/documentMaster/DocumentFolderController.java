package com.los.documentMaster;

import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController
@RequestMapping(value = "/api/document-folders", produces = "application/json")
public class DocumentFolderController {
    private final DocumentFolderService service;
    public DocumentFolderController(DocumentFolderService service) { this.service = service; }
    @GetMapping public ResponseEntity<List<DocumentFolderService.Folder>> folders() {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.folders());
    }
    @GetMapping("/{category}") public ResponseEntity<DocumentFolderService.Items> files(@PathVariable String category,
            @RequestParam String source, @RequestParam(defaultValue = "1") int page, @RequestParam(defaultValue = "25") int pageSize) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.files(category, source, page, pageSize));
    }
}
