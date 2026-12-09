package com.los.documentMaster;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import java.time.LocalDate;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DocumentAgriculturalLoanTypesTest {
    @Test
    void agriculturalTypesMatchOnlyTheirLoanAndProduct() {
        var mapper = new ObjectMapper();
        for (String type : new String[]{"AGRICULTURAL_GOLD_LOAN", "ALLIED_AGRICULTURE_LOANS"}) {
            var policy = mapper.createObjectNode();
            policy.put("status", "ACTIVE").put("customerType", "Both").put("policyVersion", 2)
                  .put("loanCategory", "AGRICULTURAL_LOANS").put("productCode", "AG01");
            policy.putArray("workflowStages").add("Loan Application");
            policy.putArray("loanProducts").add(type);
            var product = mapper.createObjectNode().put("categoryGroup", "AGRICULTURAL_LOANS").put("productCode", "AG01");
            assertTrue(DocumentMasterService.applies(policy, "Individual", "P1", "AG01", type, LocalDate.now()));
            assertTrue(DocumentProductMapping.matches(policy, product));
            assertFalse(DocumentMasterService.applies(policy, "Individual", "P1", "AG01", "HOME_LOAN", LocalDate.now()));
            assertFalse(DocumentProductMapping.matches(policy, product.deepCopy().put("productCode", "OTHER")));
        }
    }
}
