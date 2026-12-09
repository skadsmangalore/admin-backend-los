package com.los.documentMaster;
import com.fasterxml.jackson.databind.JsonNode;
final class DocumentProductMapping {
    static boolean matchesOrganisation(JsonNode policy,String customerType,String constitution) {
        JsonNode types=policy.path("organisationTypes");
        if(policy.path("policyVersion").asInt()!=2 || !"Organisation".equalsIgnoreCase(customerType) || !types.isArray() || types.isEmpty())return true;
        for(JsonNode type:types)if(type.asText().trim().equalsIgnoreCase(constitution==null?"":constitution.trim()))return true;
        return false;
    }
    static boolean matches(JsonNode policy,JsonNode product) {
        if(policy.path("policyVersion").asInt()!=2)return true;
        if(!sameOrUnspecified(policy,"loanCategory",product,"categoryGroup")
            || !matchesProductCodes(policy,product)
            || !sameOrUnspecified(policy,"collateralType",product,"collateralType"))return false;
        String security=policy.path("security").asText("").trim();
        if(security.isEmpty())return true;
        String secured=product.path("secured").asText("").trim();
        return (security.equalsIgnoreCase("Secured") && secured.equalsIgnoreCase("YES"))
            || (security.equalsIgnoreCase("Unsecured") && secured.equalsIgnoreCase("NO"));
    }
    private static boolean matchesProductCodes(JsonNode policy,JsonNode product) {
        JsonNode codes=policy.path("productCodes");
        if(codes.isMissingNode())return sameOrUnspecified(policy,"productCode",product,"productCode");
        if(!codes.isArray())return false;
        if(codes.isEmpty())return true;
        String actual=product.path("productCode").asText("").trim();
        for(JsonNode code:codes)if(code.isTextual() && !actual.isEmpty() && actual.equalsIgnoreCase(code.asText().trim()))return true;
        return false;
    }
    private static boolean sameOrUnspecified(JsonNode policy,String field,JsonNode product,String productField) {
        String expected=policy.path(field).asText("").trim();
        return expected.isEmpty() || expected.equalsIgnoreCase(product.path(productField).asText("").trim());
    }
}
