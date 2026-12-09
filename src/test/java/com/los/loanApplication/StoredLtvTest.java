package com.los.loanApplication;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import java.math.BigDecimal;
import static org.junit.jupiter.api.Assertions.*;

class StoredLtvTest {
    @Test void storesAndClearsTheLtvFromTheConfiguredAsset() {
        var mapper = new ObjectMapper();
        var application = mapper.createObjectNode();
        application.putObject("loanDetails").putObject("productSpecificDetails").putObject("fields").put("homePropertyValue",4800000);
        var product = mapper.createObjectNode().put("category","HOME_LOAN").put("ltvPercent",80);
        LoanApplicationFinancials.storeLtv(application,product,new BigDecimal("900000"));
        assertEquals("18.8%",application.path("collateral").path("ltv").asText());
        application.path("loanDetails").path("productSpecificDetails").withObject("fields").put("homePropertyValue",0);
        LoanApplicationFinancials.storeLtv(application,product,new BigDecimal("900000"));
        assertTrue(application.path("collateral").path("ltv").isNull());
    }
}
