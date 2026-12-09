package com.los.customerDocumentExtraction;

import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;
import java.util.Map;

@RestController
@RequestMapping("/api/customer-document-extraction")
public class PdfDocumentExtractionController {
    private final PdfDocumentExtraction extraction = new PdfDocumentExtraction();

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<?> extract(@RequestParam String type, @RequestParam MultipartFile file) {
        try {
            return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(Map.of("fields", extraction.extract(type, file).fields()));
        } catch (ResponseStatusException e) {
            return ResponseEntity.status(e.getStatusCode()).cacheControl(CacheControl.noStore()).body(Map.of("message", e.getReason()));
        }
    }
}
