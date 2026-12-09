package com.los.loanApplication;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.los.branchRepository.BranchRepository;
import com.los.customerEntity.Customer;
import com.los.customerRepository.CustomerRepository;
import com.los.customerRepository.CustomerDocumentRepository;
import com.los.documentMaster.DocumentMasterService;
import com.los.documentStorage.DocumentStorageService;
import com.los.loanProductService.LoanProductService;
import com.los.origination.OriginationException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.*;
import static com.los.origination.JsonFields.*;

@Service @Transactional
public class LoanApplicationService {
    private final LoanApplicationRepository applications;
    private final LoanApplicationFileRepository files;
    private final CustomerRepository customers;
    private final CustomerDocumentRepository customerDocuments;
    private final BranchRepository branches;
    private final LoanProductService products;
    private final DocumentMasterService documents;
    private final DocumentStorageService storage;
    private final ObjectMapper mapper;
    private final LoanApplicationNumbering numbering;
    @Value("${los.cbs.fd-test-lookup-enabled:false}")
    private boolean mockFdTestEnabled;
    public LoanApplicationService(LoanApplicationRepository applications,LoanApplicationFileRepository files,
        CustomerRepository customers,CustomerDocumentRepository customerDocuments,BranchRepository branches,
        LoanProductService products,DocumentMasterService documents,DocumentStorageService storage,ObjectMapper mapper,
        LoanApplicationNumbering numbering) {
        this.applications=applications;this.files=files;this.customers=customers;this.customerDocuments=customerDocuments;
        this.branches=branches;this.products=products;this.documents=documents;this.storage=storage;this.mapper=mapper;this.numbering=numbering;
    }
    public record Page(List<ObjectNode> data,long total) {}
    @Transactional(readOnly=true)
    public Page list(int page,int size,String search,String status) {
        if(page<1 || size<1 || size>100)throw new IllegalArgumentException("Invalid page or pageSize (maximum 100)");
        Specification<LoanApplication> spec=(root,query,cb)->{
            var predicates=new ArrayList<jakarta.persistence.criteria.Predicate>();
            if(!status.isBlank())predicates.add(cb.equal(root.get("status"),status));
            if(!search.isBlank()) {
                String pattern="%"+search.toLowerCase(Locale.ROOT).replace("\\","\\\\").replace("%","\\%").replace("_","\\_")+"%";
                predicates.add(cb.or(cb.like(cb.lower(root.get("id")),pattern,'\\'),cb.like(cb.lower(root.get("customerId")),pattern,'\\'),cb.like(cb.lower(root.get("customerName")),pattern,'\\'),cb.like(cb.lower(root.get("product")),pattern,'\\')));
            }
            return cb.and(predicates.toArray(jakarta.persistence.criteria.Predicate[]::new));
        };
        var result=applications.findAll(spec,PageRequest.of(page-1,size,Sort.by(Sort.Direction.DESC,"createdAt","id")));
        return new Page(result.getContent().stream().map(this::summary).toList(),result.getTotalElements());
    }
    @Transactional(readOnly=true)
    public Map<String,Long> stats(){return Map.of("total",applications.count(),"pending",applications.countByStatus("PENDING")+applications.countByStatus("UNDER_REVIEW"),"approved",applications.countByStatus("APPROVED"),"rejected",applications.countByStatus("REJECTED"));}
    @Transactional(readOnly=true)
    public ObjectNode get(String id) {
        LoanApplication row=find(id);
        ObjectNode n=read(mapper,row.getConfigJson());
        n.setAll(summary(row));
        if(LoanApplicationFinancials.emiNotApplicable(n.path("productSnapshot")) && n.path("loanDetails") instanceof ObjectNode loan) {
            LoanApplicationFinancials.applyNoEmiEstimate(loan,number(loan,"loanAmount",false),number(loan,"tenureMonths",false),number(loan,"interestRate",false),
                n.path("productSnapshot"),date(n,"applicationDate"),false);
            if(!"NO".equalsIgnoreCase(n.path("productSnapshot").path("foirRequired").asText("")) && n.path("eligibility") instanceof ObjectNode existingEligibility)
                existingEligibility.put("foir","");
        }
        if(n.path("eligibility") instanceof ObjectNode eligibility) {
            if("NO".equalsIgnoreCase(n.path("productSnapshot").path("foirRequired").asText(""))) eligibility.put("foir","0%");
            BigDecimal eligible=LoanApplicationFinancials.productLimitedAmount(n,n.path("productSnapshot"),
                number(n.path("loanDetails"),"loanAmount",false));
            if(eligible==null)eligibility.putNull("eligibleLoanAmount");
            else eligibility.put("eligibleLoanAmount",eligible);
        }
        JsonNode requirementSnapshot=n.path("documentRequirements");
        n.set("loanDocuments",mapper.valueToTree(files.findByApplicationIdOrderByUploadedAtAsc(id).stream().map(file->fileResponse(file,requirementSnapshot)).toList()));
        n.put("createdBy",row.getCreatedBy()).put("createdAt",row.getCreatedAt().toString());
        return n;
    }
    public ObjectNode create(JsonNode input,List<MultipartFile> uploads,String actor) {
        return save(null,input,uploads,actor);
    }
    public ObjectNode update(String id,JsonNode input,List<MultipartFile> uploads,String actor) {
        LoanApplication existing=applications.findForEligibilityUpdate(id).orElseThrow(()->new OriginationException(HttpStatus.NOT_FOUND,"Loan application not found"));
        if(!Set.of("DRAFT","PENDING").contains(existing.getStatus()))throw new IllegalArgumentException("Only draft or pending loan applications can be edited");
        return save(existing,input,uploads,actor);
    }
    private ObjectNode save(LoanApplication current,JsonNode input,List<MultipartFile> uploads,String actor) {
        ObjectNode n=object(input);
        String status=text(n,"status",20);
        if(!Set.of("DRAFT","PENDING").contains(status))throw new IllegalArgumentException("Applications must be DRAFT or PENDING");
        if(current!=null && "PENDING".equals(current.getStatus()) && !"PENDING".equals(status))
            throw new IllegalArgumentException("Pending loan applications cannot be moved back to draft");
        if(current!=null && n.hasNonNull("applicationId") && !current.getId().equals(n.path("applicationId").asText()))
            throw new IllegalArgumentException("Application ID does not match the application being edited");
        ObjectNode customer=object(n.path("customerDetails"));
        String customerId=text(customer,"customerId",30);
        if(current!=null && !current.getCustomerId().equals(customerId))throw new IllegalArgumentException("Application customer cannot be changed");
        Customer existing=customers.findById(customerId).orElseThrow(()->new IllegalArgumentException("Customer ID does not exist"));
        if(existing.getStatus()==null || !"Active".equalsIgnoreCase(existing.getStatus().trim()))
            throw new IllegalArgumentException("Customer is inactive or has no active status. Reactivate the customer before saving a loan application.");
        if(status.equals("PENDING") && !"Verified".equalsIgnoreCase(existing.getKycStatus()))
            throw new IllegalArgumentException("Customer KYC must be Verified before submitting a loan application");
        // Identity and verification status are authoritative database values, not browser claims.
        customer.put("customerId",existing.getId()).put("customerName",existing.getDisplayName()).put("customerType",existing.getType()).put("kycStatus",existing.getKycStatus());
        customer.put("pan",existing.getPan()).put("aadhaar",existing.getAadhaar());
        if("Organisation".equalsIgnoreCase(existing.getType())) {
            if(existing.getDob()==null)customer.putNull("dob");
            else customer.put("dob",existing.getDob().toString());
        }
        if("Individual".equalsIgnoreCase(existing.getType())) {
            BigDecimal annualIncome=existing.getAnnualIncome();
            if(annualIncome==null)customer.putNull("annualIncome");
            else customer.put("annualIncome",annualIncome);
        }
        if(status.equals("PENDING") && "Organisation".equalsIgnoreCase(existing.getType())) {
            JsonNode income=n.path("incomeEmployment");
            BigDecimal submitted=number(income,"grossMonthlyIncome",false);
                BigDecimal revenue=existing.getOrganisationAnnualRevenue();
                if(revenue==null || revenue.signum()==0)revenue=existing.getAnnualTurnover();
                if(revenue==null || revenue.divide(BigDecimal.valueOf(12),0,java.math.RoundingMode.HALF_UP).signum()<=0 || submitted==null || submitted.signum()<=0)
                    throw new IllegalArgumentException("Update the organisation's monthly business revenue to an amount greater than zero in Customer Details, then refresh customer details before submitting.");
        }
        n.set("customerDetails",customer);
        if ("Organisation".equalsIgnoreCase(existing.getType()) && existing.getOrganisationExistingDebt() != null) {
            ObjectNode income = object(n.path("incomeEmployment"));
            income.put("otherMonthlyObligations", existing.getOrganisationExistingDebt());
            n.set("incomeEmployment", income);
        }
        validatePeople(n,customerId);
        ObjectNode loan=object(n.path("loanDetails"));
        String branchId=customer.path("branchCode").asText("").trim();
        String customerBranch=current!=null && current.getBranch()!=null && !current.getBranch().isBlank()
            ? current.getBranch() : customerBranchId(existing);
        if(current!=null && current.getBranch()!=null && !current.getBranch().isBlank())branchId=current.getBranch();
        if(!customerBranch.isBlank()) {
            if(!branchId.isBlank() && !branchId.equalsIgnoreCase(customerBranch))
                throw new IllegalArgumentException("Selected branch does not match the customer's branch");
            branchId=customerBranch;
        } else if(!branchId.isBlank() || status.equals("PENDING") || !loan.path("loanProduct").asText("").isBlank())
            throw new IllegalArgumentException("Customer has no assigned branch; update the customer record before applying");
        if(!branchId.isBlank()) {
            var branch=branches.findByBranchIdIgnoreCase(branchId).orElseThrow(()->new IllegalArgumentException("Branch ID does not exist"));
            if(!"Active".equalsIgnoreCase(branch.getStatus()))throw new IllegalArgumentException("Selected branch is inactive");
            branchId=branch.getBranchId(); customer.put("branchCode",branchId);
        } else if(status.equals("PENDING"))throw new IllegalArgumentException("branchCode is required");
        BigDecimal amount=number(loan,"loanAmount",status.equals("PENDING"));
        BigDecimal tenure=number(loan,"tenureMonths",false);
        if(tenure!=null && (tenure.stripTrailingZeros().scale()>0 || tenure.compareTo(new BigDecimal("1200"))>0))throw new IllegalArgumentException("tenureMonths must be a whole number no greater than 1200");
        if(status.equals("PENDING") && amount.signum()==0)throw new IllegalArgumentException("Loan amount must be greater than zero");
        if(status.equals("PENDING"))text(loan,"purpose",2000);
        String productId=loan.path("loanProduct").asText("").trim();
        JsonNode product=null;
        String productName="";
        if(!productId.isBlank()) {
            String submittedProduct=productId;
            String submittedCode=loan.path("productSpecificDetails").path("productCode").asText("").trim();
            if(!submittedCode.isBlank()) {
                var matches=products.list().stream().filter(item->submittedCode.equalsIgnoreCase(item.path("productCode").asText(""))).toList();
                if(matches.size()!=1 || (!submittedProduct.equalsIgnoreCase(matches.get(0).path("id").asText())
                    && !submittedProduct.equalsIgnoreCase(matches.get(0).path("productName").asText())))
                    throw new IllegalArgumentException("Selected loan product does not match Product Master");
                productId=matches.get(0).path("id").asText();
            }
            product=products.get(productId);
            if(!"APPROVED".equalsIgnoreCase(product.path("status").asText("").trim()))throw new IllegalArgumentException("Select an approved loan product");
            if(!product.path("isEnabled").asBoolean(true)
                && (current==null || !productId.equals(current.getProductId())))
                throw new IllegalArgumentException("Selected loan product is disabled for new applications");
            if(status.equals("PENDING") && "CC".equalsIgnoreCase(product.path("category").asText("")))
                validateCashCreditCustomer(existing);
            if ("OD".equalsIgnoreCase(product.path("category").asText(""))
                    && "OD against FD".equalsIgnoreCase(product.path("odFacility").asText("").trim())) {
                tenure=null;
                loan.putNull("tenureMonths");
            }
            validateProduct(product,branchId,existing.getType(),amount,tenure,status.equals("PENDING"));
            productName=product.path("productName").asText();
            String group=product.path("categoryGroup").asText("").trim();
            String type=product.path("category").asText("").trim();
            String selectedGroup=loan.path("loanCategory").asText("").trim();
            String selectedType=loan.path("loanType").asText("").trim();
            if(!selectedGroup.isBlank() && !selectedGroup.equalsIgnoreCase(group))
                throw new IllegalArgumentException("Loan category does not match the selected product");
            if(!selectedType.isBlank() && !selectedType.equalsIgnoreCase(type) && !selectedType.equalsIgnoreCase(categoryLabel(type)))
                throw new IllegalArgumentException("Loan product type does not match the selected product");
            loan.put("loanCategory",group).put("loanType",type).put("loanProduct",productId);
            n.set("productSnapshot",product.deepCopy());
        } else {
            if(status.equals("PENDING"))throw new IllegalArgumentException("loanProduct is required");
            n.remove("productSnapshot");
        }
        BigDecimal rate=number(loan,"interestRate",false);
        if(rate!=null && rate.compareTo(new BigDecimal("100"))>0)throw new IllegalArgumentException("interestRate must be between 0 and 100");
        boolean odFdProduct=product!=null && "OD".equalsIgnoreCase(product.path("category").asText(""))
            && "OD against FD".equalsIgnoreCase(product.path("odFacility").asText("").trim());
        if(status.equals("PENDING") && tenure==null && !odFdProduct)
            throw new IllegalArgumentException("tenureMonths is required");
        if(status.equals("PENDING") && (tenure==null || tenure.signum()==0) && !Set.of("OD","CC","KCC").contains(loan.path("loanType").asText()))
            throw new IllegalArgumentException("Tenure must be greater than zero");
        JsonNode specifics=loan.path("productSpecificDetails");
        if(!specifics.isMissingNode() && !specifics.isNull() && (!specifics.isObject()
            || (!specifics.path("fields").isMissingNode() && !specifics.path("fields").isObject())))
            throw new IllegalArgumentException("productSpecificDetails.fields must be an object");
        if (specifics.path("fields") instanceof ObjectNode fields) fields.remove("odFdVerificationStatus");
        String productCategory=product==null?"":product.path("category").asText("").trim().toUpperCase(java.util.Locale.ROOT);
        if(status.equals("PENDING") && "Individual".equalsIgnoreCase(existing.getType())) {
            BigDecimal annualIncome=existing.getAnnualIncome();
            if(annualIncome==null || annualIncome.signum()<0 || (annualIncome.signum()==0 && !"EDUCATION_LOAN".equals(productCategory)))
                throw new IllegalArgumentException("EDUCATION_LOAN".equals(productCategory)
                    ? "Record a non-negative annual income in Customer Details, then refresh customer details before submitting."
                    : "Update the customer's annual income to an amount greater than zero in Customer Details, then refresh customer details before submitting.");
            JsonNode income=n.path("incomeEmployment");
            BigDecimal submitted=number(income,"grossMonthlyIncome",false);
            BigDecimal net=existing.getMonthlyNetIncome();
            BigDecimal deductions=number(income,"monthlyDeductions",false);
            BigDecimal displayedNet=submitted==null?null:submitted.subtract(deductions==null?BigDecimal.ZERO:deductions);
            boolean education="EDUCATION_LOAN".equals(productCategory);
            if(net==null || net.signum()<0 || displayedNet==null || displayedNet.signum()<0
                    || (!education && (net.signum()==0 || displayedNet.signum()==0)))
                throw new IllegalArgumentException(education
                    ? "Record a non-negative monthly net income in Customer Details, then refresh customer details before submitting."
                    : "Update the customer's monthly net income to an amount greater than zero in Customer Details, then refresh customer details before submitting.");
        }
        if("EDUCATION_LOAN".equals(productCategory))
            EducationCourseEligibility.validate(product,specifics.path("fields"),status.equals("PENDING"));
        if("LAP".equals(productCategory)) {
            JsonNode lap=specifics.path("fields");
            if(status.equals("PENDING") && lap.path("lapSurveyNumber").asText("").isBlank())
                throw new IllegalArgumentException("Survey No is required.");
            LocalDate sale=date(lap,"lapSaleDate"), valuation=date(lap,"lapValuationDate");
            if(status.equals("PENDING") && sale==null)throw new IllegalArgumentException("Sale Date is required.");
            LocalDate today=LocalDate.now(ZoneId.of("Asia/Kolkata"));
            if(sale!=null && sale.isAfter(today))throw new IllegalArgumentException("Sale Date cannot be a future date.");
            if(valuation!=null && valuation.isAfter(today))throw new IllegalArgumentException("Valuation date cannot be a future date.");
        }
        if("LAP".equals(productCategory) && !n.path("coApplicants").isEmpty()
            && !"Joint owners".equalsIgnoreCase(specifics.path("fields").path("lapOwnershipStatus").asText("").trim()))
            throw new IllegalArgumentException("LAP co-applicants are allowed only for joint ownership. Remove them or select Joint owners.");
        if("LONG_TERM_AGRI_LOAN".equals(productCategory)) {
            String applicable=product.path("longTermAgriSubsidyApplicable").asText("").trim();
            if("YES".equalsIgnoreCase(applicable) || "NO".equalsIgnoreCase(applicable)) {
                ObjectNode productDetails=specifics instanceof ObjectNode object?object:loan.putObject("productSpecificDetails");
                ObjectNode fields=productDetails.path("fields") instanceof ObjectNode object?object:productDetails.putObject("fields");
                fields.put("longTermAgriSubsidyExpected","YES".equalsIgnoreCase(applicable)?"Yes":"No");
                String scheme=product.path("longTermAgriSubsidyScheme").asText("").trim();
                if("NO".equalsIgnoreCase(applicable))fields.put("longTermAgriSubsidyScheme","");
                else if(!scheme.isEmpty()) {
                    String supplied=fields.path("longTermAgriSubsidyScheme").asText("").trim();
                    if(!supplied.isEmpty() && !supplied.equalsIgnoreCase(scheme))
                        throw new IllegalArgumentException("Subsidy scheme must match the selected loan product. Refresh the product details and try again.");
                    fields.put("longTermAgriSubsidyScheme",scheme);
                }
                specifics=productDetails;
            }
        }
        if("ALLIED_AGRICULTURE_LOANS".equals(productCategory)) {
            for(String key:List.of("alliedActivitySubType","alliedUnitType")) {
                String configured=product.path(key).asText("").trim();
                if(configured.isEmpty())continue;
                ObjectNode productDetails=specifics instanceof ObjectNode object?object:loan.putObject("productSpecificDetails");
                ObjectNode fields=productDetails.path("fields") instanceof ObjectNode object?object:productDetails.putObject("fields");
                String supplied=fields.path(key).asText("").trim();
                if(!supplied.isEmpty() && !supplied.equalsIgnoreCase(configured))
                    throw new IllegalArgumentException(key+" must match the selected loan product. Refresh the product details and try again.");
                fields.put(key,configured);
                specifics=productDetails;
            }
        }
        String productGroup=product==null?"":product.path("categoryGroup").asText("").trim().toUpperCase(java.util.Locale.ROOT).replaceAll("[\\s-]+","_");
        boolean businessCategory="BUSINESS_LOANS".equals(productGroup)
            || (productGroup.isBlank() && Set.of("BUSINESS_LOAN","MSME_LOAN","WORKING_CAPITAL_LOAN","TERM_LOAN").contains(productCategory));
        if(product!=null && businessCategory
            && "Organisation".equalsIgnoreCase(existing.getType())) {
            ObjectNode businessDetails=specifics instanceof ObjectNode object ? object : loan.putObject("productSpecificDetails");
            ObjectNode businessFields=businessDetails.path("fields") instanceof ObjectNode object ? object : businessDetails.putObject("fields");
            specifics=businessDetails;
            String vintageField="MSME_LOAN".equalsIgnoreCase(product.path("category").asText("")) ? "msmeYearsInOperation" : "businessYearsInOperation";
            LocalDate incorporation=existing.getDob();
            LocalDate today=LocalDate.now(ZoneId.of("Asia/Kolkata"));
            if(incorporation==null || incorporation.isAfter(today)) {
                businessFields.remove(vintageField);
            } else {
                long months=java.time.temporal.ChronoUnit.MONTHS.between(incorporation,today);
                businessFields.put(vintageField,BigDecimal.valueOf(months)
                    .divide(BigDecimal.valueOf(12),6,java.math.RoundingMode.DOWN).stripTrailingZeros());
            }
        }
        if(product!=null && Set.of("MSME_LOAN","BUSINESS_LOAN").contains(productCategory)) {
            BigDecimal minimumVintage=number(product,"businessVintageYears",false);
            String vintageField="MSME_LOAN".equals(productCategory)?"msmeYearsInOperation":"businessYearsInOperation";
            BigDecimal businessVintage=number(specifics.path("fields"),vintageField,false);
            if(minimumVintage!=null && businessVintage==null && status.equals("PENDING"))
                throw new IllegalArgumentException("Business years in operation are required to verify this product's minimum vintage. Update the incorporation date in Customer Details if needed.");
            if(minimumVintage!=null && businessVintage!=null && businessVintage.compareTo(minimumVintage)<0)
                throw new IllegalArgumentException("Business must have operated for at least "+minimumVintage.stripTrailingZeros().toPlainString()+" years.");
        }
        if(product!=null && "WORKING_CAPITAL_LOAN".equals(productCategory)
                && "YES".equalsIgnoreCase(product.path("drawingPowerApplicable").asText("").trim())) {
            String method=product.path("drawingPowerCalcMethod").asText("").trim();
            boolean stock="Stock Margin".equalsIgnoreCase(method) || "Stock and Book Debt Margin".equalsIgnoreCase(method);
            boolean receivables="Book Debt Margin".equalsIgnoreCase(method) || "Stock and Book Debt Margin".equalsIgnoreCase(method);
            if (!stock && !receivables && status.equals("PENDING") && !"Not Applicable (N/A)".equalsIgnoreCase(method))
                throw new IllegalArgumentException("Cannot calculate drawing power. Check the product method.");
            if (stock || receivables) {
            JsonNode fields=specifics.path("fields");
            BigDecimal stockValue=stock?number(fields,"workingCapitalStockValue",false):null;
            BigDecimal stockMargin=stock?number(product,"wcStockMarginPercent",false):null;
            BigDecimal eligible=receivables?number(fields,"workingCapitalReceivables",false):null;
            BigDecimal total=receivables?number(fields,"workingCapitalTotalReceivables",false):null;
            BigDecimal age=receivables?number(fields,"workingCapitalReceivablesPeriodDays",false):null;
            BigDecimal maxAge=receivables?number(product,"wcEligibleReceivablesPeriodDays",false):null;
            BigDecimal margin=receivables?number(product,"wcBookDebtMarginPercent",false):null;
            if(receivables && (age==null || maxAge==null) && status.equals("PENDING"))
                throw new IllegalArgumentException("Receivables age and the product maximum receivables age are required to calculate drawing power.");
            if(maxAge!=null && maxAge.stripTrailingZeros().scale()>0)
                throw new IllegalArgumentException("Product maximum receivables age must be a whole number of days.");
            if(total!=null && eligible!=null && eligible.compareTo(total)>0)
                throw new IllegalArgumentException("Eligible receivables cannot exceed total receivables.");
            if(age!=null && age.stripTrailingZeros().scale()>0)
                throw new IllegalArgumentException("Receivables age must be a whole number of days.");
            if(age!=null && maxAge!=null && age.compareTo(maxAge)>0)
                throw new IllegalArgumentException("Receivables older than "+maxAge.stripTrailingZeros().toPlainString()+" days are not eligible for this product.");
            if((stock && (stockValue==null || stockMargin==null || stockMargin.compareTo(BigDecimal.valueOf(100))>0))
                    || (receivables && (eligible==null || age==null || maxAge==null || margin==null || margin.compareTo(BigDecimal.valueOf(100))>0))) {
                if(status.equals("PENDING")) throw new IllegalArgumentException("Cannot calculate drawing power. Check stock, eligible receivables and the product margins.");
            } else {
                BigDecimal drawing=BigDecimal.ZERO;
                if(stock) drawing=drawing.add(stockValue.multiply(BigDecimal.valueOf(100).subtract(stockMargin)).movePointLeft(2));
                if(receivables) drawing=drawing.add(eligible.multiply(BigDecimal.valueOf(100).subtract(margin)).movePointLeft(2));
                if(amount!=null && amount.compareTo(drawing)>0)
                    throw new IllegalArgumentException("Requested amount exceeds the drawing power of "+drawing.stripTrailingZeros().toPlainString()+".");
            }
            }
        }
        if(product!=null && "OD".equalsIgnoreCase(product.path("category").asText(""))) {
            JsonNode fields=specifics.path("fields");
            for(String key:List.of("odAnnualTurnover","odCurrentStockValue","odCurrentReceivables",
                "odCurrentPayables","odExistingBusinessFacilities")) {
                BigDecimal value=number(fields,key,false);
                if(value!=null && (value.stripTrailingZeros().scale()>0 || value.compareTo(new BigDecimal("99999999"))>0))
                    throw new IllegalArgumentException(key+" must be a whole number with at most 8 digits");
            }
            String facility=product.path("odFacility").asText("").trim();
            if ("OD against FD".equalsIgnoreCase(facility)) {
                for(String key:List.of("odFdAccountNumber","odFdHolderName")) {
                    JsonNode value=fields.path(key);
                    if(!value.isMissingNode() && !value.isNull() && (!value.isTextual() || value.asText().length()>200))
                        throw new IllegalArgumentException(key+" must be text with at most 200 characters");
                }
                BigDecimal fd=number(fields,"odFdValue",false),lien=number(fields,"odFdLienAmount",false);
                BigDecimal fdRate=number(fields,"odFdInterestRate",false),days=number(fields,"odFdEstimateDays",false);
                number(fields,"odFdUtilizedEstimate",false);
                LocalDate fdMaturity=date(fields,"odFdMaturityDate");
                BigDecimal configuredBuffer=number(product,"odBufferDays",false);
                if(configuredBuffer!=null && (configuredBuffer.stripTrailingZeros().scale()>0 || configuredBuffer.compareTo(BigDecimal.valueOf(99999))>0))
                    throw new IllegalArgumentException("FD buffer days must be a whole number from 0 to 99999");
                if (fields instanceof ObjectNode fdFields) {
                    fdFields.remove(List.of("odFdExpiryDate","odFdFacilityMonths","odFdFacilityDays"));
                    if(fdMaturity!=null) {
                        LocalDate start=date(n,"applicationDate");
                        if(start==null && current!=null)start=date(read(mapper,current.getConfigJson()),"applicationDate");
                        if(start==null)start=LocalDate.now(ZoneId.of("Asia/Kolkata"));
                        var period=OdFdExpiry.calculate(start,fdMaturity,configuredBuffer==null?0:configuredBuffer.intValueExact());
                        fdFields.put("odFdExpiryDate",period.expiry().toString());
                        fdFields.put("odFdFacilityMonths",period.months());
                        fdFields.put("odFdFacilityDays",period.days());
                    }
                }
                if(fd!=null && lien!=null && lien.compareTo(fd)>0)throw new IllegalArgumentException("FD lien amount cannot exceed FD value");
                if(fdRate!=null && fdRate.compareTo(BigDecimal.valueOf(100))>0)throw new IllegalArgumentException("FD interest rate must be between 0 and 100%");
                if(days!=null && (days.signum()==0 || days.stripTrailingZeros().scale()>0 || days.compareTo(BigDecimal.valueOf(3660))>0))
                    throw new IllegalArgumentException("Illustrative interest period must be a whole number from 1 to 3660 days");
            }
            if (!facility.isEmpty() && !"OD against FD".equalsIgnoreCase(facility) && !"OD against Stock".equalsIgnoreCase(facility) && status.equals("PENDING"))
                throw new IllegalArgumentException("The OD product has an invalid facility type; update the loan product.");
            if ("OD against FD".equalsIgnoreCase(facility) && status.equals("PENDING")) {
                if (!mockFdTestEnabled) throw new IllegalArgumentException("Mock FD submission is disabled in this environment.");
                var mock=new CbsFdMockSource().find(fields.path("odFdAccountNumber").asText("").trim());
                if (mock==null) throw new IllegalArgumentException("Only the sample FD-TEST-001 can be submitted in the test environment.");
                BigDecimal fd=number(fields,"odFdValue",false), rateValue=number(fields,"odFdInterestRate",false);
                LocalDate maturity=date(fields,"odFdMaturityDate");
                if (!mock.holderName().equals(fields.path("odFdHolderName").asText("").trim())
                        || fd==null || fd.compareTo(mock.principalAmount())!=0
                        || rateValue==null || rateValue.compareTo(mock.interestRate())!=0
                        || !mock.maturityDate().equals(maturity))
                    throw new IllegalArgumentException("Fetch the sample FD again; its test details must match the sample record.");
                BigDecimal permissible=LoanApplicationFinancials.odIndicativeDrawingPower(product,fields);
                if (permissible==null) throw new IllegalArgumentException("Cannot calculate the test OD drawing power. Check the product basis, margin and limits.");
                if (amount.compareTo(permissible)>0) throw new IllegalArgumentException("Requested overdraft limit exceeds the permissible drawing power of "+permissible.stripTrailingZeros().toPlainString()+".");
                ((ObjectNode)fields).put("odFdVerificationStatus","TEST_MOCK_UNVERIFIED");
            }
            if ("OD against Stock".equalsIgnoreCase(facility)) {
                LocalDate statementDate=date(fields,"odStatementDate");
                if (status.equals("PENDING") && "YES".equalsIgnoreCase(product.path("odStockStatementRequired").asText("")) && statementDate==null)
                    throw new IllegalArgumentException("This overdraft product requires a stock statement date.");
                BigDecimal stock=number(fields,"odCurrentStockValue",false);
                BigDecimal margin=number(product,"odMarginPercent",false);
                BigDecimal limit=number(product,"odSanctionedLimit",false);
                if (!"Stock".equalsIgnoreCase(product.path("odDrawingPowerBasis").asText("").trim())
                    || stock==null || margin==null || margin.compareTo(BigDecimal.valueOf(100))>0 || limit==null || limit.signum()<=0) {
                    if (status.equals("PENDING"))
                        throw new IllegalArgumentException("Cannot calculate OD drawing power. Check stock value, product margin, basis and limit.");
                } else {
                    BigDecimal permissible=stock.multiply(BigDecimal.valueOf(100).subtract(margin)).movePointLeft(2).min(limit);
                    if (amount!=null && amount.compareTo(permissible)>0)
                        throw new IllegalArgumentException("Requested overdraft limit exceeds the permissible drawing power of "+permissible.stripTrailingZeros().toPlainString()+".");
                }
            }
        }
        if(product!=null && "CC".equalsIgnoreCase(product.path("category").asText(""))) {
            String ccBasis=product.path("ccDrawingPowerBasis").asText("");
            boolean stockOnly=com.los.common.CashCreditBasis.usesStock(ccBasis) && !com.los.common.CashCreditBasis.usesReceivables(ccBasis);
            BigDecimal receivables=number(specifics.path("fields"),"ccCurrentReceivables",false);
            BigDecimal sanctionedLimit=number(product,"ccSanctionedLimit",false);
            boolean debtsExcluded=!com.los.common.CashCreditBasis.usesReceivables(ccBasis) && "NO".equalsIgnoreCase(product.path("ccBookDebtsConsidered").asText(""));
            JsonNode previousFields=current!=null && productId.equals(current.getProductId())
                ?read(mapper,current.getConfigJson()).path("loanDetails").path("productSpecificDetails").path("fields") : null;
            BigDecimal previousReceivables=previousFields==null?null:number(previousFields,"ccCurrentReceivables",false);
            if(!stockOnly && debtsExcluded && receivables!=null && receivables.signum()>0
                && (previousReceivables==null || receivables.compareTo(previousReceivables)!=0))
                throw new IllegalArgumentException("This cash-credit product does not consider book debts / receivables.");
            if(sanctionedLimit!=null && sanctionedLimit.signum()>0 && amount!=null && amount.compareTo(sanctionedLimit)>0)
                throw new IllegalArgumentException("Requested cash-credit limit cannot exceed "+sanctionedLimit.stripTrailingZeros().toPlainString()+".");
            BigDecimal age=number(specifics.path("fields"),"ccOldestReceivableDays",false);
            BigDecimal maximumAge=number(product,"ccMaxReceivableAgeDays",false);
            BigDecimal previousAge=previousFields==null?null:number(previousFields,"ccOldestReceivableDays",false);
            boolean retainedExcludedAge=debtsExcluded && age!=null && previousAge!=null && age.compareTo(previousAge)==0;
            if(!stockOnly && age!=null && age.stripTrailingZeros().scale()>0)
                throw new IllegalArgumentException("Age of oldest receivable must be a whole number of days");
            if(!stockOnly && !retainedExcludedAge && age!=null && maximumAge!=null && age.compareTo(maximumAge)>0)
                throw new IllegalArgumentException("Receivables older than "+maximumAge.stripTrailingZeros().toPlainString()+" days are not eligible for this product.");
            validateCashCreditDrawingPower(product,specifics.path("fields"),amount,status.equals("PENDING"));
        }
        if(product!=null) {
            String category=product.path("category").asText("");
            List<String> amountFields=switch(category.toUpperCase(java.util.Locale.ROOT)) {
                case "CC" -> List.of("ccAnnualTurnover","ccCurrentStockValue","ccCurrentReceivables","ccCurrentPayables");
                case "DL" -> List.of("demandLoanSecurityValue");
                case "LAP" -> List.of("lapPropertyValue","lapApplicantContribution");
                case "AGRICULTURAL_GOLD_LOAN" -> List.of("agriGoldAppraisedValue");
                default -> List.of();
            };
            for(String key:amountFields) {
                BigDecimal value=number(specifics.path("fields"),key,false);
                if(value!=null && (value.stripTrailingZeros().scale()>0 || value.compareTo(new BigDecimal("99999999"))>0))
                    throw new IllegalArgumentException(key+" must be a whole number with at most 8 digits");
            }
        }
        if(product!=null && "AGRICULTURAL_GOLD_LOAN".equalsIgnoreCase(product.path("category").asText(""))) {
            JsonNode fields=specifics.path("fields");
            for(String key:List.of("agriGoldGrossWeightGrams","agriGoldStoneDeductionGrams","agriGoldNetWeightGrams")) {
                BigDecimal value=number(fields,key,false);
                if(value!=null && (fields.path(key).asText().trim().length()>7 || !fields.path(key).asText().trim().matches("[0-9]+(\\.[0-9]*)?|\\.[0-9]+")))
                    throw new IllegalArgumentException(key+" must be a non-negative weight with at most 7 characters");
            }
        }
        if(product!=null && "GOLD_LOAN".equalsIgnoreCase(product.path("category").asText(""))) {
            JsonNode fields=specifics.path("fields");
            BigDecimal gross=number(fields,"goldGrossWeightGrams",false);
            BigDecimal deduction=number(fields,"goldStoneDeductionGrams",false);
            BigDecimal goldRate=number(product,"goldRatePerGram",false);
            if("NO".equalsIgnoreCase(product.path("stoneDeductionApplicable").asText()) && deduction!=null && deduction.signum()>0)
                throw new IllegalArgumentException("Stone deduction is not allowed for this product");
            if(gross!=null && deduction!=null && deduction.compareTo(gross)>0)
                throw new IllegalArgumentException("Stone deduction cannot exceed gross gold weight");
            BigDecimal net=gross==null?null:gross.subtract(deduction==null?BigDecimal.ZERO:deduction);
            if(fields instanceof ObjectNode goldFields) {
                if(net==null)goldFields.remove("goldNetWeightGrams");
                else goldFields.put("goldNetWeightGrams",net);
            }
            if(net==null || net.signum()<=0 || goldRate==null || goldRate.signum()<=0) {
                if(fields instanceof ObjectNode goldFields)goldFields.remove("goldAppraisedValue");
                if(status.equals("PENDING"))throw new IllegalArgumentException("A positive net gold weight and product gold rate per gram are required to calculate the appraised value");
            } else if(fields instanceof ObjectNode goldFields) {
                BigDecimal appraisal=net.multiply(goldRate).setScale(2,java.math.RoundingMode.HALF_UP);
                if(appraisal.compareTo(new BigDecimal("999999999999999"))>0)
                    throw new IllegalArgumentException("Calculated gold appraised value exceeds the supported range");
                goldFields.put("goldAppraisedValue",appraisal);
            }
        }
        n.set("loanDetails",loan);
        for(String key:List.of("annualIncome","membershipMonths","yearsAtAddress"))number(customer,key,false);
        number(n.path("individualDetails"),"numberOfDependents",false);
        for(String key:List.of("grossMonthlyIncome","monthlyDeductions","variableIncome","otherIncome","otherMonthlyObligations","workExperience"))number(n.path("incomeEmployment"),key,false);
        if(product!=null) {
            BigDecimal maximumObligations=number(product,"maximumExistingObligations",false);
            BigDecimal obligations=number(n.path("incomeEmployment"),"otherMonthlyObligations",false);
            if(maximumObligations!=null && obligations!=null && obligations.compareTo(maximumObligations)>0)
                throw new IllegalArgumentException("Existing monthly obligations exceed the selected product's maximum");
        }
        JsonNode guarantors=n.path("guarantors");
        if(!guarantors.isMissingNode() && !guarantors.isArray())throw new IllegalArgumentException("guarantors must be an array");
        if(guarantors.isArray() && guarantors.size()>10)throw new IllegalArgumentException("A maximum of 10 guarantors can be added");
        if(guarantors.isArray())for(JsonNode guarantor:guarantors){
            text(guarantor,"name",300);number(guarantor,"annualIncome",false);
            String mobile=guarantor.path("mobile").asText("").trim();
            if(!mobile.isEmpty() && !mobile.matches("[0-9]{10}"))
                throw new IllegalArgumentException("Guarantor mobile number must contain exactly 10 digits");
        }
        if(product!=null) {
            JsonNode people=n.path("coApplicants");
            if("NO".equalsIgnoreCase(product.path("coApplicantAllowed").asText())
                && !"YES".equalsIgnoreCase(product.path("coBorrowerRequired").asText()) && !people.isEmpty())
                throw new IllegalArgumentException("The selected product does not allow co-applicants");
            if(status.equals("PENDING")) {
                if("YES".equalsIgnoreCase(product.path("coBorrowerRequired").asText()) && people.isEmpty())
                    throw new IllegalArgumentException("The selected product requires a co-applicant");
                BigDecimal configured=number(product,"numberOfGuarantors",false);
                int required=configured==null?0:configured.intValueExact();
                if("YES".equalsIgnoreCase(product.path("guarantorRequired").asText()))required=Math.max(1,required);
                if(required>10 || (guarantors.isArray()?guarantors.size():0)<required)
                    throw new IllegalArgumentException("The selected product requires "+required+" guarantor(s)");
            }
        }
        number(n.path("collateral"),"propertyValue",false);number(n.path("guarantor"),"annualIncome",false);
        LoanApplicationFinancials.validateLtv(n,product,amount,status.equals("PENDING"));
        LoanApplicationFinancials.storeLtv(n,product,amount);
        LocalDate applicationDate=date(n,"applicationDate");
        ZonedDateTime savedAt=ZonedDateTime.now(ZoneId.of("Asia/Kolkata"));
        if(applicationDate==null && current!=null)applicationDate=date(read(mapper,current.getConfigJson()),"applicationDate");
        if(applicationDate==null)applicationDate=savedAt.toLocalDate();
        n.put("applicationDate",applicationDate.toString());
        LoanApplicationFinancials.apply(n,loan,product,amount,tenure,status.equals("PENDING"));
        if(product!=null)documents.lockForLoanRequirementCheck();
        var mappedRequirements=product==null?List.<ObjectNode>of():ProductDocumentRequirements.apply(documents.loanRequirementsWithApproval(existing.getType(),productId,product.path("productCode").asText(""),loan.path("loanType").asText(),product,existing.getOrganisationConstitution()),product,mapper);
        if(status.equals("PENDING") && mappedRequirements.stream().anyMatch(item->item.path("approvalPending").asBoolean() && (item.path("mandatory").asBoolean() || !item.path("productMandatoryNames").isEmpty()) && (item.path("policyVersion").asInt()!=2 || documentPeople(n).stream().anyMatch(person->contains(item.path("applicantRoles"),person.role())))))
            throw new IllegalArgumentException("A document required for this loan is awaiting Document Master approval. Please approve or reject the document change before submitting the application.");
        var pendingRequirements=mappedRequirements.stream().filter(item->item.path("approvalPending").asBoolean()).toList();
        for(JsonNode descriptor:n.path("loanDocuments")) for(RequiredDocument item:requiredDocuments(pendingRequirements)) {
            String id=descriptor.path("documentMasterId").asText("");
            String name=descriptor.path("documentName").asText("");
            String type=descriptor.path("documentType").asText("");
            String rule=item.policy().path("productRequirement").asText("");
            if(id.equals(item.masterId()) || (id.isBlank() && (name.equalsIgnoreCase(item.name()) || type.equalsIgnoreCase(item.name()) || ProductDocumentRequirements.matches(rule,name) || ProductDocumentRequirements.matches(rule,type))))
                throw new IllegalArgumentException("This document is awaiting Document Master approval and cannot be uploaded yet.");
        }
        var requirements=mappedRequirements.stream().filter(item->!item.path("approvalPending").asBoolean()).map(item->{ObjectNode copy=item.deepCopy(); copy.remove("approvalPending"); return copy;}).toList();
        var existingFiles=current==null?List.<LoanApplicationFile>of():files.findByApplicationIdOrderByUploadedAtAsc(current.getId());
        if(current!=null)validateDocumentPersonContinuity(n,read(mapper,current.getConfigJson()),existingFiles);
        var prepared=validateUploads(n,uploads,existingFiles,requirements,status.equals("PENDING"));
        canonicalCustomerDocuments(n,customerId);
        LoanApplication row=current==null?new LoanApplication():current;
        if(current==null)row.setId(numbering.nextId(product==null?"":product.path("category").asText(),savedAt.toLocalDate()));
        row.setCustomerId(customerId);row.setCustomerName(existing.getDisplayName());
        row.setProductId(productId.isBlank()?null:productId);row.setProduct(productName);row.setBranch(branchId.isBlank()?null:branchId);row.setAmount(amount);
        row.setStatus(status);
        if(current==null){row.setCreatedAt(savedAt.toLocalDateTime());row.setCreatedBy(actor);}
        row.setUpdatedAt(savedAt.toLocalDateTime());row.setUpdatedBy(actor);
        n.put("applicationId",row.getId()).put("applicationDate",applicationDate.toString());
        n.remove(List.of("id","createdBy","createdAt","updatedBy","updatedAt","version","loanDocuments"));
        ObjectNode workflow=n.path("statusWorkflow").isObject()?object(n.path("statusWorkflow")):mapper.createObjectNode();
        workflow.put("status",status);n.set("statusWorkflow",workflow);
        // Keep the complete requirement snapshot for audit even when no files were needed.
        n.set("documentRequirements",mapper.valueToTree(requirements));
        row.setConfigJson(n.toString()); applications.saveAndFlush(row);
        List<DocumentStorageService.StoredObject> stored=new ArrayList<>();
        if(TransactionSynchronizationManager.isSynchronizationActive())TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization(){
            @Override public void afterCompletion(int outcome){if(outcome!=STATUS_COMMITTED)cleanup(stored);}
        });
        try {
            for(Prepared upload:prepared){
                LoanApplicationFile file=new LoanApplicationFile(); file.setId("LF-"+UUID.randomUUID());file.setApplicationId(row.getId());
                file.setDocumentMasterId(upload.masterId());file.setDocumentType(upload.type());file.setPersonReference(upload.personReference());file.setOriginalFileName(upload.file().name());file.setContentType(upload.file().contentType());file.setFileSize((long)upload.file().content().length);
                var object=storage.upload("loan-applications/"+row.getId()+"/"+file.getId(),upload.file().content(),upload.file().contentType());
                stored.add(object);file.setStorageObjectName(object.objectName());file.setStorageVersion(object.version());
                file.setUploadedAt(LocalDateTime.now());file.setUploadedBy(actor);files.save(file);
            }
            files.flush();
            return get(row.getId());
        }catch(RuntimeException ex){if(!TransactionSynchronizationManager.isSynchronizationActive())cleanup(stored);throw ex;}
    }
    private void validateCashCreditCustomer(Customer customer) {
        if ("Organisation".equalsIgnoreCase(customer.getType())) {
            if (customer.getIndustryType()==null || customer.getIndustryType().isBlank())
                throw new IllegalArgumentException("Record the organisation's business activity in Customer Details, then refresh customer details before submitting a Cash Credit application.");
            return;
        }
        if ("Individual".equalsIgnoreCase(customer.getType())) {
            String occupation=customer.getOccupationType();
            if (occupation==null || occupation.isBlank()) occupation=customer.getEmploymentType();
            if (occupation!=null && Set.of("self-employed","business owner","business").contains(occupation.trim().toLowerCase(Locale.ROOT))) return;
            throw new IllegalArgumentException("Cash Credit requires a self-employed individual or business owner. Update the employment type in Customer Details, then refresh customer details before submitting.");
        }
        throw new IllegalArgumentException("Unable to verify the customer type for Cash Credit. Update Customer Details, then refresh customer details before submitting.");
    }

    private void validateCashCreditDrawingPower(JsonNode product, JsonNode fields, BigDecimal requested, boolean submitting) {
        String basis=product.path("ccDrawingPowerBasis").asText("");
        boolean stock=com.los.common.CashCreditBasis.usesStock(basis);
        boolean receivables=com.los.common.CashCreditBasis.usesReceivables(basis);
        if (!stock && !receivables) {
            if (submitting && !com.los.common.CashCreditBasis.isBankAssessment(basis))
                throw new IllegalArgumentException("Cash-credit drawing power basis is missing or invalid; update the loan product.");
            return;
        }
        BigDecimal stockValue=stock?number(fields,"ccCurrentStockValue",false):null;
        BigDecimal debtValue=receivables?number(fields,"ccCurrentReceivables",false):null;
        boolean deductPayables=com.los.common.CashCreditBasis.deductsPayables(basis);
        BigDecimal payables=deductPayables?number(fields,"ccCurrentPayables",false):BigDecimal.ZERO;
        if (payables==null) {
            if (submitting) throw new IllegalArgumentException("Enter current trade payables; enter 0 if there are none.");
            return;
        }
        BigDecimal stockMargin=stock?number(product,"ccStockMarginPercent",false):null;
        BigDecimal debtMargin=receivables?number(product,"ccReceivableMarginPercent",false):null;
        BigDecimal maxAge=receivables?number(product,"ccMaxReceivableAgeDays",false):null;
        BigDecimal limit=number(product,"ccSanctionedLimit",false);
        boolean incomplete=(stock && (stockValue==null || stockMargin==null || stockMargin.compareTo(BigDecimal.valueOf(100))>0))
            || (receivables && (debtValue==null || debtMargin==null || debtMargin.compareTo(BigDecimal.valueOf(100))>0
                || maxAge==null || maxAge.signum()<=0))
            || limit==null || limit.signum()<=0;
        if (incomplete) {
            if (submitting) throw new IllegalArgumentException("Cannot calculate cash-credit drawing power. Check stock, receivables and the product terms.");
            return;
        }
        BigDecimal drawing=BigDecimal.ZERO;
        if(stock) drawing=drawing.add(stockValue.multiply(BigDecimal.valueOf(100).subtract(stockMargin)).movePointLeft(2));
        if(receivables) drawing=drawing.add(debtValue.multiply(BigDecimal.valueOf(100).subtract(debtMargin)).movePointLeft(2));
        drawing=drawing.subtract(payables).max(BigDecimal.ZERO);
        BigDecimal permissible=drawing.min(limit);
        if(requested!=null && requested.compareTo(permissible)>0)
            throw new IllegalArgumentException("Requested cash-credit limit exceeds the permissible drawing power of "+permissible.stripTrailingZeros().toPlainString()+".");
    }

    private void validatePeople(ObjectNode n,String primaryId) {
        JsonNode people=n.path("coApplicants");
        if(!people.isArray() || people.size()>6)throw new IllegalArgumentException("coApplicants must contain at most 6 people");
        Set<String> ids=new HashSet<>(Set.of(primaryId));
        for(JsonNode person:people){
            text(person,"name",300);date(person,"dob");
            BigDecimal share=number(person,"share",false);if(share!=null && share.compareTo(new BigDecimal("100"))>0)throw new IllegalArgumentException("Co-applicant share cannot exceed 100");
            number(person,"netMonthlyIncome",false);
            String id=person.path("customerId").asText("");
            if(!id.isBlank() && (!ids.add(id) || !customers.existsById(id)))throw new IllegalArgumentException("Co-applicant customer must exist and cannot be duplicated");
        }
    }
    private String customerBranchId(Customer customer) {
        String accountBranch=customer.getAccountBranchId();
        if(accountBranch!=null && !accountBranch.isBlank())return accountBranch.trim();
        String registered=customer.getRegisteredBranch();
        if(registered==null || registered.isBlank())return "";
        String label=registered.trim();
        var byId=branches.findByBranchIdIgnoreCase(label);
        if(byId.isPresent())return byId.get().getBranchId();
        var matches=branches.findAll().stream()
            .filter(branch->"Active".equalsIgnoreCase(branch.getStatus()))
            .filter(branch->{
                String name=branch.getBranchName();
                if(name==null || name.isBlank())
                    name="Head Office".equalsIgnoreCase(branch.getType())?"Head Office":branch.getBankName();
                return name!=null && name.trim().equalsIgnoreCase(label);
            }).toList();
        if(matches.size()!=1)throw new IllegalArgumentException("Customer registered branch is missing or ambiguous; set an account branch ID");
        return matches.get(0).getBranchId();
    }
    private void canonicalCustomerDocuments(ObjectNode n,String customerId) {
        var canonical=mapper.createArrayNode();
        JsonNode refs=n.path("customerDocuments");
        if(!refs.isArray())throw new IllegalArgumentException("customerDocuments must be an array");
        for(JsonNode ref:refs){
            var d=customerDocuments.findByIdAndCustomer_Id(text(ref,"documentId",50),customerId).orElseThrow(()->new IllegalArgumentException("Customer document does not belong to this customer"));
            ObjectNode doc=canonical.addObject();
            doc.put("documentId",d.getId()).put("documentType",d.getType()).put("originalFileName",d.getOriginalFileName()).put("contentType",d.getContentType()).put("status",d.getStatus()).put("uploadedBy",d.getUploadedBy()).put("verifiedBy",d.getVerifiedBy());
            doc.set("uploadedAt",mapper.valueToTree(d.getUploadedAt()));doc.set("verifiedAt",mapper.valueToTree(d.getVerifiedAt()));
        }
        n.set("customerDocuments",canonical);
    }
    private void validateProduct(JsonNode p,String branch,String customerType,BigDecimal amount,BigDecimal tenure,boolean submitting) {
        if(!branch.isBlank() && !eligibleValue(p.path("availabilityBranches"),branch) && !eligibleValue(p.path("availabilityBranches"),"ALL"))throw new IllegalArgumentException("Product is not available at the selected branch");
        if(!eligibleValue(p.path("customerType"),"ALL") && !eligibleValue(p.path("customerType"),customerType))throw new IllegalArgumentException("Product is not available for this customer type");
        LocalDate from=date(p,"effectiveFrom"),to=date(p,"effectiveTo"),today=LocalDate.now(ZoneId.of("Asia/Kolkata"));
        if((from!=null && today.isBefore(from)) || (to!=null && today.isAfter(to)))throw new IllegalArgumentException("Product is outside its effective dates");
        if(submitting){
            range(amount,p,"minimumAmount","maximumAmount","Loan amount");
            range(tenure,p,"minTenureMonths","maxTenureMonths","Tenure");
        } else {
            if(amount!=null && amount.signum()>0)range(amount,p,"minimumAmount","maximumAmount","Loan amount");
            if(tenure!=null && tenure.signum()>0)range(tenure,p,"minTenureMonths","maxTenureMonths","Tenure");
        }
    }
    private boolean eligibleValue(JsonNode values,String expected) {
        for(JsonNode value:values)if(value.asText("").trim().equalsIgnoreCase(expected.trim()))return true;
        return false;
    }
    private void range(BigDecimal value,JsonNode p,String min,String max,String label) {
        BigDecimal lower=number(p,min,false),upper=number(p,max,false);
        if(value!=null && ((lower!=null && value.compareTo(lower)<0) || (upper!=null && value.compareTo(upper)>0)))throw new IllegalArgumentException(label+" is outside the selected product's limits");
    }
    private record Prepared(LoanUploadValidator.Validated file,String masterId,String type,String personReference) {}
    private record RequiredDocument(String masterId,String category,String name,JsonNode policy) {}
    private List<RequiredDocument> requiredDocuments(List<ObjectNode> requirements) {
        List<RequiredDocument> items=new ArrayList<>();
        for(JsonNode requirement:requirements) {
            String id=requirement.path("id").asText();
            JsonNode assignments=requirement.path("documentTypeAssignments");
            if(assignments.isArray() && !assignments.isEmpty()) {
                for(JsonNode assignment:assignments)for(JsonNode name:assignment.path("documentNames"))
                    items.add(new RequiredDocument(id,assignment.path("documentType").asText(),name.asText(),documentPolicy(requirement,name.asText())));
            } else items.add(new RequiredDocument(id,requirement.path("documentType").asText(requirement.path("documentName").asText()),requirement.path("documentName").asText(),documentPolicy(requirement,requirement.path("documentName").asText())));
        }
        return items;
    }
    private JsonNode documentPolicy(JsonNode requirement,String name) {
        String productRule=requirement.path("productMandatoryNames").path(name).asText("");
        if(productRule.isEmpty())return requirement;
        ObjectNode policy=((ObjectNode)requirement).deepCopy();
        policy.put("mandatory",true).put("productRequirement",productRule);
        return policy;
    }
    private List<Prepared> validateUploads(ObjectNode n,List<MultipartFile> uploads,List<LoanApplicationFile> existingFiles,List<ObjectNode> requirements,boolean submitting) {
        JsonNode descriptors=n.path("loanDocuments");
        if((!descriptors.isMissingNode() && !descriptors.isArray()) || (descriptors.isArray()?descriptors.size():0)!=uploads.size()
            || uploads.size()+existingFiles.size()>20)throw new IllegalArgumentException("Document metadata must match the attached files (maximum 20)");
        long total=uploads.stream().mapToLong(MultipartFile::getSize).sum();
        if(total>LoanUploadValidator.MAX_COMBINED_BYTES)throw new IllegalArgumentException("Combined document size must not exceed 50 MB per submission");
        List<LoanUploadValidator.Validated> checkedFiles=new ArrayList<>();
        for(MultipartFile upload:uploads) {
            var file=LoanUploadValidator.validate(upload);
            for(var earlier:checkedFiles)if(com.los.documentStorage.DuplicateDocumentCheck.sameBytes(file.content(),earlier.content()))
                throw new IllegalArgumentException("This file has already been added to this loan application. Please select a different file.");
            checkedFiles.add(file);
        }
        List<RequiredDocument> required=requiredDocuments(requirements);
        if(submitting && required.stream().filter(item->item.policy().path("mandatory").asBoolean()).count()>20)
            throw new IllegalArgumentException("More than 20 mandatory loan documents are configured; contact an administrator");
        Map<RequiredDocument,Integer> counts=new HashMap<>();List<Prepared> result=new ArrayList<>();
        Map<RequiredDocument,List<PersonDocumentPolicy.Attachment>> personFiles=new HashMap<>();
        boolean personRules=required.stream().anyMatch(item->item.policy().path("policyVersion").asInt()==2);
        List<PersonDocumentPolicy.Person> people=personRules?documentPeople(n):List.of();
        if(submitting) {
            long minimumTotal=0;
            for(RequiredDocument item:required) {
                JsonNode policy=item.policy();
                if(policy.path("policyVersion").asInt()!=2)minimumTotal+=policy.path("mandatory").asBoolean()?1:0;
                else {
                    long persons=people.stream().filter(person->contains(policy.path("applicantRoles"),person.role())).count();
                    if(policy.path("mandatory").asBoolean())minimumTotal+=persons*Math.max(1,policy.path("minimumDocuments").asInt(0));
                }
            }
            if(minimumTotal>20)throw new IllegalArgumentException("Document requirements exceed the 20-file application limit; contact an administrator.");
        }
        for(LoanApplicationFile saved:existingFiles)for(RequiredDocument item:required)
            if(ProductDocumentRequirements.matches(item.policy().path("productRequirement").asText(""),saved.getDocumentType()) || (Objects.equals(item.masterId(),saved.getDocumentMasterId()) && item.name().equals(saved.getDocumentType()))) {
                if(!item.masterId().isBlank() && !Objects.equals(item.masterId(),saved.getDocumentMasterId())) {
                    String filename=Optional.ofNullable(saved.getOriginalFileName()).orElse("");
                    String extension=filename.contains(".")?filename.substring(filename.lastIndexOf('.')+1).toUpperCase(Locale.ROOT):"";
                    if(!contains(item.policy().path("allowedFileTypes"),extension) || saved.getFileSize()==null || saved.getFileSize()>item.policy().path("maxFileSizeMb").asDouble()*1024*1024)
                        throw new IllegalArgumentException(item.name()+": existing file format or size violates Document Master settings; replace the file.");
                }
                counts.merge(item,1,Integer::sum);
                if(item.policy().path("policyVersion").asInt()==2 && saved.getPersonReference()!=null && !saved.getPersonReference().isBlank())
                    personFiles.computeIfAbsent(item,key->new ArrayList<>()).add(new PersonDocumentPolicy.Attachment(saved.getPersonReference()));
            }
        for(int i=0;i<uploads.size();i++){
            JsonNode desc=descriptors.get(i);
            if(!desc.path("fileIndex").isIntegralNumber() || desc.path("fileIndex").asInt()!=i)throw new IllegalArgumentException("Document fileIndex does not match upload order");
            String type=text(desc,"documentType",200),masterId=desc.path("documentMasterId").asText("");
            RequiredDocument selected=null;
            if(!masterId.isBlank()) {
                String name=desc.path("documentName").asText("").trim();
                String submittedType=type;
                List<RequiredDocument> matches=required.stream().filter(item->item.masterId().equals(masterId)
                    && (name.isBlank()?item.name().equals(submittedType):item.name().equals(name) && item.category().equals(submittedType))).toList();
                if(matches.size()!=1)throw new IllegalArgumentException("Select a valid assigned document name and type for this application");
                selected=matches.get(0);
            }
            else {
                String name=desc.path("documentName").asText("").trim();
                String submittedType=type;
                selected=required.stream().filter(item->item.masterId().isBlank() && item.name().equals(name) && item.category().equals(submittedType)).findFirst().orElse(null);
                if(selected==null && !requirements.isEmpty())throw new IllegalArgumentException("Select a valid document requirement for each file");
            }
            var file=checkedFiles.get(i);
            String personReference=desc.path("personReference").asText("");
            for (LoanApplicationFile saved : existingFiles) {
                if (com.los.documentStorage.DuplicateDocumentCheck.matchesStored(storage,saved.getStorageObjectName(),saved.getStorageVersion(),saved.getFileSize(),file.content()))
                    throw new IllegalArgumentException("This file has already been added to this loan application. Please select a different file.");
            }
            if(selected!=null){
                type=selected.name();
                if(!contains(selected.policy().path("allowedFileTypes"),file.extension()) || file.content().length>selected.policy().path("maxFileSizeMb").asDouble()*1024*1024)throw new IllegalArgumentException(type+": file format or size violates Document Master settings");
                int count=counts.merge(selected,1,Integer::sum);
                if(selected.policy().path("policyVersion").asInt()==2) {
                    String person=text(desc,"personReference",80);
                    personFiles.computeIfAbsent(selected,key->new ArrayList<>()).add(new PersonDocumentPolicy.Attachment(person));
                } else if(count>1 && !selected.policy().path("multipleFilesAllowed").asBoolean())throw new IllegalArgumentException(type+": only one file is allowed");
            }
            result.add(new Prepared(file,masterId.isBlank()?null:masterId,type,personReference));
        }
        for(RequiredDocument item:required) {
            if(item.policy().path("policyVersion").asInt()==2)
                PersonDocumentPolicy.validate(item.name(),item.policy(),people,personFiles.getOrDefault(item,List.of()),submitting);
            else if(submitting && item.policy().path("mandatory").asBoolean() && !counts.containsKey(item))
                throw new IllegalArgumentException("Required loan document: "+item.name());
        }
        return result;
    }
    private List<PersonDocumentPolicy.Person> documentPeople(JsonNode application) {
        List<PersonDocumentPolicy.Person> people=new ArrayList<>();
        people.add(new PersonDocumentPolicy.Person("PRIMARY","Primary Applicant"));
        Set<String> references=new HashSet<>(); references.add("PRIMARY");
        for(var entry:Map.of("coApplicants","Co-applicant","guarantors","Guarantor").entrySet()) {
            for(JsonNode person:application.path(entry.getKey())) {
                String reference=text(person,"personReference",80);
                if(!references.add(reference))throw new IllegalArgumentException("Each applicant and guarantor must have a unique document identity");
                people.add(new PersonDocumentPolicy.Person(reference,entry.getValue()));
            }
        }
        return people;
    }
    private void validateDocumentPersonContinuity(JsonNode incoming,JsonNode previous,List<LoanApplicationFile> existingFiles) {
        Set<String> bound=new HashSet<>();
        for(LoanApplicationFile file:existingFiles)if(file.getPersonReference()!=null && !file.getPersonReference().isBlank())bound.add(file.getPersonReference());
        bound.remove("PRIMARY");
        Set<String> checked=new HashSet<>();
        for(String key:List.of("coApplicants","guarantors"))for(JsonNode old:previous.path(key)) {
            String ref=old.path("personReference").asText("");
            if(!bound.contains(ref))continue;
            if(!checked.add(ref))throw new IllegalArgumentException("An attached document has an ambiguous person identity.");
            JsonNode replacement=null;
            for(JsonNode next:incoming.path(key))if(ref.equals(next.path("personReference").asText(""))) { replacement=next;break; }
            if(replacement==null)throw new IllegalArgumentException("Remove the person's attached documents before removing or replacing that person.");
            String oldCustomer=old.path("customerId").asText("").trim();
            if(!oldCustomer.isEmpty()) {
                if(!oldCustomer.equals(replacement.path("customerId").asText("").trim()))throw new IllegalArgumentException("Remove attached documents before changing the linked customer.");
            } else if(!old.path("name").asText("").trim().equalsIgnoreCase(replacement.path("name").asText("").trim())
                || !old.path("mobile").asText("").trim().equals(replacement.path("mobile").asText("").trim()))
                throw new IllegalArgumentException("Remove attached documents before changing this person's identity.");
        }
        if(!checked.containsAll(bound))throw new IllegalArgumentException("An attached document has an unknown person identity. Remove or correct the document before continuing.");
    }
    public record Download(String name,String type,byte[] content) {}
    @Transactional(readOnly=true)
    public Download download(String applicationId,String fileId) {
        find(applicationId);
        var file=files.findByIdAndApplicationId(fileId,applicationId).orElseThrow(()->new OriginationException(HttpStatus.NOT_FOUND,"Loan document not found"));
        var content=storage.download(file.getStorageObjectName(),file.getStorageVersion());
        return new Download(file.getOriginalFileName(),file.getContentType(),content.content());
    }
    public ObjectNode deleteDocument(String applicationId,String fileId,String actor) {
        LoanApplication application=applications.findForEligibilityUpdate(applicationId)
            .orElseThrow(()->new OriginationException(HttpStatus.NOT_FOUND,"Loan application not found"));
        if(!Set.of("DRAFT","PENDING").contains(application.getStatus()))
            throw new IllegalArgumentException("Only draft or pending application documents can be deleted");
        var file=files.findByIdAndApplicationId(fileId,applicationId)
            .orElseThrow(()->new OriginationException(HttpStatus.NOT_FOUND,"Loan document not found"));
        storage.delete(file.getStorageObjectName(),file.getStorageVersion());
        files.delete(file);
        files.flush();
        application.setUpdatedAt(LocalDateTime.now(ZoneId.of("Asia/Kolkata")));
        application.setUpdatedBy(actor);
        applications.saveAndFlush(application);
        return get(applicationId);
    }
    private void cleanup(List<DocumentStorageService.StoredObject> stored){
        for(var object:stored)try{storage.delete(object.objectName(),object.version());}catch(RuntimeException ex){org.slf4j.LoggerFactory.getLogger(getClass()).error("Loan upload rollback cleanup failed; storage reconciliation required",ex);}
    }
    private LoanApplication find(String id){return applications.findById(id).orElseThrow(()->new OriginationException(HttpStatus.NOT_FOUND,"Loan application not found"));}
    private ObjectNode summary(LoanApplication row){
        ObjectNode n=mapper.createObjectNode();n.put("id",row.getId()).put("applicationId",row.getId()).put("customerId",row.getCustomerId()).put("customerName",row.getCustomerName()).put("product",row.getProduct()).put("amount",row.getAmount()).put("branch",row.getBranch()).put("status",row.getStatus()).put("updatedAt",row.getUpdatedAt().toString());
        if(row.getVersion()!=null)n.put("version",row.getVersion());return n;
    }
    private ObjectNode fileResponse(LoanApplicationFile f,JsonNode requirementSnapshot){
        ObjectNode n=mapper.createObjectNode();
        if(f.getPersonReference()!=null && !f.getPersonReference().isBlank())n.put("personReference",f.getPersonReference());
        n.put("id",f.getId()).put("documentMasterId",f.getDocumentMasterId()).put("documentType",f.getDocumentType())
            .put("documentName",f.getDocumentType()).put("originalFileName",f.getOriginalFileName()).put("contentType",f.getContentType())
            .put("sizeBytes",f.getFileSize()).put("uploadedAt",f.getUploadedAt().toString()).put("uploadedBy",f.getUploadedBy()).put("status","Pending");
        for(JsonNode requirement:requirementSnapshot) {
            if(!requirement.path("id").asText().equals(f.getDocumentMasterId()))continue;
            for(JsonNode assignment:requirement.path("documentTypeAssignments")) {
                if(contains(assignment.path("documentNames"),f.getDocumentType())) {
                    n.put("documentCategory",assignment.path("documentType").asText());
                    return n;
                }
            }
            if(requirement.hasNonNull("documentType"))n.put("documentCategory",requirement.path("documentType").asText());
            break;
        }
        return n;
    }
}
