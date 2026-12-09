package com.los.origination;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Locale;

/** Shared validation for the versioned frontend configuration contracts. */
public final class JsonFields {
    private JsonFields() {}
    public static ObjectNode object(JsonNode value) {
        if (value == null || !value.isObject()) throw new IllegalArgumentException("A JSON object is required");
        if (value.toString().length() > 500_000) throw new IllegalArgumentException("Request is too large");
        return ((ObjectNode) value).deepCopy();
    }
    public static ObjectNode read(ObjectMapper mapper, String value) {
        try { return object(mapper.readTree(value)); }
        catch (java.io.IOException ex) { throw new IllegalArgumentException("Invalid JSON payload"); }
    }
    public static String text(JsonNode node, String key, int max) {
        JsonNode value = node.path(key);
        if (!value.isTextual() || value.asText().isBlank() || value.asText().trim().length() > max)
            throw new IllegalArgumentException(key + " is required (maximum " + max + " characters)");
        return value.asText().trim();
    }
    public static BigDecimal number(JsonNode node, String key, boolean required) {
        JsonNode value = node.path(key);
        if (value.isMissingNode() || value.isNull() || value.asText().isBlank()) {
            if (required) throw new IllegalArgumentException(key + " is required");
            return null;
        }
        try {
            BigDecimal result = new BigDecimal(value.asText());
            if (result.signum() < 0 || result.compareTo(new BigDecimal("999999999999999")) > 0)
                throw new NumberFormatException();
            return result;
        } catch (NumberFormatException ex) { throw new IllegalArgumentException(key + " must be a non-negative number within the supported range"); }
    }
    public static LocalDate date(JsonNode node, String key) {
        String value = node.path(key).asText("");
        if (value.isBlank()) return null;
        try { return LocalDate.parse(value); }
        catch (RuntimeException ex) { throw new IllegalArgumentException(key + " must use YYYY-MM-DD"); }
    }
    public static boolean contains(JsonNode array, String value) {
        for (JsonNode item : array) if (item.asText().equalsIgnoreCase(value)) return true;
        return false;
    }
    public static String categoryLabel(String category) {
        StringBuilder label = new StringBuilder();
        for (String word : category.toLowerCase(Locale.ROOT).split("_")) {
            if (!word.isEmpty()) label.append(Character.toUpperCase(word.charAt(0))).append(word.substring(1)).append(' ');
        }
        return label.toString().trim();
    }
}
