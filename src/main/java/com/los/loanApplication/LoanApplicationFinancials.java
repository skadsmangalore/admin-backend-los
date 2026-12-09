package com.los.loanApplication;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;

import static com.los.origination.JsonFields.number;

/** Recomputes indicative figures from submitted facts and current Product Master terms. */
public final class LoanApplicationFinancials {
    private LoanApplicationFinancials() {}

    static void apply(ObjectNode application, ObjectNode loan, JsonNode product,
                      BigDecimal amount, BigDecimal tenure, boolean submitting) {
        if (product != null) {
            String configuredMethod = product.path("calculationMethod").asText("").trim();
            String enteredMethod = loan.path("calculationMethod").asText("").trim();
            boolean flatInvolved = configuredMethod.toLowerCase(java.util.Locale.ROOT).contains("flat")
                || enteredMethod.toLowerCase(java.util.Locale.ROOT).contains("flat");
            if (flatInvolved && !configuredMethod.isEmpty()) {
                if (!enteredMethod.isEmpty() && !configuredMethod.equalsIgnoreCase(enteredMethod))
                    throw new IllegalArgumentException("Calculation method does not match the selected loan product");
                loan.put("calculationMethod", configuredMethod);
            }
        }
        BigDecimal submittedRate=number(loan,"interestRate",false);
        BigDecimal configuredRate=productRate(product,amount,application);
        boolean fdQuote=product!=null && "OD".equalsIgnoreCase(product.path("category").asText(""))
            && "OD against FD".equalsIgnoreCase(product.path("odFacility").asText("").trim())
            && product.path("interestApplicable").asBoolean(false);
        if(fdQuote && configuredRate==null) {
            // Never reuse a browser's stale rate when the FD quote cannot be calculated.
            loan.putNull("interestRate");
            submittedRate=null;
        }
        if(submitting && product!=null && product.path("interestApplicable").asBoolean(false)
            && configuredRate==null)
            throw new IllegalArgumentException("No configured interest rate covers the requested loan amount");
        if(configuredRate!=null) {
            if(submittedRate!=null && submittedRate.compareTo(configuredRate)!=0)
                throw new IllegalArgumentException("Interest rate does not match the selected loan product");
            loan.put("interestRate",configuredRate);
        }
        BigDecimal rate=configuredRate==null?submittedRate:configuredRate;
        ObjectNode eligibility=application.with("eligibility");
        boolean cashCredit=product!=null && "CC".equalsIgnoreCase(product.path("category").asText(""));
        if(cashCredit) {
            BigDecimal indicative=productLimitedAmount(application,product,amount);
            if(indicative==null)eligibility.putNull("eligibleLoanAmount");
            else eligibility.put("eligibleLoanAmount",indicative);
        }
        if(product!=null && "NO".equalsIgnoreCase(product.path("foirRequired").asText(""))) {
            BigDecimal eligible=productLimitedAmount(application,product,amount);
            if(eligible==null)eligibility.putNull("eligibleLoanAmount");
            else eligibility.put("eligibleLoanAmount",eligible);
            eligibility.put("foir","0%");
        }
        if (emiNotApplicable(product)) {
            if (submitting && product != null && "YES".equalsIgnoreCase(product.path("foirRequired").asText("")))
                throw new IllegalArgumentException("Unable to calculate FOIR. Please verify the income, obligations and loan details.");
            applyNoEmiEstimate(loan, amount, tenure, rate, product,
                com.los.origination.JsonFields.date(application, "applicationDate"), submitting);
            if (product==null || !"NO".equalsIgnoreCase(product.path("foirRequired").asText(""))) {
                eligibility.put("foir", "");
                if(!cashCredit)eligibility.putNull("eligibleLoanAmount");
            }
            return;
        }
        if(amount==null || amount.signum()==0 || tenure==null || tenure.signum()==0 || rate==null) {
            if (submitting && product != null && "YES".equalsIgnoreCase(product.path("foirRequired").asText("")))
                throw new IllegalArgumentException("Unable to calculate FOIR. Please verify the income, obligations and loan details.");
            loan.putNull("estimatedEmi");loan.putNull("totalInterest");loan.putNull("totalPayable");
            if(product==null || !"NO".equalsIgnoreCase(product.path("foirRequired").asText(""))) {
                if(!cashCredit)eligibility.putNull("eligibleLoanAmount");eligibility.put("foir","");
            }
            return;
        }
        double principal=amount.doubleValue(),months=tenure.doubleValue(),annual=rate.doubleValue();
        double factor;
        if(annual==0)factor=1/months;
        else if(loan.path("calculationMethod").asText("").toLowerCase(java.util.Locale.ROOT).contains("flat")
            || loan.path("calculationMethod").asText("").toLowerCase(java.util.Locale.ROOT).contains("simple"))
            factor=(1+annual/100*months/12)/months;
        else {
            double monthly=annual/1200;
            factor=monthly/(1-Math.pow(1+monthly,-months));
        }
        if(!Double.isFinite(factor) || factor<=0)throw new IllegalArgumentException("Loan calculation terms are invalid");
        double emi=principal*factor,payable=emi*months;
        loan.put("estimatedEmi",whole(emi));
        loan.put("totalInterest",whole(Math.max(0,payable-principal)));
        loan.put("totalPayable",whole(payable));

        if(product==null || !"YES".equalsIgnoreCase(product.path("foirRequired").asText(""))) {
            if(product==null || !"NO".equalsIgnoreCase(product.path("foirRequired").asText(""))) {
                if(!cashCredit)eligibility.putNull("eligibleLoanAmount");eligibility.put("foir","");
            }
            return;
        }

        JsonNode income=application.path("incomeEmployment");
        double coIncome=0;
        for(JsonNode person:application.path("coApplicants"))
            if(person.path("incomeConsideredInEligibility").asBoolean(false))
                coIncome+=optional(number(person,"netMonthlyIncome",false));
        double net=Math.max(0,optional(number(income,"grossMonthlyIncome",false))
            -optional(number(income,"monthlyDeductions",false))
            +optional(number(income,"variableIncome",false))*0.5
            +optional(number(income,"otherIncome",false))+coIncome);
        double obligations=optional(number(income,"otherMonthlyObligations",false));
        if(submitting && net<=0)
            throw new IllegalArgumentException("Eligible monthly income must be greater than zero to calculate FOIR");
        BigDecimal eligible=productLimitedAmount(application,product,amount);
        if(eligible==null)eligibility.putNull("eligibleLoanAmount");
        else eligibility.put("eligibleLoanAmount",eligible);
        BigDecimal foir=net>0?BigDecimal.valueOf((obligations+emi)/net*100)
            .setScale(1,RoundingMode.HALF_UP):null;
        if (submitting && foir != null && foir.compareTo(BigDecimal.valueOf(50)) > 0)
            throw new IllegalArgumentException("FOIR is " + foir.toPlainString() + "%, which exceeds the maximum permitted limit of 50%.");
        eligibility.put("foir",foir==null?"":foir.toPlainString()+"%");
    }

    static boolean emiNotApplicable(JsonNode product) {
        if(product==null) return false;
        String rule=product.path("emiStartRule").asText("").trim();
        return "Not Applicable (N/A)".equalsIgnoreCase(rule) || "N/A".equalsIgnoreCase(rule);
    }

    static void applyNoEmiEstimate(ObjectNode loan, BigDecimal amount, BigDecimal tenure, BigDecimal rate,
                                   JsonNode product, LocalDate applicationDate, boolean submitting) {
        loan.putNull("estimatedEmi");
        if(amount==null || amount.signum()<=0 || tenure==null || tenure.signum()<=0 || rate==null) {
            loan.putNull("totalInterest");
            loan.putNull("totalPayable");
            return;
        }
        String method = loan.path("calculationMethod").asText("").toLowerCase(java.util.Locale.ROOT);
        if (method.contains("daily outstanding")) {
            String basis = product == null ? "" : product.path("interestBasis").asText("");
            if (applicationDate == null || !java.util.Set.of("Actual/365", "Actual/366", "30/360").contains(basis)) {
                loan.putNull("totalInterest");
                loan.putNull("totalPayable");
                if (submitting) throw new IllegalArgumentException("Daily outstanding estimates require the application date and a supported interest basis in Loan Product Master");
                return;
            }
            BigDecimal interest = DailyOutstandingInterest.estimateConstantBalance(amount, rate, applicationDate,
                applicationDate.plusMonths(tenure.longValueExact()), basis);
            loan.put("totalInterest", interest);
            loan.put("totalPayable", amount.add(interest));
            return;
        }
        BigDecimal interest=amount.multiply(rate).multiply(tenure).divide(BigDecimal.valueOf(1200),12,RoundingMode.HALF_UP);
        loan.put("totalInterest",interest.setScale(0,RoundingMode.HALF_UP));
        loan.put("totalPayable",amount.add(interest).setScale(0,RoundingMode.HALF_UP));
    }

    private static String generalLtvAssetKey(String category) {
        return switch(category) {
            case "HOME_LOAN" -> "homePropertyValue";
            case "VEHICLE_LOAN" -> "vehicleInvoiceCost";
            case "GOLD_LOAN" -> "goldAppraisedValue";
            case "TRACTOR_LOAN" -> "tractorValuation";
            case "AGRICULTURAL_GOLD_LOAN" -> "agriGoldAppraisedValue";
            case "FARM_EQUIPMENT_LOAN" -> "farmEquipmentValuation";
            case "LAP" -> "lapPropertyValue";
            default -> null;
        };
    }

    private static String[] specificLtvRule(String category) {
        return switch(category) {
            case "VEHICLE_LOAN" -> new String[]{"vehicleMaxLtvPercent","vehicleInvoiceCost"};
            case "GOLD_LOAN" -> new String[]{"goldMaximumLtvPercent","goldAppraisedValue"};
            case "AGRICULTURAL_GOLD_LOAN" -> new String[]{"agriGoldLtvPercent","agriGoldAppraisedValue"};
            case "TRACTOR_LOAN" -> new String[]{"tractorMaxLtvPercent","tractorCost"};
            case "FARM_EQUIPMENT_LOAN" -> new String[]{"farmEquipmentMaxLtvPercent","farmEquipmentCost"};
            case "LAP" -> new String[]{"lapMaxLtvPercent","lapPropertyValue"};
            default -> null;
        };
    }

    private static BigDecimal generalLtvAsset(JsonNode application, String category) {
        String key=generalLtvAssetKey(category);
        BigDecimal value=key==null?null:optionalNumber(application.path("loanDetails").path("productSpecificDetails").path("fields"),key);
        return value==null?optionalNumber(application.path("collateral"),"propertyValue"):value;
    }

    /** Use the same saved asset value as the loan application's configured LTV calculation. */
    public static BigDecimal underwritingAssetValue(JsonNode application, JsonNode product) {
        String category=product.path("category").asText("").trim().toUpperCase(java.util.Locale.ROOT);
        BigDecimal general=optionalNumber(product,"ltvPercent");
        String[] rule=specificLtvRule(category);
        BigDecimal specific=rule==null?null:optionalNumber(product,rule[0]);
        if(general!=null)return generalLtvAsset(application,category);
        if(specific!=null)return optionalNumber(application.path("loanDetails").path("productSpecificDetails").path("fields"),rule[1]);
        return optionalNumber(application.path("collateral"),"propertyValue");
    }

    /** Store the one-decimal display ratio from server-validated application values. */
    static void storeLtv(ObjectNode application, JsonNode product, BigDecimal amount) {
        ObjectNode collateral = application.path("collateral") instanceof ObjectNode existing
            ? existing : application.putObject("collateral");
        if (product == null || amount == null || amount.signum() <= 0) {
            collateral.putNull("ltv");
            return;
        }
        String category = product.path("category").asText("").trim().toUpperCase(java.util.Locale.ROOT);
        BigDecimal general = optionalNumber(product,"ltvPercent");
        String[] rule = specificLtvRule(category);
        BigDecimal specific = rule == null ? null : optionalNumber(product,rule[0]);
        BigDecimal asset = general != null ? generalLtvAsset(application,category)
            : specific != null ? optionalNumber(application.path("loanDetails").path("productSpecificDetails").path("fields"),rule[1])
            : null;
        if (asset == null || asset.signum() <= 0) {
            collateral.putNull("ltv");
            return;
        }
        String ratio=amount.multiply(BigDecimal.valueOf(100)).divide(asset,1,RoundingMode.HALF_UP).toPlainString();
        collateral.put("ltv",ratio+"%");
    }

    static void validateLtv(JsonNode application, JsonNode product, BigDecimal amount) {
        validateLtv(application,product,amount,true);
    }

    static void validateLtv(JsonNode application, JsonNode product, BigDecimal amount, boolean requireComplete) {
        if(product==null)return;
        String category=product.path("category").asText("").trim().toUpperCase(java.util.Locale.ROOT);
        BigDecimal general=number(product,"ltvPercent",false);
        String[] rule=specificLtvRule(category);
        BigDecimal specific=rule==null?null:number(product,rule[0],false);
        if(requireComplete && (general!=null || specific!=null) && (amount==null || amount.signum()<=0))
            throw new IllegalArgumentException("A positive loan amount is required to check the product maximum LTV");
        if(general!=null)validateLtvLimit(amount,general,generalLtvAsset(application,category),"Product maximum LTV",requireComplete);
        if(specific!=null) {
            validateLtvLimit(amount,specific,
                number(application.path("loanDetails").path("productSpecificDetails").path("fields"),rule[1],false),"Product-specific maximum LTV",requireComplete);
        }
    }

    private static void validateLtvLimit(BigDecimal amount, BigDecimal limit, BigDecimal value, String label, boolean requireComplete) {
        if(limit.compareTo(BigDecimal.valueOf(100))>0)throw new IllegalArgumentException(label+" must be between 0 and 100%");
        if(value==null || value.signum()<=0) {
            if(requireComplete)throw new IllegalArgumentException("A positive collateral or asset value is required to check "+label);
            return;
        }
        if(amount==null || amount.signum()<=0)return;
        if(amount.multiply(BigDecimal.valueOf(100)).compareTo(value.multiply(limit))>0)
            throw new IllegalArgumentException("Requested loan exceeds "+label+" of "+limit.stripTrailingZeros().toPlainString()+"%; maximum loan is "+percentOf(value,limit).toPlainString());
    }

    static BigDecimal productLimitedAmount(JsonNode application,JsonNode product,BigDecimal amount) {
        if(product==null || !product.isObject())return null;
        BigDecimal eligible=optionalNumber(product,"maximumAmount");
        if(eligible==null || eligible.signum()<=0)return null;
        String category=product.path("category").asText("").trim().toUpperCase(java.util.Locale.ROOT);
        JsonNode fields=application.path("loanDetails").path("productSpecificDetails").path("fields");
        if("WORKING_CAPITAL_LOAN".equals(category) && "YES".equalsIgnoreCase(product.path("drawingPowerApplicable").asText()))return null;
        if("OD".equals(category)) {
            BigDecimal drawing=odIndicativeDrawingPower(product,fields);
            if(drawing==null)return null;
            eligible=eligible.min(drawing);
        }
        if("CC".equals(category)) {
            BigDecimal drawing=cashCreditIndicativeDrawingPower(product,fields);
            if(drawing==null)return null;
            eligible=eligible.min(drawing);
        }
        String sanctionedKey="OD".equals(category)?"odSanctionedLimit":"CC".equals(category)?"ccSanctionedLimit":null;
        if(sanctionedKey!=null) {
            if(invalidNumber(product,sanctionedKey))return null;
            BigDecimal sanctioned=optionalNumber(product,sanctionedKey);
            if(sanctioned!=null && sanctioned.signum()>0)eligible=eligible.min(sanctioned);
        }
        if("KCC".equalsIgnoreCase(product.path("category").asText(""))) {
            for(String key:java.util.List.of("kccInitialCreditLimit","kccMaxDrawingPower")) {
                if(invalidNumber(product,key))return null;
                BigDecimal limit=optionalNumber(product,key);
                if(limit!=null && limit.signum()>0)eligible=eligible.min(limit);
            }
        }
        if(invalidNumber(product,"ltvPercent"))return null;
        BigDecimal generalLtv=optionalNumber(product,"ltvPercent");
        if(generalLtv!=null) {
            BigDecimal value=generalLtvAsset(application,category);
            if(value==null || value.signum()<=0 || generalLtv.compareTo(BigDecimal.valueOf(100))>0)return null;
            eligible=eligible.min(percentOf(value,generalLtv));
        }
        String[] ltvRule=specificLtvRule(category);
        String[] specific= ltvRule!=null?ltvRule:switch(category) {
            case "EDUCATION_LOAN" -> new String[]{"maximumLoanToCostPercent","educationTotalCost"};
            case "TERM_LOAN" -> new String[]{"loanToCostRatioPercent","termLoanProjectCost"};
            case "BUSINESS_LOAN" -> new String[]{"maximumLoanToTurnoverRatioPercent","businessAnnualTurnover"};
            case "MSME_LOAN" -> new String[]{"maximumLoanToTurnoverRatioPercent","msmeAnnualTurnover"};
            case "CROP_LOAN" -> new String[]{"eligibleFinancePercent","cropCultivationCost"};
            case "SHORT_TERM_CROP_LOAN" -> new String[]{"eligibleFinancePercent","shortCropCultivationCost"};
            case "ALLIED_AGRICULTURE_LOANS" -> new String[]{"alliedEligibleFinancePercent","alliedTotalProjectCost"};
            default -> null;
        };
        if(specific!=null) {
            if(invalidNumber(product,specific[0]))return null;
            BigDecimal ratio=optionalNumber(product,specific[0]);
            if(ratio!=null) {
                if(ltvRule!=null && ratio.compareTo(BigDecimal.valueOf(100))>0)return null;
                BigDecimal value=optionalNumber(fields,specific[1]);
                if(value==null || value.signum()<=0)return null;
                eligible=eligible.min(percentOf(value,ratio));
            }
        }
        if("CROP_LOAN".equals(category) || "SHORT_TERM_CROP_LOAN".equals(category)) {
            if(invalidNumber(product,"scaleOfFinancePerAcre"))return null;
            BigDecimal scale=optionalNumber(product,"scaleOfFinancePerAcre");
            if(scale!=null && scale.signum()>0) {
                BigDecimal area=optionalNumber(fields,"agriLandAreaAcres");
                if(area==null || area.signum()<=0)return null;
                eligible=eligible.min(scale.multiply(area));
            }
        }
        if("GOLD_LOAN".equals(category)) {
            if(invalidNumber(product,"goldMarginPercent"))return null;
            BigDecimal margin=optionalNumber(product,"goldMarginPercent");
            if(margin!=null) {
                BigDecimal value=optionalNumber(fields,"goldAppraisedValue");
                if(value==null || value.signum()<=0 || margin.compareTo(BigDecimal.valueOf(100))>0)return null;
                eligible=eligible.min(percentOf(value,BigDecimal.valueOf(100).subtract(margin)));
            }
        }
        if("AGRICULTURAL_GOLD_LOAN".equals(category)) {
            if(invalidNumber(product,"agriGoldMaxLoanPerGram"))return null;
            BigDecimal perGram=optionalNumber(product,"agriGoldMaxLoanPerGram");
            if(perGram!=null && perGram.signum()>0) {
                BigDecimal weight=optionalNumber(fields,"agriGoldNetWeightGrams");
                if(weight==null) {
                    BigDecimal gross=optionalNumber(fields,"agriGoldGrossWeightGrams"),deduction=optionalNumber(fields,"agriGoldStoneDeductionGrams");
                    if(gross!=null)weight=gross.subtract(deduction==null?BigDecimal.ZERO:deduction);
                }
                if(weight==null || weight.signum()<=0)return null;
                eligible=eligible.min(weight.multiply(perGram));
            }
        }
        return eligible.max(BigDecimal.ZERO).setScale(0,RoundingMode.DOWN);
    }

    /** An indicative application estimate only; FD and lien are not verified against CBS. */
    static BigDecimal odIndicativeDrawingPower(JsonNode product,JsonNode fields) {
        String facility=product.path("odFacility").asText("").trim();
        String basis=product.path("odDrawingPowerBasis").asText("").trim();
        BigDecimal margin=optionalNumber(product,"odMarginPercent"), limit=optionalNumber(product,"odSanctionedLimit");
        if(margin==null || margin.compareTo(BigDecimal.valueOf(100))>0 || limit==null || limit.signum()<=0)return null;
        BigDecimal value;
        if("OD against Stock".equalsIgnoreCase(facility) && "Stock".equalsIgnoreCase(basis)) {
            value=optionalNumber(fields,"odCurrentStockValue");
        } else if("OD against FD".equalsIgnoreCase(facility)) {
            BigDecimal fd=optionalNumber(fields,"odFdValue"),lien=optionalNumber(fields,"odFdLienAmount");
            if(fd==null || fd.signum()<=0 || invalidNumber(fields,"odFdLienAmount") || (lien!=null && lien.compareTo(fd)>0))return null;
            value="FD Value".equalsIgnoreCase(basis)?fd:"FD Lien Value".equalsIgnoreCase(basis)?lien:null;
            if(value==null || value.signum()<=0)return null;
        } else return null;
        if(value==null)return null;
        return value.multiply(BigDecimal.valueOf(100).subtract(margin)).movePointLeft(2).min(limit);
    }

    private static BigDecimal cashCreditIndicativeDrawingPower(JsonNode product,JsonNode fields) {
        String basis=product.path("ccDrawingPowerBasis").asText("");
        boolean stock=com.los.common.CashCreditBasis.usesStock(basis);
        boolean receivables=com.los.common.CashCreditBasis.usesReceivables(basis);
        if(!stock && !receivables)return null;
        BigDecimal limit=optionalNumber(product,"ccSanctionedLimit");
        if(limit==null || limit.signum()<=0)return null;
        BigDecimal drawing=BigDecimal.ZERO;
        if(stock) {
            BigDecimal value=optionalNumber(fields,"ccCurrentStockValue"),margin=optionalNumber(product,"ccStockMarginPercent");
            if(value==null || margin==null || margin.compareTo(BigDecimal.valueOf(100))>0)return null;
            drawing=drawing.add(value.multiply(BigDecimal.valueOf(100).subtract(margin)).movePointLeft(2));
        }
        if(receivables) {
            BigDecimal value=optionalNumber(fields,"ccCurrentReceivables"),margin=optionalNumber(product,"ccReceivableMarginPercent"),maxAge=optionalNumber(product,"ccMaxReceivableAgeDays");
            if(value==null || margin==null || margin.compareTo(BigDecimal.valueOf(100))>0 || maxAge==null || maxAge.signum()<=0 || invalidNumber(fields,"ccOldestReceivableDays"))return null;
            BigDecimal age=optionalNumber(fields,"ccOldestReceivableDays");
            if(age!=null && (age.stripTrailingZeros().scale()>0 || age.compareTo(maxAge)>0))return null;
            drawing=drawing.add(value.multiply(BigDecimal.valueOf(100).subtract(margin)).movePointLeft(2));
        }
        if(com.los.common.CashCreditBasis.deductsPayables(basis)) {
            BigDecimal payables=optionalNumber(fields,"ccCurrentPayables");
            if(payables==null)return null;
            drawing=drawing.subtract(payables);
        }
        return drawing.max(BigDecimal.ZERO).min(limit);
    }

    private static BigDecimal optionalNumber(JsonNode node,String key) {
        try { return number(node,key,false); }
        catch(IllegalArgumentException ex) { return null; }
    }
    private static boolean invalidNumber(JsonNode node,String key) {
        return node.hasNonNull(key) && !node.path(key).asText("").isBlank() && optionalNumber(node,key)==null;
    }
    private static BigDecimal percentOf(BigDecimal value,BigDecimal percentage) {
        return value.multiply(percentage).divide(BigDecimal.valueOf(100),0,RoundingMode.DOWN);
    }

    private static BigDecimal productRate(JsonNode product,BigDecimal amount,JsonNode application) {
        if(product==null)return null;
        if("OD".equalsIgnoreCase(product.path("category").asText(""))
                && "OD against FD".equalsIgnoreCase(product.path("odFacility").asText("").trim())
                && product.path("interestApplicable").asBoolean(false)) {
            JsonNode fields=application.path("loanDetails").path("productSpecificDetails").path("fields");
            BigDecimal fdRate=optionalNumber(fields,"odFdInterestRate"),spread=optionalNumber(product,"odFdSpreadPercent");
            if(fdRate==null || spread==null || fdRate.compareTo(BigDecimal.valueOf(100))>0
                    || spread.compareTo(BigDecimal.valueOf(100))>0 || fdRate.stripTrailingZeros().scale()>4
                    || spread.stripTrailingZeros().scale()>4 || fdRate.add(spread).compareTo(BigDecimal.valueOf(100))>0)return null;
            return fdRate.add(spread);
        }
        String type=product.path("interestRateType").asText("").toLowerCase(java.util.Locale.ROOT);
        if(!type.contains("slab"))return number(product,"interestRate",false);
        JsonNode slabs=product.path("slabInterestRates");
        for(JsonNode slab:slabs) {
            boolean above="above".equalsIgnoreCase(slab.path("toAmount").asText(""));
            BigDecimal from=number(slab,"fromAmount",false),to=above?null:number(slab,"toAmount",false);
            boolean upperShared=false;
            if(to!=null)for(JsonNode other:slabs) {
                BigDecimal otherFrom=number(other,"fromAmount",false);
                if(otherFrom!=null && otherFrom.compareTo(to)==0){upperShared=true;break;}
            }
            if(from!=null && amount!=null && amount.compareTo(from)>=0 && (above || to!=null
                && (amount.compareTo(to)<0 || amount.compareTo(to)==0 && !upperShared))) {
                boolean floatingOd="OD".equalsIgnoreCase(product.path("category").asText(""))
                    && "Floating".equalsIgnoreCase(product.path("interestType").asText(""));
                BigDecimal rate=number(slab,floatingOd?"interestRate":"rate",false);
                return rate==null && !floatingOd?number(slab,"interestRate",false):rate;
            }
        }
        return null;
    }

    private static double optional(BigDecimal value){return value==null?0:value.doubleValue();}
    private static BigDecimal whole(double value){
        if(!Double.isFinite(value) || value<0)throw new IllegalArgumentException("Calculated loan amount is invalid");
        return BigDecimal.valueOf(value).setScale(0,RoundingMode.HALF_UP);
    }
}
