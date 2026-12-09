package com.los.customerDocumentExtraction;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.springframework.http.HttpStatus;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.io.Writer;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

final class PdfDocumentExtraction {
    private static final long MAX_BYTES = 1024 * 1024;
    private static final int MAX_CHARACTERS = 200_000;
    private record Rule(String field, Pattern pattern) {}
    private static final Map<String, Rule> RULES = Map.of(
        "PAN", new Rule("pan", Pattern.compile("(?<![A-Z0-9])[A-Z]{5}[0-9]{4}[A-Z](?![A-Z0-9])")),
        "AADHAAR", new Rule("aadhaar", Pattern.compile("(?<![A-Z0-9])[2-9][0-9]{3}[ -]?[0-9]{4}[ -]?[0-9]{4}(?![A-Z0-9])")),
        "GST", new Rule("gstin", Pattern.compile("(?<![A-Z0-9])[0-9]{2}[A-Z]{5}[0-9]{4}[A-Z][1-9A-Z]Z[0-9A-Z](?![A-Z0-9])")),
        "MCA", new Rule("mcaRegistrationNo", Pattern.compile("(?<![A-Z0-9])[UL][0-9]{5}[A-Z]{2}[0-9]{4}[A-Z]{3}[0-9]{6}(?![A-Z0-9])"))
    );
    record Result(Map<String, String> fields) {}

    Result extract(String type, MultipartFile file) {
        Rule rule = RULES.get(type == null ? "" : type.toUpperCase(Locale.ROOT));
        if (rule == null) throw error("Select a supported document type.");
        if (file == null || file.isEmpty() || file.getSize() > MAX_BYTES) throw error("Select a PDF no larger than 1 MB.");
        try {
            byte[] bytes = file.getBytes();
            if (bytes.length < 5 || bytes[0] != '%' || bytes[1] != 'P' || bytes[2] != 'D' || bytes[3] != 'F' || bytes[4] != '-') throw error("Select a valid PDF file.");
            try (PDDocument document = Loader.loadPDF(bytes)) {
                if (document.isEncrypted()) throw error("Password-protected PDFs cannot be read.");
                if (document.getNumberOfPages() > 5) throw error("Select a PDF with at most 5 pages.");
                var text = new StringBuilder();
                Writer writer = new Writer() {
                    @Override public void write(char[] chars, int offset, int length) throws IOException {
                        if (text.length() + length > MAX_CHARACTERS) throw new IOException("Text limit exceeded");
                        text.append(chars, offset, length);
                    }
                    @Override public void flush() {}
                    @Override public void close() {}
                };
                new PDFTextStripper().writeText(document, writer);
                if (text.toString().isBlank()) throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, "This PDF has no readable text. Scanned documents cannot be read; please enter the details manually.");
                var matcher = rule.pattern().matcher(text.toString().toUpperCase(Locale.ROOT));
                Set<String> matches = new LinkedHashSet<>();
                while (matcher.find() && matches.size() < 2) matches.add(matcher.group().replace(" ", "").replace("-", ""));
                return new Result(matches.size() == 1 ? Map.of(rule.field(), matches.iterator().next()) : Map.of());
            }
        } catch (IOException e) {
            throw error("The PDF could not be read. Use an unprotected, text-based PDF or enter details manually.");
        }
    }
    private ResponseStatusException error(String message) { return new ResponseStatusException(HttpStatus.BAD_REQUEST, message); }
}
