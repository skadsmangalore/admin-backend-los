package com.los.documentStorage;

import java.util.Arrays;
import java.util.Locale;
import java.util.Objects;

public final class DuplicateDocumentCheck {
    public static final String MESSAGE = "This file has already been uploaded for this document. Please select another file.";
    private DuplicateDocumentCheck() {}

    public static boolean sameText(String first, String second) {
        return normalize(first).equals(normalize(second));
    }

    public static boolean sameCustomerScope(String type, String reference, String savedType, String savedReference) {
        if (!sameText(type, savedType)) return false;
        String incoming = normalize(reference), saved = normalize(savedReference);
        if (incoming.startsWith("DOCUMENT_MASTER:") || saved.startsWith("DOCUMENT_MASTER:")) return incoming.equals(saved);
        if (incoming.startsWith("KEY_PERSON:") || saved.startsWith("KEY_PERSON:")) return incoming.equals(saved);
        return true;
    }

    public static boolean sameLoanScope(String masterId, String type, String person, String savedMasterId, String savedType, String savedPerson) {
        return sameText(masterId, savedMasterId) && sameText(type, savedType) && sameText(person, savedPerson);
    }

    public static boolean matchesStored(DocumentStorageService storage, String name, String version, Long savedSize, byte[] content) {
        if (savedSize != null && savedSize.longValue() != content.length) return false;
        DocumentStorageService.StoredContent saved = storage.download(name, version);
        if (saved == null || saved.content() == null) throw new IllegalStateException("Could not check existing documents. Please try again.");
        return Arrays.equals(content, saved.content());
    }

    public static boolean sameBytes(byte[] first, byte[] second) { return Arrays.equals(first, second); }

    private static String normalize(String text) { return Objects.toString(text, "").trim().toUpperCase(Locale.ROOT); }
}
