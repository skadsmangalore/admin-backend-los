package com.los.loanApplication;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import java.math.BigDecimal;
import static org.junit.jupiter.api.Assertions.assertEquals;

class FloatingOdApplicationTest {
    @Test void floatingOdSlabUsesCalculatedRateRatherThanStaleFixedRate() {
        var mapper=new ObjectMapper();
        var app=mapper.createObjectNode().put("applicationDate","2026-01-01");
        var loan=app.putObject("loanDetails").put("calculationMethod","Daily Outstanding Balance");
        var product=mapper.createObjectNode().put("category","OD").put("interestApplicable",true)
            .put("interestType","Floating").put("interestRateType","Slab Based")
            .put("foirRequired","NO").put("emiStartRule","Not Applicable (N/A)").put("interestBasis","Actual/365");
        product.putArray("slabInterestRates").addObject().put("fromAmount",100000).put("toAmount",500000).put("rate",5).put("interestRate",9);
        LoanApplicationFinancials.apply(app,loan,product,new BigDecimal("200000"),new BigDecimal("12"),true);
        assertEquals(0,new BigDecimal("9").compareTo(loan.path("interestRate").decimalValue()));
    }
    @Test void fdLoanUsesItsOwnFdRateAndProductFdSpread() {
        var mapper=new ObjectMapper();
        var app=mapper.createObjectNode().put("applicationDate","2026-01-01");
        var loan=app.putObject("loanDetails").put("calculationMethod","Daily Outstanding Balance");
        loan.putObject("productSpecificDetails").putObject("fields").put("odFdInterestRate",7);
        var product=mapper.createObjectNode().put("category","OD").put("odFacility","OD against FD")
            .put("interestApplicable",true).put("interestType","Floating").put("interestRateType","Fixed Rate")
            .put("interestRate",12).put("odFdSpreadPercent",2).put("foirRequired","NO")
            .put("emiStartRule","Not Applicable (N/A)").put("interestBasis","Actual/365");
        LoanApplicationFinancials.apply(app,loan,product,new BigDecimal("200000"),new BigDecimal("12"),false);
        assertEquals(0,new BigDecimal("9").compareTo(loan.path("interestRate").decimalValue()));
        loan.put("interestRate",12);
        org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,()->
            LoanApplicationFinancials.apply(app,loan,product,new BigDecimal("200000"),new BigDecimal("12"),true));
    }
    @Test void missingFdRateNeverFallsBackToAStaleSubmittedRate() {
        var mapper=new ObjectMapper();
        var app=mapper.createObjectNode().put("applicationDate","2026-01-01");
        var loan=app.putObject("loanDetails").put("calculationMethod","Daily Outstanding Balance").put("interestRate",12);
        loan.putObject("productSpecificDetails").putObject("fields");
        var product=mapper.createObjectNode().put("category","OD").put("odFacility","OD against FD")
            .put("interestApplicable",true).put("interestRate",12).put("odFdSpreadPercent",2)
            .put("foirRequired","NO").put("emiStartRule","Not Applicable (N/A)").put("interestBasis","Actual/365");
        LoanApplicationFinancials.apply(app,loan,product,new BigDecimal("200000"),new BigDecimal("12"),false);
        org.junit.jupiter.api.Assertions.assertTrue(loan.path("interestRate").isNull());
        org.junit.jupiter.api.Assertions.assertTrue(loan.path("totalInterest").isNull());
    }
    @Test void newStockOdApplicationUsesItsCurrentResolvedProductRate() {
        var mapper=new ObjectMapper();
        for (String rate : new String[]{"9", "10"}) {
            var app=mapper.createObjectNode().put("applicationDate","2026-01-01");
            var loan=app.putObject("loanDetails").put("calculationMethod","Daily Outstanding Balance");
            var product=mapper.createObjectNode().put("category","OD").put("odFacility","OD against Stock")
                .put("interestApplicable",true).put("interestType","Floating").put("interestRateType","Fixed Rate")
                .put("interestRate",rate).put("foirRequired","NO").put("emiStartRule","Not Applicable (N/A)").put("interestBasis","Actual/365");
            LoanApplicationFinancials.apply(app,loan,product,new BigDecimal("200000"),new BigDecimal("12"),true);
            assertEquals(0,new BigDecimal(rate).compareTo(loan.path("interestRate").decimalValue()));
        }
    }
}
