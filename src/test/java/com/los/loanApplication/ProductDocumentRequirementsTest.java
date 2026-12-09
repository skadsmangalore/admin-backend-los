package com.los.loanApplication;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class ProductDocumentRequirementsTest {
    private final ObjectMapper mapper=new ObjectMapper();

    @Test void lapDocumentsFollowProductFlags() {
        var product=mapper.createObjectNode().put("category","LAP").put("lapEncumbranceCertificateRequired","YES").put("lapPropertyDocumentRequired","YES").put("lapTaxPaidReceiptRequired","YES");
        var result=ProductDocumentRequirements.apply(List.of(),product,mapper);
        assertEquals(List.of("Encumbrance Certificate","Property Document","Tax Paid Receipt"),result.stream().map(item->item.path("documentName").asText()).toList());
        assertTrue(result.stream().allMatch(item->item.path("mandatory").asBoolean()));
        product.put("lapPropertyDocumentRequired","NO").put("lapTaxPaidReceiptRequired","NO");
        assertEquals(List.of("Encumbrance Certificate"),ProductDocumentRequirements.apply(List.of(),product,mapper).stream().map(item->item.path("documentName").asText()).toList());
        var master=mapper.createObjectNode().put("id","DM-LAP").put("mandatory",true);
        var names=master.putArray("documentTypeAssignments").addObject().put("documentType","Property").putArray("documentNames");
        names.add("Property Document").add("Other Proof");
        var filtered=ProductDocumentRequirements.apply(List.of(master),product,mapper);
        assertEquals("Other Proof",filtered.get(0).path("documentTypeAssignments").get(0).path("documentNames").get(0).asText());
        assertEquals(1,filtered.get(0).path("documentTypeAssignments").get(0).path("documentNames").size());
        assertEquals(2,master.path("documentTypeAssignments").get(0).path("documentNames").size());
        assertTrue(ProductDocumentRequirements.apply(List.of(),mapper.createObjectNode().put("category","LAP"),mapper).isEmpty());
        assertTrue(ProductDocumentRequirements.apply(List.of(),mapper.createObjectNode().put("category","HOME_LOAN"),mapper).isEmpty());
    }

    @Test void documentFlagsCreateOnlyRelevantMandatoryRequirements() {
        for(String[] rule:new String[][]{
            {"BUSINESS_LOAN","itrRequired","ITR"}, {"BUSINESS_LOAN","bankStatementRequired","Bank Statement"},
            {"BUSINESS_LOAN","financialStatementRequired","Financial Statement"}, {"MSME_LOAN","udyamRegistrationRequired","Udyam Registration"},
            {"MSME_LOAN","gstTaxRegistrationRequired","GST Registration"}, {"HOME_LOAN","guarantorDocumentsRequired","Guarantor Document"},
            {"OD","odStockStatementRequired","Stock Statement"}, {"CC","ccStockStatementRequired","Stock Statement"},
            {"WORKING_CAPITAL_LOAN","stockAuditRequired","Stock Audit Report"}, {"TRACTOR_LOAN","tractorInvoiceRequired","Tractor Invoice"},
            {"FARM_EQUIPMENT_LOAN","farmEquipmentInvoiceRequired","Farm Equipment Invoice"},
            {"ALLIED_AGRICULTURE_LOANS","alliedProjectReportRequired","Project Report"}}) {
            var product=mapper.createObjectNode().put("category",rule[0]).put(rule[1],"YES");
            var result=ProductDocumentRequirements.apply(List.of(),product,mapper);
            assertEquals(1,result.size(),rule[0]);
            assertEquals(rule[2],result.get(0).path("documentName").asText(),rule[0]);
            assertTrue(result.get(0).path("mandatory").asBoolean(),rule[0]);
            assertEquals(rule[2].equals("Guarantor Document"),result.get(0).path("multipleFilesAllowed").asBoolean(),rule[0]);
            product.put(rule[1],"NO");
            assertTrue(ProductDocumentRequirements.apply(List.of(),product,mapper).isEmpty(),rule[0]);
        }
    }

    @Test void masterRequirementsArePreservedAndOnlyTheMatchedNameBecomesMandatory() throws Exception {
        var master=(ObjectNode)mapper.readTree("""
            {"id":"DM-1","mandatory":false,"multipleFilesAllowed":false,"maxFileSizeMb":2,
             "allowedFileTypes":["PDF"],"documentTypeAssignments":[{"documentType":"Income Proof","documentNames":["Bank Statement","Optional Salary Slip"]}]}
            """);
        var product=mapper.createObjectNode().put("category","BUSINESS_LOAN").put("bankStatementRequired","YES");
        var result=ProductDocumentRequirements.apply(List.of(master),product,mapper);
        assertEquals(1,result.size());
        assertEquals("Bank Statement",result.get(0).path("productMandatoryNames").path("Bank Statement").asText());
        assertTrue(result.get(0).path("productMandatoryNames").path("Optional Salary Slip").isMissingNode());
        assertEquals(2,result.get(0).path("maxFileSizeMb").asInt());
        assertTrue(master.path("productMandatoryNames").isMissingNode());
        product.put("bankStatementRequired","NO");
        assertEquals(List.of(master),ProductDocumentRequirements.apply(List.of(master),product,mapper));
    }

    @Test void previouslyUploadedAliasesStillMatchTheProductRequirement() {
        assertTrue(ProductDocumentRequirements.matches("ITR","Income Tax Return"));
        assertTrue(ProductDocumentRequirements.matches("Tractor Invoice","Purchase Bill"));
        assertTrue(ProductDocumentRequirements.matches("Farm Equipment Invoice","Purchase Bill"));
        assertFalse(ProductDocumentRequirements.matches("Stock Statement","Stock Audit Report"));
    }
}
