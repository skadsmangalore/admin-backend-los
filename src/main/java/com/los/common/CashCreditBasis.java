package com.los.common;

import java.util.Locale;

/** Recognizes current and legacy Cash Credit drawing-power basis names. */
public final class CashCreditBasis {
    private CashCreditBasis() {}

    public static String normalize(String value) {
        return value == null ? "" : value.trim().toLowerCase(Locale.ROOT).replace("/book debts", "").trim();
    }

    public static boolean usesStock(String value) {
        String basis = normalize(value);
        return basis.equals("stock") || basis.equals("stock and receivables") || deductsPayables(value);
    }

    public static boolean usesReceivables(String value) {
        String basis = normalize(value);
        return basis.equals("receivables") || basis.equals("stock and receivables") || deductsPayables(value);
    }

    public static boolean deductsPayables(String value) {
        return normalize(value).equals("stock + receivables - payable");
    }

    public static boolean isBankAssessment(String value) {
        return normalize(value).equals("bank assessment");
    }
}
