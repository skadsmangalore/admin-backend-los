package com.los.audit;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class AuditCsvTest {
    @Test void escapesQuotesAndNeutralizesSpreadsheetFormulas() {
        assertEquals("\"' =1+2\"", AuditCsv.cell(" =1+2"));
        assertEquals("\"O\"\"Reilly\"", AuditCsv.cell("O\"Reilly"));
        assertEquals("\"line one line two\"", AuditCsv.cell("line one\r\nline two"));
    }
}
