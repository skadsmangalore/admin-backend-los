package com.los.documentMaster;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.Test;
import java.time.LocalDate;
import static org.junit.jupiter.api.Assertions.*;

class CustomerDocumentRequirementTest {
    private final ObjectMapper mapper=new ObjectMapper();
    @Test void customerOnboardingRequiresTheCorrectStageCustomerTypeAndOrganisation() throws Exception {
        ObjectNode record=(ObjectNode)mapper.readTree("""
          {"status":"ACTIVE","policyVersion":2,"customerType":"Both","workflowStages":["Customer Onboarding"],
           "applicantRoles":["Primary Applicant"],"organisationTypes":["Partnership"]}
          """);
        var date=LocalDate.of(2026,11,25);
        assertTrue(DocumentMasterService.appliesToCustomer(record,"Individual",null,date));
        assertTrue(DocumentMasterService.appliesToCustomer(record,"Organisation","Partnership",date));
        assertFalse(DocumentMasterService.appliesToCustomer(record,"Organisation","Private Limited",date));
        record.putArray("applicantRoles").add("Guarantor");
        assertFalse(DocumentMasterService.appliesToCustomer(record,"Individual",null,date));
        record.putArray("applicantRoles").add("Primary Applicant");
        record.putArray("workflowStages").add("Loan Application");
        assertFalse(DocumentMasterService.appliesToCustomer(record,"Individual",null,date));
    }
    @Test void inactiveAndExpiredRequirementsDoNotAppear() throws Exception {
        ObjectNode record=(ObjectNode)mapper.readTree("""
          {"status":"INACTIVE","customerType":"Both","workflowStages":["Customer Onboarding"]}
          """);
        var date=LocalDate.of(2026,11,25);
        assertFalse(DocumentMasterService.appliesToCustomer(record,"Individual",null,date));
        record.put("status","ACTIVE").put("effectiveTo","2026-11-24");
        assertFalse(DocumentMasterService.appliesToCustomer(record,"Individual",null,date));
    }
}
