package com.los.documentStorage;

import org.junit.jupiter.api.Test;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.encryption.AccessPermission;
import org.apache.pdfbox.pdmodel.encryption.StandardProtectionPolicy;
import java.io.ByteArrayOutputStream;
import java.util.Arrays;
import static org.junit.jupiter.api.Assertions.*;

class DocumentReadabilityValidatorTest {
    @Test void acceptsValidPdfAndImages() {
        assertDoesNotThrow(() -> DocumentReadabilityValidator.validate(DocumentTestFiles.pdf(), "application/pdf"));
        assertDoesNotThrow(() -> DocumentReadabilityValidator.validate(DocumentTestFiles.image("png"), "image/png"));
        assertDoesNotThrow(() -> DocumentReadabilityValidator.validate(DocumentTestFiles.image("jpeg"), "image/jpeg"));
        assertDoesNotThrow(() -> DocumentReadabilityValidator.validate(DocumentTestFiles.webp(), "image/webp"));
    }
    @Test void rejectsCorruptAndTruncatedFiles() {
        var error = assertThrows(IllegalArgumentException.class, () -> DocumentReadabilityValidator.validate("%PDF-broken".getBytes(), "application/pdf"));
        assertEquals("This file cannot be read. It may be corrupted, password-protected, or too large to process. Please upload another file.", error.getMessage());
        for (var format : new String[]{"png", "jpeg"}) {
            byte[] image = DocumentTestFiles.image(format);
            byte[] truncated = Arrays.copyOf(image, image.length / 2);
            assertThrows(IllegalArgumentException.class, () -> DocumentReadabilityValidator.validate(truncated, "image/" + format));
        }
        byte[] webp = DocumentTestFiles.webp();
        assertThrows(IllegalArgumentException.class, () -> DocumentReadabilityValidator.validate(Arrays.copyOf(webp, webp.length / 2), "image/webp"));
    }
    @Test void rejectsPasswordProtectedPdf() throws Exception {
        try (var document = new PDDocument(); var bytes = new ByteArrayOutputStream()) {
            document.addPage(new PDPage());
            document.protect(new StandardProtectionPolicy("owner", "secret", new AccessPermission()));
            document.save(bytes);
            assertThrows(IllegalArgumentException.class, () -> DocumentReadabilityValidator.validate(bytes.toByteArray(), "application/pdf"));
        }
    }
}
