package com.los.loanApplication;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertThrows;

class LoanApplicationFinancialsTest {
    private final ObjectMapper mapper = new ObjectMapper();

    @Test
    void flatProductRequiresItsOwnCalculationMethod() {
        ObjectNode application = mapper.createObjectNode();
        ObjectNode loan = application.putObject("loanDetails").put("interestRate", 12)
            .put("calculationMethod", "Reducing Balance / Daily Reducing");
        ObjectNode product = mapper.createObjectNode().put("interestRate", 12)
            .put("calculationMethod", "Flat").put("foirRequired", "NO");
        assertThrows(IllegalArgumentException.class, () -> LoanApplicationFinancials.apply(application, loan, product,
            BigDecimal.valueOf(120000), BigDecimal.valueOf(12), true));
        loan.put("calculationMethod", "Flat");
        product.put("calculationMethod", "Reducing Balance / Daily Reducing");
        assertThrows(IllegalArgumentException.class, () -> LoanApplicationFinancials.apply(application, loan, product,
            BigDecimal.valueOf(120000), BigDecimal.valueOf(12), true));
    }

    @Test
    void flatProductSuppliesMissingApplicationMethod() {
        ObjectNode application = mapper.createObjectNode();
        ObjectNode loan = application.putObject("loanDetails").put("interestRate", 12);
        ObjectNode product = mapper.createObjectNode().put("interestRate", 12)
            .put("calculationMethod", "Flat").put("foirRequired", "NO");
        LoanApplicationFinancials.apply(application, loan, product, BigDecimal.valueOf(120000), BigDecimal.valueOf(12), true);
        assertEquals("Flat", loan.path("calculationMethod").asText());
        assertEquals(11200, loan.path("estimatedEmi").asInt());
        assertEquals(14400, loan.path("totalInterest").asInt());
        assertEquals(134400, loan.path("totalPayable").asInt());
    }

    @Test
    void zeroRateMonthlyEmiRepaysPrincipalForOtherLoanMethods() {
        for (String method : java.util.List.of("Simple interest", "Reducing Balance / Monthly Reducing")) {
            ObjectNode application = mapper.createObjectNode();
            ObjectNode loan = application.putObject("loanDetails").put("calculationMethod", method).put("interestRate", 0);
            ObjectNode product = mapper.createObjectNode().put("interestRate", 0).put("foirRequired", "YES").put("emiStartRule", "Next Month");
            application.putObject("incomeEmployment").put("grossMonthlyIncome", 20000).put("otherMonthlyObligations", 500);
            LoanApplicationFinancials.apply(application, loan, product, BigDecimal.valueOf(12000), BigDecimal.valueOf(12), true);
            assertEquals(1000, loan.path("estimatedEmi").asInt(), method);
            assertEquals("7.5%", application.path("eligibility").path("foir").asText(), method);
        }
    }

    @Test
    void zeroRateDailyOutstandingEmiIncludesPrincipalRepayment() {
        ObjectNode application = mapper.createObjectNode();
        ObjectNode loan = application.putObject("loanDetails").put("calculationMethod", "Daily Outstanding Balance").put("interestRate", 0);
        ObjectNode product = mapper.createObjectNode().put("interestRate", 0).put("foirRequired", "YES").put("emiStartRule", "Next Month");
        application.putObject("incomeEmployment").put("grossMonthlyIncome", 20000).put("otherMonthlyObligations", 500);
        LoanApplicationFinancials.apply(application, loan, product, BigDecimal.valueOf(12000), BigDecimal.valueOf(12), true);
        assertEquals(1000, loan.path("estimatedEmi").asInt());
        assertEquals(0, loan.path("totalInterest").asInt());
        assertEquals("7.5%", application.path("eligibility").path("foir").asText());
    }

    @Test
    void simpleInterestUsesOriginalPrincipalAndEqualMonthlyPayments() {
        ObjectNode application = mapper.createObjectNode();
        ObjectNode loan = application.putObject("loanDetails");
        loan.put("calculationMethod", "Simple interest");
        loan.put("interestRate", 12);
        ObjectNode product = mapper.createObjectNode();
        product.put("interestRate", 12);
        product.put("foirRequired", "YES");
        application.putObject("incomeEmployment").put("grossMonthlyIncome", 10000)
            .put("otherMonthlyObligations", 1000);

        LoanApplicationFinancials.apply(application, loan, product,
            BigDecimal.valueOf(12000), BigDecimal.valueOf(12), false);

        assertEquals(1120, loan.path("estimatedEmi").asInt());
        assertEquals(1440, loan.path("totalInterest").asInt());
        assertEquals(13440, loan.path("totalPayable").asInt());
        assertEquals("21.2%", application.path("eligibility").path("foir").asText());
    }

    @Test
    void dailyOutstandingWithoutEmiUsesApplicationDateAndProductBasis() {
        ObjectNode application = mapper.createObjectNode().put("applicationDate", "2026-01-01");
        ObjectNode loan = application.putObject("loanDetails").put("calculationMethod", "Daily Outstanding Balance").put("interestRate", 12);
        ObjectNode product = mapper.createObjectNode().put("interestRate", 12).put("foirRequired", "NO")
            .put("emiStartRule", "Not Applicable (N/A)").put("interestBasis", "Actual/365");
        LoanApplicationFinancials.apply(application, loan, product, BigDecimal.valueOf(100000), BigDecimal.ONE, true);
        assertTrue(loan.path("estimatedEmi").isNull());
        assertEquals(0, new BigDecimal("1019.18").compareTo(loan.path("totalInterest").decimalValue()));
        assertEquals(0, new BigDecimal("101019.18").compareTo(loan.path("totalPayable").decimalValue()));
        product.put("interestBasis", "N/A");
        assertThrows(IllegalArgumentException.class, () -> LoanApplicationFinancials.apply(application, loan, product,
            BigDecimal.valueOf(100000), BigDecimal.ONE, true));
        LoanApplicationFinancials.apply(application, loan, product, BigDecimal.valueOf(100000), BigDecimal.ONE, false);
        assertTrue(loan.path("totalInterest").isNull());
    }
}
