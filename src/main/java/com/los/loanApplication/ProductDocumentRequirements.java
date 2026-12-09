package com.los.loanApplication;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.util.*;
import java.util.regex.Pattern;

/** Applies explicit document requirements from Product Master without removing Document Master rules. */
final class ProductDocumentRequirements {
    private record Rule(String name, Pattern pattern, List<String> flags, Set<String> categories) {}
    private static Rule rule(String name, String pattern, List<String> flags, String... categories) {
        return new Rule(name, Pattern.compile(pattern,Pattern.CASE_INSENSITIVE),flags,Set.of(categories));
    }
    private static final List<Rule> RULES=List.of(
        rule("ITR","\\bitr\\b|income.?tax|tax return",List.of("itrRequired")),
        rule("Financial Statement","financial statement|balance sheet|profit.?and.?loss",List.of("financialStatementRequired")),
        rule("Bank Statement","bank statement",List.of("bankStatementRequired")),
        rule("Udyam Registration","udyam|msme registration",List.of("udyamRegistrationRequired")),
        rule("GST Registration","gst|tax registration",List.of("gstTaxRegistrationRequired")),
        rule("Guarantor Document","guarantor|guarantee",List.of("guarantorDocumentsRequired")),
        rule("Stock Statement","stock statement|inventory statement|receivables statement",List.of("odStockStatementRequired","ccStockStatementRequired")),
        rule("Stock Audit Report","stock audit",List.of("stockAuditRequired")),
        rule("Tractor Invoice","tractor.*(invoice|bill)|invoice.*tractor|^invoice$|^purchase bill$",List.of("tractorInvoiceRequired"),"TRACTOR_LOAN"),
        rule("Farm Equipment Invoice","(equipment|machinery).*(invoice|bill)|invoice.*(equipment|machinery)|^invoice$|^purchase bill$",List.of("farmEquipmentInvoiceRequired"),"FARM_EQUIPMENT_LOAN"),
        rule("Project Report","project report",List.of("alliedProjectReportRequired"),"ALLIED_AGRICULTURE_LOANS"),
        rule("Encumbrance Certificate","encumbrance.*certificate|^encumbrance$",List.of("lapEncumbranceCertificateRequired"),"LAP"),
        rule("Property Document","property.*(document|deed)|title deed|sale deed",List.of("lapPropertyDocumentRequired"),"LAP"),
        rule("Tax Paid Receipt","(tax.*(paid|payment).*(receipt|proof))|(property tax.*receipt)",List.of("lapTaxPaidReceiptRequired"),"LAP")
    );
    private static boolean active(Rule rule,JsonNode product) {
        String category=product.path("category").asText("").trim().toUpperCase(Locale.ROOT);
        if(!rule.categories().isEmpty() && !rule.categories().contains(category))return false;
        if(rule.flags().stream().anyMatch(flag->"YES".equalsIgnoreCase(product.path(flag).asText("").trim())))return true;
        if(!rule.name().equals("Stock Statement") || !category.equals("WORKING_CAPITAL_LOAN"))return false;
        String frequency=product.path("stockStatementFrequency").asText("").trim();
        return !frequency.isEmpty() && !Set.of("N/A","NOT APPLICABLE","NONE","NO").contains(frequency.toUpperCase(Locale.ROOT));
    }
    static boolean matches(String requirement,String name) {
        return name!=null && RULES.stream().anyMatch(rule->rule.name().equals(requirement) && rule.pattern().matcher(name.trim()).find());
    }
    private record Match(int record,String name,String sortKey) {}
    static List<ObjectNode> apply(List<ObjectNode> input,JsonNode product,ObjectMapper mapper) {
        List<ObjectNode> result=new ArrayList<>();
        for(ObjectNode record:input) {
            ObjectNode copy=record.deepCopy();
            var disabled=RULES.stream().filter(rule->rule.categories().contains("LAP") && "LAP".equalsIgnoreCase(product.path("category").asText("").trim())
                && rule.flags().stream().anyMatch(flag->"NO".equalsIgnoreCase(product.path(flag).asText("").trim()))).toList();
            if(copy.path("documentTypeAssignments") instanceof com.fasterxml.jackson.databind.node.ArrayNode assignments && !assignments.isEmpty()) {
                for(int i=assignments.size()-1;i>=0;i--) {
                    if(assignments.get(i).path("documentNames") instanceof com.fasterxml.jackson.databind.node.ArrayNode names) {
                        for(int j=names.size()-1;j>=0;j--) {
                            String name=names.get(j).asText("");
                            if(disabled.stream().anyMatch(rule->rule.pattern().matcher(name).find()))names.remove(j);
                        }
                        if(names.isEmpty())assignments.remove(i);
                    }
                }
                if(assignments.isEmpty())continue;
            } else if(disabled.stream().anyMatch(rule->rule.pattern().matcher(copy.path("documentName").asText("")).find()))continue;
            result.add(copy);
        }
        for(Rule rule:RULES) {
            if(!active(rule,product))continue;
            List<Match> matches=new ArrayList<>();
            for(int index=0;index<result.size();index++) {
                ObjectNode record=result.get(index);
                String id=record.path("id").asText("");
                JsonNode assignments=record.path("documentTypeAssignments");
                if(assignments.isArray() && !assignments.isEmpty()) {
                    for(JsonNode assignment:assignments)for(JsonNode value:assignment.path("documentNames")) {
                        String name=value.asText(), type=assignment.path("documentType").asText("Other");
                        if(rule.pattern().matcher(name).find())matches.add(new Match(index,name,id+'\0'+type+'\0'+name));
                    }
                } else {
                    String name=record.path("documentName").asText(), type=record.path("documentType").asText("Other");
                    if(rule.pattern().matcher(name).find())matches.add(new Match(index,name,id+'\0'+type+'\0'+name));
                }
            }
            if(!matches.isEmpty()) {
                Match chosen=matches.stream().min(Comparator.comparing(Match::sortKey)).orElseThrow();
                ObjectNode record=result.get(chosen.record());
                ObjectNode names=record.path("productMandatoryNames") instanceof ObjectNode object?object:record.putObject("productMandatoryNames");
                names.put(chosen.name(),rule.name());
            } else {
                ObjectNode record=mapper.createObjectNode();
                record.put("id","").put("documentName",rule.name()).put("documentType","Other").put("mandatory",true)
                    .put("productRequirement",rule.name()).put("multipleFilesAllowed",rule.name().equals("Guarantor Document")).put("maxFileSizeMb",10);
                record.putArray("allowedFileTypes").add("PDF").add("JPG").add("JPEG").add("PNG").add("WEBP");
                result.add(record);
            }
        }
        return result;
    }
}
