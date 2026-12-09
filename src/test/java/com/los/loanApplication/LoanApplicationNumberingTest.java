package com.los.loanApplication;

import org.junit.jupiter.api.Test;
import org.mockito.MockMakers;
import java.time.LocalDate;
import java.util.Map;
import java.util.Optional;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class LoanApplicationNumberingTest {
    private final LoanApplicationSequenceRepository sequences =
        mock(LoanApplicationSequenceRepository.class, withSettings().mockMaker(MockMakers.PROXY));
    private final LoanApplicationNumbering numbering = new LoanApplicationNumbering(sequences);

    @Test void sameLoanTypeContinuesItsNumberOnTheNextDate() {
        var education = row("EDUCATION_LOAN", 0);
        when(sequences.lockByLoanType("EDUCATION_LOAN")).thenReturn(Optional.of(education));
        assertEquals("APP-EL-20261014-00001", numbering.nextId("EDUCATION_LOAN", LocalDate.of(2026, 10, 14)));
        assertEquals("APP-EL-20261015-00002", numbering.nextId("EDUCATION_LOAN", LocalDate.of(2026, 10, 15)));
        assertEquals(2, education.getLastNumber());
    }

    @Test void anotherLoanTypeHasItsOwnCounter() {
        when(sequences.lockByLoanType("PERSONAL_LOAN")).thenReturn(Optional.of(row("PERSONAL_LOAN", 0)));
        assertEquals("APP-PL-20261015-00001", numbering.nextId("PERSONAL_LOAN", LocalDate.of(2026, 10, 15)));
    }

    @Test void everyProductMasterCategoryUsesItsDocumentedPrefix() {
        Map<String, String> prefixes = Map.ofEntries(
            Map.entry("HOME_LOAN", "HL"), Map.entry("PERSONAL_LOAN", "PL"),
            Map.entry("VEHICLE_LOAN", "VL"), Map.entry("EDUCATION_LOAN", "EL"),
            Map.entry("GOLD_LOAN", "GL"), Map.entry("BUSINESS_LOAN", "BL"),
            Map.entry("MSME_LOAN", "ML"), Map.entry("WORKING_CAPITAL_LOAN", "WC"),
            Map.entry("TERM_LOAN", "TL"), Map.entry("CROP_LOAN", "CL"),
            Map.entry("KCC", "KC"), Map.entry("SHORT_TERM_CROP_LOAN", "STC"),
            Map.entry("TRACTOR_LOAN", "TR"), Map.entry("AGRICULTURAL_GOLD_LOAN", "AGL"),
            Map.entry("FARM_EQUIPMENT_LOAN", "FE"), Map.entry("ALLIED_AGRICULTURE_LOANS", "AA"),
            Map.entry("LONG_TERM_AGRI_LOAN", "LA"), Map.entry("LAP", "LP"),
            Map.entry("OD", "OD"), Map.entry("CC", "CC"), Map.entry("DL", "DL")
        );
        prefixes.forEach((category, prefix) -> {
            when(sequences.lockByLoanType(category)).thenReturn(Optional.of(row(category, 0)));
            assertEquals("APP-" + prefix + "-20261014-00001",
                numbering.nextId(category, LocalDate.of(2026, 10, 14)), category);
        });
    }

    @Test void productlessDraftUsesGeneralCounterButUnknownTypeFails() {
        when(sequences.lockByLoanType("GEN")).thenReturn(Optional.of(row("GEN", 0)));
        assertEquals("APP-GEN-20261014-00001", numbering.nextId("", LocalDate.of(2026, 10, 14)));
        assertThrows(IllegalArgumentException.class,
            () -> numbering.nextId("UNRECOGNIZED_LOAN", LocalDate.of(2026, 10, 14)));
    }

    @Test void missingSeedOrExhaustedCounterCannotCreateAnId() {
        assertThrows(IllegalStateException.class,
            () -> numbering.nextId("EDUCATION_LOAN", LocalDate.of(2026, 10, 14)));
        var education = row("EDUCATION_LOAN", 99999);
        when(sequences.lockByLoanType("EDUCATION_LOAN")).thenReturn(Optional.of(education));
        assertThrows(IllegalStateException.class,
            () -> numbering.nextId("EDUCATION_LOAN", LocalDate.of(2026, 10, 14)));
        assertEquals(99999, education.getLastNumber());
    }

    private LoanApplicationSequence row(String category, long lastNumber) {
        var row = new LoanApplicationSequence();
        row.setLoanType(category);
        row.setLastNumber(lastNumber);
        return row;
    }
}
