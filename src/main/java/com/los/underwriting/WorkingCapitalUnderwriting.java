package com.los.underwriting;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.math.BigDecimal;

/** Indicative arithmetic on the saved application; this is not an eligibility or approval decision. */
final class WorkingCapitalUnderwriting {
    private WorkingCapitalUnderwriting() {}

    static ObjectNode calculate(ObjectMapper mapper, JsonNode application, BigDecimal requested) {
        JsonNode loan=application.path("loanDetails"), product=application.path("productSnapshot");
        String loanType=loan.path("loanType").asText("").trim();
        String category=product.path("category").asText("").trim();
        if (!"WORKING_CAPITAL_LOAN".equalsIgnoreCase(loanType) && !"WORKING_CAPITAL_LOAN".equalsIgnoreCase(category)) return null;
        JsonNode fields=loan.path("productSpecificDetails").path("fields");
        BigDecimal total=AiUnderwritingPolicy.number(fields.path("workingCapitalTotalReceivables"));
        BigDecimal eligible=AiUnderwritingPolicy.number(fields.path("workingCapitalReceivables"));
        BigDecimal age=AiUnderwritingPolicy.number(fields.path("workingCapitalReceivablesPeriodDays"));
        BigDecimal maxAge=AiUnderwritingPolicy.number(product.path("wcEligibleReceivablesPeriodDays"));
        BigDecimal margin=AiUnderwritingPolicy.number(product.path("wcBookDebtMarginPercent"));
        BigDecimal stockValue=AiUnderwritingPolicy.number(fields.path("workingCapitalStockValue"));
        BigDecimal stockMargin=AiUnderwritingPolicy.number(product.path("wcStockMarginPercent"));
        String method=product.path("drawingPowerCalcMethod").asText("").trim();
        boolean usesStock="Stock Margin".equalsIgnoreCase(method)||"Stock and Book Debt Margin".equalsIgnoreCase(method);
        boolean usesReceivables="Book Debt Margin".equalsIgnoreCase(method)||"Stock and Book Debt Margin".equalsIgnoreCase(method);
        ObjectNode out=mapper.createObjectNode();
        AiUnderwritingPolicy.put(out,"totalReceivables",total);
        AiUnderwritingPolicy.put(out,"eligibleReceivables",eligible);
        AiUnderwritingPolicy.put(out,"receivablesAgeDays",age);
        AiUnderwritingPolicy.put(out,"maximumReceivablesAgeDays",maxAge);
        AiUnderwritingPolicy.put(out,"marginPercent",margin);
        AiUnderwritingPolicy.put(out,"requestedAmount",requested != null && requested.signum() >= 0 ? requested : null);
        AiUnderwritingPolicy.put(out,"stockValue",stockValue);
        AiUnderwritingPolicy.put(out,"stockMarginPercent",stockMargin);
        out.put("usesStock",usesStock).put("usesReceivables",usesReceivables);
        boolean supported="WORKING_CAPITAL_LOAN".equalsIgnoreCase(category)
                && (loanType.isEmpty() || "WORKING_CAPITAL_LOAN".equalsIgnoreCase(loanType))
                && "YES".equalsIgnoreCase(product.path("drawingPowerApplicable").asText("").trim())
                && (usesStock || usesReceivables);
        boolean valid=(!usesStock || (stockValue!=null && stockMargin!=null && stockMargin.compareTo(BigDecimal.valueOf(100))<=0))
                && (!usesReceivables || (eligible!=null && margin!=null && margin.compareTo(BigDecimal.valueOf(100))<=0 && age!=null && maxAge!=null
                && !invalidOptional(fields.path("workingCapitalTotalReceivables"),total)
                && !invalidOptional(fields.path("workingCapitalReceivablesPeriodDays"),age)
                && !invalidOptional(product.path("wcEligibleReceivablesPeriodDays"),maxAge)
                && (total==null || eligible.compareTo(total)<=0)
                && (age==null || (age.stripTrailingZeros().scale()<=0 && (maxAge==null || age.compareTo(maxAge)<=0)))
                && (maxAge==null || maxAge.stripTrailingZeros().scale()<=0)));
        out.put("status",supported && valid ? "AVAILABLE" : "UNAVAILABLE");
        out.put("source","SAVED_APPLICATION_PRODUCT_SNAPSHOT");
        out.put("verified",false);
        if (!supported || !valid) {
            out.put("reason", supported ? "MISSING_OR_INVALID_RECEIVABLES_OR_PRODUCT_TERMS" : "UNSUPPORTED_OR_UNAVAILABLE_PRODUCT_TERMS");
            out.putNull("drawingPower").putNull("excessAmount").putNull("exceedsDrawingPower").putNull("eligibleStock").putNull("receivablesAfterMargin");
            return out;
        }
        BigDecimal drawing=BigDecimal.ZERO;
        if (usesStock) {
            BigDecimal stock=stockValue.multiply(BigDecimal.valueOf(100).subtract(stockMargin)).movePointLeft(2);
            out.put("eligibleStock",stock);
            drawing=drawing.add(stock);
        } else out.putNull("eligibleStock");
        if (usesReceivables) {
            BigDecimal debt=eligible.multiply(BigDecimal.valueOf(100).subtract(margin)).movePointLeft(2);
            out.put("receivablesAfterMargin",debt);
            drawing=drawing.add(debt);
        } else out.putNull("receivablesAfterMargin");
        out.put("drawingPower",drawing);
        if (requested==null || requested.signum()<0) out.putNull("excessAmount").putNull("exceedsDrawingPower");
        else {
            out.put("excessAmount",requested.subtract(drawing).max(BigDecimal.ZERO));
            out.put("exceedsDrawingPower",requested.compareTo(drawing)>0);
        }
        return out;
    }

    private static boolean invalidOptional(JsonNode raw, BigDecimal parsed) {
        return !raw.isMissingNode() && !raw.isNull() && !raw.asText("").isBlank() && parsed==null;
    }
}
