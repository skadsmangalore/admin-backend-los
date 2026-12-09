package com.los.loanApplication;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.Test;
import java.math.BigDecimal;
import static org.junit.jupiter.api.Assertions.*;

class OdEligibleAmountTest {
    private final ObjectMapper mapper=new ObjectMapper();
    private ObjectNode product() {
        return mapper.createObjectNode().put("category","OD").put("odFacility","OD against Stock")
            .put("odDrawingPowerApplicable","YES").put("odDrawingPowerBasis","Stock")
            .put("odMarginPercent",10).put("odSanctionedLimit",1000000).put("maximumAmount",1000000).put("ltvPercent",80);
    }
    private ObjectNode application() {
        ObjectNode app=mapper.createObjectNode();
        app.putObject("collateral").put("propertyValue",600000);
        app.putObject("loanDetails").putObject("productSpecificDetails").putObject("fields").put("odCurrentStockValue",400000);
        return app;
    }
    private BigDecimal limit(ObjectNode app,ObjectNode product) { return LoanApplicationFinancials.productLimitedAmount(app,product,BigDecimal.ONE); }
    @Test void odStockUsesDrawingPowerAndOtherLimits() {
        var app=application(); var product=product();
        assertEquals(360000,limit(app,product).intValueExact());
        product.put("maximumAmount",300000); assertEquals(300000,limit(app,product).intValueExact());
        product.put("maximumAmount",1000000).put("odSanctionedLimit",320000); assertEquals(320000,limit(app,product).intValueExact());
        product.put("odSanctionedLimit",1000000); app.with("collateral").put("propertyValue",300000); assertEquals(240000,limit(app,product).intValueExact());
        product.put("ltvPercent","18.4"); app.with("collateral").put("propertyValue",375); assertEquals(69,limit(app,product).intValueExact());
        product.put("ltvPercent",80);
        app.with("collateral").put("propertyValue",600000); product.put("odMarginPercent","66.4");
        app.with("loanDetails").with("productSpecificDetails").with("fields").put("odCurrentStockValue",125);
        assertEquals(42,limit(app,product).intValueExact());
        app.with("loanDetails").with("productSpecificDetails").with("fields").remove("odCurrentStockValue"); assertNull(limit(app,product));
    }
    @Test void odFdUsesTheSelectedIllustrativeBasisAndNeverGuessesUnknownBases() {
        var app=application(); var product=product().put("odFacility","OD against FD").put("odDrawingPowerBasis","FD Lien Value");
        app.with("collateral").put("propertyValue",1000000);
        var fields=app.with("loanDetails").with("productSpecificDetails").with("fields");
        fields.put("odFdValue",500000).put("odFdLienAmount",400000);
        assertEquals(360000,limit(app,product).intValueExact());
        product.put("odDrawingPowerBasis","FD Value"); assertEquals(450000,limit(app,product).intValueExact());
        fields.put("odFdLienAmount",500001); assertNull(limit(app,product));
        fields.remove("odFdLienAmount"); product.put("odDrawingPowerBasis","FD Lien Value"); assertNull(limit(app,product));
        product.put("odDrawingPowerBasis","Bank Assessment"); assertNull(limit(app,product));
    }
}
