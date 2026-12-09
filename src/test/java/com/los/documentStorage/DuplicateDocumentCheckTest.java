package com.los.documentStorage;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class DuplicateDocumentCheckTest {
    @Test void customerAndLoanScopesRespectDocumentAndPerson() {
        assertTrue(DuplicateDocumentCheck.sameCustomerScope("Signature", "KEY_PERSON:P1", "signature", "KEY_PERSON:P1"));
        assertFalse(DuplicateDocumentCheck.sameCustomerScope("Signature", "KEY_PERSON:P1", "Signature", "KEY_PERSON:P2"));
        assertFalse(DuplicateDocumentCheck.sameCustomerScope("Additional Document", "DOCUMENT_MASTER:A", "Additional Document", "DOCUMENT_MASTER:B"));
        assertTrue(DuplicateDocumentCheck.sameCustomerScope("Income Proof", "creation-id-1", "Income Proof", "creation-id-2"));
        assertTrue(DuplicateDocumentCheck.sameLoanScope("DM1", "Proof", "P1", "DM1", "Proof", "P1"));
        assertFalse(DuplicateDocumentCheck.sameLoanScope("DM1", "Proof", "P1", "DM1", "Proof", "P2"));
        assertFalse(DuplicateDocumentCheck.sameLoanScope("DM1", "Proof", "P1", "DM2", "Proof", "P1"));
    }
    @Test void anUnavailableExistingFileDoesNotSilentlyBypassTheCheck() {
        var storage=mock(DocumentStorageService.class);
        assertThrows(IllegalStateException.class, () -> DuplicateDocumentCheck.matchesStored(storage, "file", "version", 1L, new byte[]{1}));
    }
}
