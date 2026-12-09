package com.los.documentMaster;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class DocumentProductMappingTest {
    private final ObjectMapper mapper=new ObjectMapper();
    @Test void multipleProductCodesRestrictTheRequirementToAnySelectedProduct() throws Exception {
        var policy=mapper.readTree("{\"policyVersion\":2,\"productCodes\":[\"CC001\",\"CC002\"]}");
        assertTrue(DocumentProductMapping.matches(policy,mapper.readTree("{\"productCode\":\"cc001\"}")));
        assertTrue(DocumentProductMapping.matches(policy,mapper.readTree("{\"productCode\":\"CC002\"}")));
        assertFalse(DocumentProductMapping.matches(policy,mapper.readTree("{\"productCode\":\"CC003\"}")));
        assertTrue(DocumentProductMapping.matches(mapper.readTree("{\"policyVersion\":2,\"productCodes\":[]}"),mapper.readTree("{\"productCode\":\"CC003\"}")));
    }
    @Test void productAndSecurityConditionsMustBothMatch() throws Exception {
        var policy=mapper.readTree("""
          {"policyVersion":2,"loanCategory":"Retail Loans","productCode":"HOME001",
           "security":"Secured","collateralType":"Property"}
          """);
        var product=mapper.readTree("""
          {"categoryGroup":"Retail Loans","productCode":"HOME001","secured":"YES","collateralType":"Property"}
          """);
        assertTrue(DocumentProductMapping.matches(policy,product));
        ((com.fasterxml.jackson.databind.node.ObjectNode)product).put("productCode","OTHER");
        assertFalse(DocumentProductMapping.matches(policy,product));
        ((com.fasterxml.jackson.databind.node.ObjectNode)product).put("productCode","HOME001").put("secured","NO");
        assertFalse(DocumentProductMapping.matches(policy,product));
    }
    @Test void legacyRecordsRemainApplicable() throws Exception {
        assertTrue(DocumentProductMapping.matches(mapper.readTree("{}"),mapper.readTree("{}")));
    }
    @Test void organisationRestrictionMatchesTheCustomerConstitution() throws Exception {
        var policy=mapper.readTree("{\"policyVersion\":2,\"organisationTypes\":[\"Partnership\"]}");
        assertTrue(DocumentProductMapping.matchesOrganisation(policy,"Organisation","Partnership"));
        assertFalse(DocumentProductMapping.matchesOrganisation(policy,"Organisation","Private Limited"));
        assertTrue(DocumentProductMapping.matchesOrganisation(policy,"Individual",""));
    }
}
