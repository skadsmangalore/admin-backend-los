package com.los.customerDocumentExtraction;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import java.io.ByteArrayOutputStream;
import static org.junit.jupiter.api.Assertions.*;

class PdfDocumentExtractionTest {
    private final PdfDocumentExtraction service=new PdfDocumentExtraction();
    private MockMultipartFile pdf(String text) throws Exception {
        try(var document=new PDDocument(); var bytes=new ByteArrayOutputStream()) {
            var page=new PDPage(); document.addPage(page);
            if(text!=null)try(var stream=new PDPageContentStream(document,page)) {
                stream.beginText();stream.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA),12);
                stream.newLineAtOffset(70,700);stream.showText(text);stream.endText();
            }
            document.save(bytes);
            return new MockMultipartFile("file","sample.pdf","application/pdf",bytes.toByteArray());
        }
    }
    @Test void readsSinglePanFromTextPdf() throws Exception {
        var result=service.extract("PAN",pdf("PAN ABCDE1234F"));
        assertEquals("ABCDE1234F",result.fields().get("pan"));
    }
    @Test void readsSampleGstinAndCinPdfs() throws Exception {
        try (var gst = getClass().getResourceAsStream("/customer-document-extraction/sample-gstin-test.pdf");
             var mca = getClass().getResourceAsStream("/customer-document-extraction/sample-mca-cin-test.pdf")) {
            assertNotNull(gst);
            assertNotNull(mca);
            assertEquals("29ABCDE1234F1Z5", service.extract("GST", new MockMultipartFile("file", "gst.pdf", "application/pdf", gst)).fields().get("gstin"));
            assertEquals("U12345KA2020PTC123456", service.extract("MCA", new MockMultipartFile("file", "mca.pdf", "application/pdf", mca)).fields().get("mcaRegistrationNo"));
        }
    }
    @Test void doesNotGuessAmongMultipleGstinOrCinNumbers() throws Exception {
        assertTrue(service.extract("GST", pdf("29ABCDE1234F1Z5 27ABCDE1234F1Z5")).fields().isEmpty());
        assertTrue(service.extract("MCA", pdf("U12345KA2020PTC123456 U12345KA2020PTC123457")).fields().isEmpty());
    }
    @Test void refusesAmbiguousNumbersInsteadOfGuessing() throws Exception {
        assertTrue(service.extract("PAN",pdf("ABCDE1234F KLMNO5678P")).fields().isEmpty());
    }
    @Test void maskedAadhaarDoesNotBecomeAFullNumber() throws Exception {
        assertTrue(service.extract("AADHAAR",pdf("XXXX XXXX 1234")).fields().isEmpty());
    }
    @Test void readsAnUnmaskedAadhaarNumber() throws Exception {
        assertEquals("234567890123", service.extract("AADHAAR", pdf("Aadhaar 2345 6789 0123")).fields().get("aadhaar"));
    }
    @Test void extractionEndpointReturnsNoStoreAndAnActionableError() throws Exception {
        var mvc = org.springframework.test.web.servlet.setup.MockMvcBuilders.standaloneSetup(new PdfDocumentExtractionController()).build();
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart("/api/customer-document-extraction")
                .file(pdf("PAN ABCDE1234F")).param("type", "PAN"))
            .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk())
            .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.header().string("Cache-Control", "no-store"))
            .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.fields.pan").value("ABCDE1234F"));
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart("/api/customer-document-extraction")
                .file(pdf(null)).param("type", "PAN"))
            .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isUnprocessableEntity())
            .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.message").value(org.hamcrest.Matchers.containsString("no readable text")));
    }
    @Test void blankOrScannedPdfFailsWithActionableMessage() throws Exception {
        var error=assertThrows(org.springframework.web.server.ResponseStatusException.class,()->service.extract("PAN",pdf(null)));
        assertTrue(error.getReason().contains("no readable text"));
    }
    @Test void rejectsNonPdfAndUnknownType() {
        var fake=new MockMultipartFile("file","file.pdf","application/pdf","not a pdf".getBytes());
        assertThrows(org.springframework.web.server.ResponseStatusException.class,()->service.extract("PAN",fake));
        assertThrows(org.springframework.web.server.ResponseStatusException.class,()->service.extract("OTHER",fake));
    }
}
