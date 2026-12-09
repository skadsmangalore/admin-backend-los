package com.los.documentStorage;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import javax.imageio.stream.MemoryCacheImageInputStream;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Iterator;

/** Checks that supported uploads can be opened; it does not verify their contents. */
public final class DocumentReadabilityValidator {
    private static final long MAX_PIXELS = 40_000_000L;
    private static final long MAX_PDF_CONTENT_BYTES = 64L * 1024 * 1024;
    private DocumentReadabilityValidator() {}

    public static void validate(byte[] content, String contentType) {
        try {
            if ("application/pdf".equals(contentType)) validatePdf(content);
            else validateImage(content);
        } catch (IOException | RuntimeException ex) {
            throw new IllegalArgumentException("This file cannot be read. It may be corrupted, password-protected, or too large to process. Please upload another file.", ex);
        }
    }

    private static void validatePdf(byte[] content) throws IOException {
        int tailStart = Math.max(0, content.length - 2048);
        String tail = new String(content, tailStart, content.length - tailStart, StandardCharsets.ISO_8859_1);
        if (!tail.contains("%%EOF")) throw new IOException("Missing PDF end marker");
        try (PDDocument document = Loader.loadPDF(content)) {
            if (document.isEncrypted() || document.getNumberOfPages() == 0) throw new IOException("PDF is locked or has no pages");
            long total = 0;
            byte[] buffer = new byte[8192];
            for (PDPage page : document.getPages()) {
                try (InputStream input = page.getContents()) {
                    if (input == null) continue;
                    int count;
                    while ((count = input.read(buffer)) != -1) {
                        total += count;
                        if (total > MAX_PDF_CONTENT_BYTES) throw new IOException("PDF content exceeds validation limit");
                    }
                }
            }
        }
    }

    private static void validateImage(byte[] content) throws IOException {
        try (ImageInputStream input = new MemoryCacheImageInputStream(new ByteArrayInputStream(content))) {
            Iterator<ImageReader> readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) throw new IOException("Unsupported image");
            ImageReader reader = readers.next();
            try {
                final boolean[] warning = {false};
                reader.addIIOReadWarningListener((source, message) -> warning[0] = true);
                reader.setInput(input, true, true);
                int width = reader.getWidth(0), height = reader.getHeight(0);
                if (width <= 0 || height <= 0 || (long) width * height > MAX_PIXELS) throw new IOException("Invalid image dimensions");
                if (reader.read(0) == null || warning[0]) throw new IOException("Incomplete image");
            } finally { reader.dispose(); }
        }
    }
}
