package com.los.loanApplication;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class MsmeDocumentRequirementsTest {
    private final ObjectMapper mapper=new ObjectMapper();

    @Test void productFlagsControlFiveDocumentsWithoutDuplicateMasterEntries() throws Exception {
        var product=(ObjectNode)mapper.readTree("""
          {"category":"MSME_LOAN","itrRequired":"YES","financialStatementRequired":"YES",
           "bankStatementRequired":"NO","udyamRegistrationRequired":"YES","gstTaxRegistrationRequired":"NO"}
          """);
        var master=(ObjectNode)mapper.readTree("""
          {"id":"DM-1","documentTypeAssignments":[{"documentType":"Other","documentNames":["financial statement","PAN Card"]}],"mandatory":true}
          """);
        var result=ProductDocumentRequirements.apply(List.of(master),product,mapper);
        assertEquals(3,result.size());
        assertEquals("Financial Statement",result.get(0).path("productMandatoryNames").path("financial statement").asText());
        assertEquals(List.of("ITR","Udyam Registration"),result.subList(1,3).stream().map(n->n.path("documentName").asText()).toList());
        assertTrue(ProductDocumentRequirements.matches("Financial Statement","financial statement"));
        assertEquals("financial statement",master.path("documentTypeAssignments").get(0).path("documentNames").get(0).asText());
    }

    @Test void otherLoanTypesAlsoApplyProductFlags() throws Exception {
        var product=(ObjectNode)mapper.readTree("{\"category\":\"BUSINESS_LOAN\",\"itrRequired\":\"YES\"}");
        var master=mapper.createObjectNode().put("documentName","ITR");
        var result=ProductDocumentRequirements.apply(List.of(master),product,mapper);
        assertEquals(1,result.size());
        assertEquals("ITR",result.get(0).path("productMandatoryNames").path("ITR").asText());
    }

    @Test void allFiveFlagsAndUnconfiguredLegacyProducts() throws Exception {
        var product=(ObjectNode)mapper.readTree("{\"category\":\"MSME_LOAN\"}");
        var master=mapper.createObjectNode().put("documentName","Bank Statement");
        assertEquals(List.of(master),ProductDocumentRequirements.apply(List.of(master),product,mapper));
        for(String field:List.of("itrRequired","financialStatementRequired","bankStatementRequired","udyamRegistrationRequired","gstTaxRegistrationRequired"))product.put(field,"YES");
        assertEquals(5,ProductDocumentRequirements.apply(List.of(master),product,mapper).size());
        for(String field:List.of("itrRequired","financialStatementRequired","bankStatementRequired","udyamRegistrationRequired","gstTaxRegistrationRequired"))product.put(field,"NO");
        assertEquals(List.of(master),ProductDocumentRequirements.apply(List.of(master),product,mapper));
    }
}
