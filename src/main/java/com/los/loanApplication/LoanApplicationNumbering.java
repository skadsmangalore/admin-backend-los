package com.los.loanApplication;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Map;

@Service
public class LoanApplicationNumbering {
    private static final Map<String, String> PREFIXES = Map.ofEntries(
        Map.entry("HOME_LOAN", "HL"), Map.entry("PERSONAL_LOAN", "PL"),
        Map.entry("VEHICLE_LOAN", "VL"), Map.entry("EDUCATION_LOAN", "EL"),
        Map.entry("GOLD_LOAN", "GL"), Map.entry("BUSINESS_LOAN", "BL"),
        Map.entry("MSME_LOAN", "ML"), Map.entry("WORKING_CAPITAL_LOAN", "WC"),
        Map.entry("TERM_LOAN", "TL"), Map.entry("CROP_LOAN", "CL"),
        Map.entry("KCC", "KC"), Map.entry("SHORT_TERM_CROP_LOAN", "STC"),
        Map.entry("TRACTOR_LOAN", "TR"), Map.entry("AGRICULTURAL_GOLD_LOAN", "AGL"),
        Map.entry("FARM_EQUIPMENT_LOAN", "FE"), Map.entry("ALLIED_AGRICULTURE_LOANS", "AA"),
        Map.entry("LONG_TERM_AGRI_LOAN", "LA"), Map.entry("LAP", "LP"),
        Map.entry("OD", "OD"), Map.entry("CC", "CC"), Map.entry("DL", "DL"),
        Map.entry("GEN", "GEN")
    );
    private static final DateTimeFormatter DATE = DateTimeFormatter.BASIC_ISO_DATE;

    private final LoanApplicationSequenceRepository sequences;

    public LoanApplicationNumbering(LoanApplicationSequenceRepository sequences) {
        this.sequences = sequences;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public String nextId(String category, LocalDate saveDate) {
        String loanType = category == null || category.isBlank() ? "GEN" : category.trim().toUpperCase(Locale.ROOT);
        String prefix = PREFIXES.get(loanType);
        if (prefix == null) throw new IllegalArgumentException("Unsupported loan product type for application ID: " + loanType);
        if (saveDate == null) throw new IllegalArgumentException("Application save date is required");

        LoanApplicationSequence sequence = sequences.lockByLoanType(loanType)
            .orElseThrow(() -> new IllegalStateException("Loan application numbering is not configured for " + loanType + "; apply the database migration"));
        long next = sequence.getLastNumber() + 1;
        if (next > 99999) throw new IllegalStateException("Loan application numbers are exhausted for " + loanType);
        sequence.setLastNumber(next);
        return String.format(Locale.ROOT, "APP-%s-%s-%05d", prefix, DATE.format(saveDate), next);
    }
}
