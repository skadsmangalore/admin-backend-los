package com.los.underwriting;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.Test;
import java.math.BigDecimal;
import static org.junit.jupiter.api.Assertions.*;

class WorkingCapitalUnderwritingTest {
    private final ObjectMapper mapper = new ObjectMapper();

    ObjectNode application() throws Exception {
        return (ObjectNode) mapper.readTree("""
            {"loanDetails":{"loanType":"WORKING_CAPITAL_LOAN","productSpecificDetails":{"fields":{
              "workingCapitalTotalReceivables":1000000,"workingCapitalReceivables":800000,"workingCapitalReceivablesPeriodDays":90}}},
             "productSnapshot":{"category":"WORKING_CAPITAL_LOAN","drawingPowerApplicable":"YES","drawingPowerCalcMethod":"Book Debt Margin",
              "wcBookDebtMarginPercent":30,"wcEligibleReceivablesPeriodDays":90}}
            """);
    }

    @Test void calculatesDrawingPowerWithoutDeclaringEligibility() throws Exception {
        var result = WorkingCapitalUnderwriting.calculate(mapper, application(), new BigDecimal("700000"));
        assertEquals("AVAILABLE", result.path("status").asText());
        assertEquals(560000, result.path("drawingPower").asInt());
        assertEquals(140000, result.path("excessAmount").asInt());
        assertTrue(result.path("exceedsDrawingPower").asBoolean());
        assertFalse(result.has("eligibleLoanAmount"));
    }

    @Test void invalidOrMissingTermsNeverProduceDrawingPower() throws Exception {
        var app = application();
        ((ObjectNode) app.path("loanDetails").path("productSpecificDetails").path("fields")).put("workingCapitalReceivablesPeriodDays",91);
        assertTrue(WorkingCapitalUnderwriting.calculate(mapper, app, BigDecimal.TEN).path("drawingPower").isNull());
        app = application(); ((ObjectNode) app.path("productSnapshot")).remove("wcBookDebtMarginPercent");
        assertTrue(WorkingCapitalUnderwriting.calculate(mapper, app, BigDecimal.TEN).path("drawingPower").isNull());
        app = application(); ((ObjectNode) app.path("loanDetails").path("productSpecificDetails").path("fields")).remove("workingCapitalReceivablesPeriodDays");
        assertTrue(WorkingCapitalUnderwriting.calculate(mapper, app, BigDecimal.TEN).path("drawingPower").isNull());
        app = application(); ((ObjectNode) app.path("loanDetails").path("productSpecificDetails").path("fields")).put("workingCapitalTotalReceivables",1);
        assertTrue(WorkingCapitalUnderwriting.calculate(mapper, app, BigDecimal.TEN).path("drawingPower").isNull());
        app = application(); ((ObjectNode) app.path("productSnapshot")).put("drawingPowerCalcMethod","Stock Margin");
        assertTrue(WorkingCapitalUnderwriting.calculate(mapper, app, BigDecimal.TEN).path("drawingPower").isNull());
    }

    @Test void otherLoanCategoriesAreNotAffected() throws Exception {
        var app=application(); ((ObjectNode) app.path("productSnapshot")).put("category","CC");
        assertTrue(WorkingCapitalUnderwriting.calculate(mapper, app, BigDecimal.TEN).path("drawingPower").isNull());
        ((ObjectNode) app.path("loanDetails")).put("loanType","CC");
        assertNull(WorkingCapitalUnderwriting.calculate(mapper, app, BigDecimal.TEN));
    }

    @Test void exactBoundaryAndMissingOrInvalidValuesAreHandled() throws Exception {
        var app=application();
        var result=WorkingCapitalUnderwriting.calculate(mapper,app,new BigDecimal("560000"));
        assertFalse(result.path("exceedsDrawingPower").asBoolean());
        assertEquals(0,result.path("excessAmount").asInt());
        var fields=(ObjectNode)app.path("loanDetails").path("productSpecificDetails").path("fields");
        fields.remove("workingCapitalReceivables");
        assertTrue(WorkingCapitalUnderwriting.calculate(mapper,app,BigDecimal.TEN).path("drawingPower").isNull());
        fields.put("workingCapitalReceivables",800000).put("workingCapitalReceivablesPeriodDays","invalid");
        assertTrue(WorkingCapitalUnderwriting.calculate(mapper,app,BigDecimal.TEN).path("drawingPower").isNull());
        fields.put("workingCapitalReceivablesPeriodDays",90);
        ((ObjectNode)app.path("productSnapshot")).put("wcBookDebtMarginPercent",101);
        assertTrue(WorkingCapitalUnderwriting.calculate(mapper,app,BigDecimal.TEN).path("drawingPower").isNull());
    }

    @Test void stockAndCombinedMethodsUseTheSavedProductMargins() throws Exception {
        var app=application();
        var product=(ObjectNode)app.path("productSnapshot");
        var fields=(ObjectNode)app.path("loanDetails").path("productSpecificDetails").path("fields");
        fields.put("workingCapitalStockValue",300000).put("workingCapitalReceivables",1500000)
            .put("workingCapitalTotalReceivables",1500000).put("workingCapitalReceivablesPeriodDays",60);
        product.put("wcStockMarginPercent",25).put("drawingPowerCalcMethod","Stock Margin");
        assertEquals(225000,WorkingCapitalUnderwriting.calculate(mapper,app,new BigDecimal("200000")).path("drawingPower").asInt());
        product.put("drawingPowerCalcMethod","Stock and Book Debt Margin");
        var combined=WorkingCapitalUnderwriting.calculate(mapper,app,new BigDecimal("800000"));
        assertEquals(1275000,combined.path("drawingPower").asInt());
        assertEquals(225000,combined.path("eligibleStock").asInt());
        assertEquals(1050000,combined.path("receivablesAfterMargin").asInt());
    }
}
