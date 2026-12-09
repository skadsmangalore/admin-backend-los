package com.los.loanApplication;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.los.branchEntity.Branch;
import com.los.branchRepository.BranchRepository;
import com.los.customerEntity.Customer;
import com.los.customerRepository.CustomerRepository;
import com.los.customerRepository.CustomerDocumentRepository;
import com.los.documentMaster.*;
import com.los.documentStorage.DocumentStorageService;
import com.los.loanProductService.LoanProductService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockMakers;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import java.util.*;
import static org.mockito.Mockito.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class LoanApplicationServiceTest {
    final ObjectMapper mapper=new ObjectMapper().findAndRegisterModules();
    final LoanApplicationRepository applications=proxy(LoanApplicationRepository.class);
    final LoanApplicationFileRepository files=proxy(LoanApplicationFileRepository.class);
    final CustomerRepository customers=proxy(CustomerRepository.class);
    final CustomerDocumentRepository customerDocuments=proxy(CustomerDocumentRepository.class);
    final BranchRepository branches=proxy(BranchRepository.class);
    final LoanProductService products=proxy(LoanProductService.class);
    final DocumentMasterRepository masters=proxy(DocumentMasterRepository.class);
    final DocumentStorageService storage=proxy(DocumentStorageService.class);
    final DocumentMasterService documents=new DocumentMasterService(masters,files,mock(com.los.customerRepository.CustomerDocumentRepository.class),mapper);
    final LoanApplicationSequenceRepository sequences=proxy(LoanApplicationSequenceRepository.class);
    final LoanApplicationNumbering numbering=new LoanApplicationNumbering(sequences);
    final LoanApplicationService service=new LoanApplicationService(applications,files,customers,customerDocuments,branches,products,documents,storage,mapper,numbering);
    final Map<String,LoanApplication> saved=new HashMap<>();
    final Map<String,LoanApplicationSequence> counters=new HashMap<>();
    final List<LoanApplicationFile> savedFiles=new ArrayList<>();
    ObjectNode product;
    static <T>T proxy(Class<T> type){return mock(type,withSettings().mockMaker(MockMakers.PROXY));}
    @BeforeEach void setup() throws Exception {
        when(sequences.lockByLoanType(anyString())).thenAnswer(call->{
            String category=call.getArgument(0);
            return Optional.of(counters.computeIfAbsent(category,key->{
                var row=new LoanApplicationSequence();row.setLoanType(key);return row;
            }));
        });
        Customer c=new Customer();c.setId("C-TEST");c.setType("Organisation");c.setStatus("Active");c.setDisplayName("Test Organisation");c.setKycStatus("Verified");c.setAccountBranchId("HO-TEST");c.setIndustryType("Trading");c.setMonthlyNetIncome(new java.math.BigDecimal("50000"));c.setOrganisationAnnualRevenue(new java.math.BigDecimal("600000"));
        when(customers.findById("C-TEST")).thenReturn(Optional.of(c));
        Branch b=new Branch();b.setBranchId("HO-TEST");b.setStatus("Active");when(branches.findByBranchIdIgnoreCase("HO-TEST")).thenReturn(Optional.of(b));
        product=(ObjectNode)mapper.readTree("""
            {"id":"LP-TEST","productCode":"BP001","productName":"Business Product","categoryGroup":"BUSINESS_LOANS","category":"BUSINESS_LOAN","status":"APPROVED","secured":"NO",
             "availabilityBranches":["HO-TEST"],"customerType":["ALL"],"minimumAmount":"1000","maximumAmount":"1000000","minTenureMonths":"1","maxTenureMonths":"120"}
            """);
        product.put("ccDrawingPowerBasis", "Bank Assessment");
        when(products.get("LP-TEST")).thenReturn(product);when(products.list()).thenReturn(List.of(product));when(masters.findAllByOrderByDocumentNameAsc()).thenReturn(List.of());
        when(applications.saveAndFlush(any())).thenAnswer(call->{LoanApplication r=call.getArgument(0);r.setVersion(0L);saved.put(r.getId(),r);return r;});
        when(applications.findById(anyString())).thenAnswer(call->Optional.ofNullable(saved.get(call.getArgument(0))));
        when(applications.findForEligibilityUpdate(anyString())).thenAnswer(call->Optional.ofNullable(saved.get(call.getArgument(0))));
        when(files.save(any())).thenAnswer(call->{LoanApplicationFile f=call.getArgument(0);savedFiles.add(f);return f;});
        when(files.findByApplicationIdOrderByUploadedAtAsc(anyString())).thenAnswer(call->List.copyOf(savedFiles));
        when(files.findByIdAndApplicationId(anyString(),anyString())).thenAnswer(call->savedFiles.stream().filter(f->f.getId().equals(call.getArgument(0)) && f.getApplicationId().equals(call.getArgument(1))).findFirst());
        doAnswer(call->{savedFiles.remove(call.getArgument(0));return null;}).when(files).delete(any(LoanApplicationFile.class));
        when(storage.upload(anyString(),any(),anyString())).thenAnswer(call->new DocumentStorageService.StoredObject(call.getArgument(0),"v1"));
    }
    ObjectNode request() throws Exception {return (ObjectNode)mapper.readTree("""
        {"applicationId":"CLIENT-ID","applicationDate":"2026-10-13","status":"PENDING","createdBy":"untrusted",
         "customerDetails":{"customerId":"C-TEST","customerName":"Wrong name","customerType":"Individual","branchCode":"HO-TEST","kycStatus":"Verified"},
         "organisationDetails":{"keyPersons":[{"name":"Test Director"}]},"coApplicants":[],"customerDocuments":[],"loanDocuments":[],
         "loanDetails":{"loanProduct":"LP-TEST","loanAmount":100000,"tenureMonths":12,"interestRate":0,"purpose":"Equipment"},
         "incomeEmployment":{"grossMonthlyIncome":50000,"otherIncome":0},"collateral":{"propertyValue":0},
         "statusWorkflow":{"status":"APPROVED","remarks":"Notes"},"metadata":{"salesOfficerId":"S-1"}}
        """);}
    @Test void cashCreditChecksCurrentCustomerOccupationAndBusinessActivity() throws Exception {
        Customer customer=customers.findById("C-TEST").orElseThrow();
        product.put("category","CC");
        var input=request();
        customer.setIndustryType(null);
        assertTrue(assertThrows(IllegalArgumentException.class,()->service.create(input,List.of(),"admin")).getMessage().contains("business activity"));
        customer.setIndustryType("Trading");
        assertNotNull(service.create(input,List.of(),"admin"));
        customer.setType("Individual");customer.setAnnualIncome(new java.math.BigDecimal("600000"));
        customer.setOccupationType("Salaried");customer.setEmploymentType("Self-Employed");
        input.with("incomeEmployment").put("employmentType","Self-Employed");
        assertTrue(assertThrows(IllegalArgumentException.class,()->service.create(input,List.of(),"admin")).getMessage().contains("self-employed"));
        assertNotNull(service.create(input.deepCopy().put("status","DRAFT"),List.of(),"admin"));
        for (String occupation:List.of("Professional","Farmer / Agriculturist","Student")) {
            customer.setOccupationType(occupation);
            assertThrows(IllegalArgumentException.class,()->service.create(input,List.of(),"admin"));
        }
        for (String occupation:List.of("Self-Employed","Business Owner")) {
            customer.setOccupationType(occupation);
            assertNotNull(service.create(input,List.of(),"admin"));
        }
        customer.setKycStatus("Pending");
        assertTrue(assertThrows(IllegalArgumentException.class,()->service.create(input,List.of(),"admin")).getMessage().contains("KYC"));
        customer.setKycStatus("Verified"); customer.setOccupationType("Salaried");
        product.put("category","BUSINESS_LOAN");
        assertNotNull(service.create(input,List.of(),"admin"));
    }
    @Test void individualSubmissionRequiresPositiveIncomeFromCustomerRecord() throws Exception {
        Customer customer=customers.findById("C-TEST").orElseThrow();
        customer.setType("Individual");
        var input=request();
        input.with("customerDetails").put("annualIncome",500000);
        var missing=assertThrows(IllegalArgumentException.class,()->service.create(input,List.of(),"admin"));
        assertTrue(missing.getMessage().contains("annual income"));
        customer.setAnnualIncome(java.math.BigDecimal.ZERO);
        assertThrows(IllegalArgumentException.class,()->service.create(input,List.of(),"admin"));
        assertTrue(saved.isEmpty());
        customer.setAnnualIncome(new java.math.BigDecimal("360000"));
        input.with("customerDetails").put("annualIncome",0);
        var result=service.create(input,List.of(),"admin");
        assertEquals(360000,result.path("customerDetails").path("annualIncome").asInt());
    }
    @Test void educationLoanAllowsZeroApplicantIncomeButRetainsCoApplicantAndFoirRules() throws Exception {
        Customer customer=customers.findById("C-TEST").orElseThrow();
        customer.setType("Individual");
        customer.setAnnualIncome(java.math.BigDecimal.ZERO);
        customer.setMonthlyNetIncome(new java.math.BigDecimal("50000"));
        product.put("category","EDUCATION_LOAN").put("categoryGroup","RETAIL_LOANS")
            .put("coBorrowerRequired","YES").put("foirRequired","YES");
        var input=request();
        input.withArray("coApplicants").addObject().put("name","Parent").put("relationship","Parent")
            .put("incomeConsideredInEligibility",true).put("netMonthlyIncome",50000);
        var savedApplication=service.create(input,List.of(),"admin");
        assertEquals(0,savedApplication.path("customerDetails").path("annualIncome").asInt());
        assertEquals("Parent",savedApplication.path("coApplicants").get(0).path("relationship").asText());
        assertFalse(savedApplication.path("eligibility").path("foir").asText().isBlank());

        customer.setAnnualIncome(null);
        assertThrows(IllegalArgumentException.class,()->service.create(input,List.of(),"admin"));
        customer.setAnnualIncome(new java.math.BigDecimal("-1"));
        assertThrows(IllegalArgumentException.class,()->service.create(input,List.of(),"admin"));
        customer.setAnnualIncome(java.math.BigDecimal.ZERO);
        customer.setMonthlyNetIncome(java.math.BigDecimal.ZERO);
        input.with("incomeEmployment").put("grossMonthlyIncome",0);
        var zeroIncome=service.create(input,List.of(),"admin");
        assertEquals(0,zeroIncome.path("incomeEmployment").path("grossMonthlyIncome").asInt());
        assertEquals("16.7%",zeroIncome.path("eligibility").path("foir").asText());
        customer.setMonthlyNetIncome(null);
        assertTrue(assertThrows(IllegalArgumentException.class,()->service.create(input,List.of(),"admin")).getMessage().contains("monthly net income"));
        customer.setMonthlyNetIncome(java.math.BigDecimal.ZERO);
        var withoutParent=input.deepCopy(); withoutParent.putArray("coApplicants");
        assertTrue(assertThrows(IllegalArgumentException.class,()->service.create(withoutParent,List.of(),"admin")).getMessage().contains("co-applicant"));
        var noEligibleIncome=input.deepCopy();
        ((ObjectNode)noEligibleIncome.withArray("coApplicants").get(0)).put("incomeConsideredInEligibility",false);
        assertTrue(assertThrows(IllegalArgumentException.class,()->service.create(noEligibleIncome,List.of(),"admin")).getMessage().contains("income"));
        product.put("category","BUSINESS_LOAN").put("categoryGroup","BUSINESS_LOANS");
        customer.setAnnualIncome(new java.math.BigDecimal("360000"));
        assertTrue(assertThrows(IllegalArgumentException.class,()->service.create(input,List.of(),"admin")).getMessage().contains("monthly net income"));
        customer.setMonthlyNetIncome(new java.math.BigDecimal("50000"));
        input.with("incomeEmployment").put("grossMonthlyIncome",50000);
        customer.setAnnualIncome(java.math.BigDecimal.ZERO);
        assertTrue(assertThrows(IllegalArgumentException.class,()->service.create(input,List.of(),"admin")).getMessage().contains("annual income"));
    }
    @Test void individualCanSaveDraftUntilIncomeIsUpdated() throws Exception {
        Customer customer=customers.findById("C-TEST").orElseThrow();
        customer.setType("Individual");
        customer.setAnnualIncome(java.math.BigDecimal.ZERO);
        var input=request().put("status","DRAFT");
        var draft=service.create(input,List.of(),"admin");
        assertEquals("DRAFT",draft.path("status").asText());
        assertEquals(0,draft.path("customerDetails").path("annualIncome").asInt());
        var submit=draft.deepCopy().put("status","PENDING");
        assertThrows(IllegalArgumentException.class,()->service.update(draft.path("id").asText(),submit,List.of(),"admin"));
        customer.setAnnualIncome(new java.math.BigDecimal("200000"));
        var result=service.update(draft.path("id").asText(),submit,List.of(),"admin");
        assertEquals("PENDING",result.path("status").asText());
        assertEquals(200000,result.path("customerDetails").path("annualIncome").asInt());
    }
    @Test void monthlyIncomeMustBePositiveInTheCustomerRecordAndDisplayedApplication() throws Exception {
        Customer customer=customers.findById("C-TEST").orElseThrow();
        customer.setType("Individual");customer.setAnnualIncome(new java.math.BigDecimal("360000"));
        customer.setMonthlyNetIncome(java.math.BigDecimal.ZERO);
        var input=request();
        assertTrue(assertThrows(IllegalArgumentException.class,()->service.create(input,List.of(),"admin")).getMessage().contains("monthly net income"));
        assertEquals("DRAFT",service.create(input.deepCopy().put("status","DRAFT"),List.of(),"admin").path("status").asText());
        customer.setMonthlyNetIncome(new java.math.BigDecimal("30000"));
        input.with("incomeEmployment").put("grossMonthlyIncome",50000).put("monthlyDeductions",50000);
        assertTrue(assertThrows(IllegalArgumentException.class,()->service.create(input,List.of(),"admin")).getMessage().contains("monthly net income"));
        input.with("incomeEmployment").put("monthlyDeductions",20000);
        assertEquals("PENDING",service.create(input,List.of(),"admin").path("status").asText());
    }
    @Test void organisationSubmissionRequiresPositiveMonthlyRevenueAndAllowsDraft() throws Exception {
        Customer customer=customers.findById("C-TEST").orElseThrow();
        customer.setOrganisationAnnualRevenue(java.math.BigDecimal.ZERO);customer.setAnnualTurnover(java.math.BigDecimal.ZERO);
        var input=request();
        assertTrue(assertThrows(IllegalArgumentException.class,()->service.create(input,List.of(),"admin")).getMessage().contains("monthly business revenue"));
        assertEquals("DRAFT",service.create(input.deepCopy().put("status","DRAFT"),List.of(),"admin").path("status").asText());
        customer.setAnnualTurnover(new java.math.BigDecimal("600000"));
        input.with("incomeEmployment").put("grossMonthlyIncome",0);
        assertTrue(assertThrows(IllegalArgumentException.class,()->service.create(input,List.of(),"admin")).getMessage().contains("monthly business revenue"));
        input.with("incomeEmployment").put("grossMonthlyIncome",50000);
        assertEquals("PENDING",service.create(input,List.of(),"admin").path("status").asText());
    }
    @Test void pendingIndividualUpdateChecksCurrentIncome() throws Exception {
        Customer customer=customers.findById("C-TEST").orElseThrow();
        customer.setType("Individual");
        customer.setAnnualIncome(new java.math.BigDecimal("200000"));
        var created=service.create(request(),List.of(),"admin");
        customer.setAnnualIncome(java.math.BigDecimal.ZERO);
        assertThrows(IllegalArgumentException.class,()->service.update(created.path("id").asText(),created,List.of(),"admin"));
    }
    @Test void organisationDoesNotRequireIndividualAnnualIncome() throws Exception {
        Customer customer=customers.findById("C-TEST").orElseThrow();
        customer.setAnnualIncome(null);
        assertEquals("PENDING",service.create(request(),List.of(),"admin").path("status").asText());
    }
    @Test void lapCoApplicantsRequireJointOwnership() throws Exception {
        product.put("category","LAP");
        var input=request().put("status","DRAFT");
        input.with("loanDetails").with("productSpecificDetails").with("fields").put("lapOwnershipStatus","Sole owner");
        input.withArray("coApplicants").addObject().put("name","Co Applicant");
        var error=assertThrows(IllegalArgumentException.class,()->service.create(input,List.of(),"admin"));
        assertTrue(error.getMessage().contains("joint ownership"));
        input.with("loanDetails").with("productSpecificDetails").with("fields").put("lapOwnershipStatus","Joint owners");
        assertEquals(1,service.create(input,List.of(),"admin").path("coApplicants").size());
    }
    @Test void lapSubmissionRequiresAllThreeDocuments() throws Exception {
        product.put("category","LAP").put("lapEncumbranceCertificateRequired","YES").put("lapPropertyDocumentRequired","YES").put("lapTaxPaidReceiptRequired","YES");
        var input=request();
        input.with("loanDetails").with("productSpecificDetails").with("fields").put("lapSurveyNumber","SURVEY-1").put("lapSaleDate","2020-01-01");
        List<MockMultipartFile> uploads=new ArrayList<>();
        for(String name:List.of("Encumbrance Certificate","Property Document","Tax Paid Receipt")) {
            assertTrue(assertThrows(IllegalArgumentException.class,()->service.create(input,new ArrayList<>(uploads),"admin")).getMessage().contains(name));
            input.withArray("loanDocuments").addObject().put("documentMasterId","").put("documentType","Other").put("documentName",name).put("fileIndex",uploads.size());
            byte[] proof=com.los.documentStorage.DocumentTestFiles.pdf();
            byte[] distinct=Arrays.copyOf(proof,proof.length+uploads.size()); Arrays.fill(distinct,proof.length,distinct.length,(byte)' ');
            uploads.add(new MockMultipartFile("loanDocuments","proof.pdf","application/pdf",distinct));
        }
        assertEquals("PENDING",service.create(input,new ArrayList<>(uploads),"admin").path("status").asText());
    }
    @Test void lapSurveyAndSaleDateRequiredOnSubmissionAndDatesCannotBeFuture() throws Exception {
        product.put("category","LAP");
        var input=request();
        assertTrue(assertThrows(IllegalArgumentException.class,()->service.create(input,List.of(),"admin")).getMessage().contains("Survey"));
        var fields=input.with("loanDetails").with("productSpecificDetails").with("fields");
        fields.put("lapSurveyNumber","SURVEY-1");
        assertTrue(assertThrows(IllegalArgumentException.class,()->service.create(input,List.of(),"admin")).getMessage().contains("Sale Date"));
        fields.put("lapSaleDate","2020-02-30");
        assertThrows(IllegalArgumentException.class,()->service.create(input,List.of(),"admin"));
        fields.put("lapSaleDate",java.time.LocalDate.now(java.time.ZoneId.of("Asia/Kolkata")).plusDays(1).toString());
        assertThrows(IllegalArgumentException.class,()->service.create(input,List.of(),"admin"));
        fields.put("lapSaleDate","2020-01-01").put("lapValuationDate",java.time.LocalDate.now(java.time.ZoneId.of("Asia/Kolkata")).plusDays(1).toString());
        assertThrows(IllegalArgumentException.class,()->service.create(input,List.of(),"admin"));
        fields.put("lapValuationDate","2020-01-01");
        var result=service.create(input,List.of(),"admin");
        assertEquals("SURVEY-1",result.path("loanDetails").path("productSpecificDetails").path("fields").path("lapSurveyNumber").asText());
        assertEquals("2020-01-01",result.path("loanDetails").path("productSpecificDetails").path("fields").path("lapSaleDate").asText());
        assertEquals("DRAFT",service.create(request().put("status","DRAFT"),List.of(),"admin").path("status").asText());
    }
    @Test void longTermAgricultureSubsidySchemeComesFromSelectedProduct() throws Exception {
        product.put("category","LONG_TERM_AGRI_LOAN").put("categoryGroup","AGRICULTURAL_LOANS")
            .put("longTermAgriSubsidyApplicable","YES").put("longTermAgriSubsidyScheme","Capital Investment Subsidy");
        var input=request();
        var created=service.create(input,List.of(),"admin");
        var id=created.path("id").asText();
        assertEquals("Yes",created.path("loanDetails").path("productSpecificDetails").path("fields").path("longTermAgriSubsidyExpected").asText());
        assertEquals("Capital Investment Subsidy",service.get(id).path("loanDetails").path("productSpecificDetails")
            .path("fields").path("longTermAgriSubsidyScheme").asText());
        var update=service.get(id);
        update.with("loanDetails").with("productSpecificDetails").with("fields")
            .put("longTermAgriSubsidyScheme","Different scheme");
        assertTrue(assertThrows(IllegalArgumentException.class,()->service.update(id,update,List.of(),"admin"))
            .getMessage().contains("Subsidy scheme must match"));
        update.with("loanDetails").with("productSpecificDetails").with("fields")
            .put("longTermAgriSubsidyScheme","capital investment subsidy");
        assertEquals("Capital Investment Subsidy",service.update(id,update,List.of(),"admin").path("loanDetails")
            .path("productSpecificDetails").path("fields").path("longTermAgriSubsidyScheme").asText());
    }

    @Test void noSubsidyProductSetsNoAndClearsPreviousSchemeOnCreateAndUpdate() throws Exception {
        product.put("category","LONG_TERM_AGRI_LOAN").put("longTermAgriSubsidyApplicable","NO")
            .put("longTermAgriSubsidyScheme","Stale product scheme");
        var input=request();
        input.with("loanDetails").with("productSpecificDetails").with("fields")
            .put("longTermAgriSubsidyExpected","Yes").put("longTermAgriSubsidyScheme","Previous reference");
        var created=service.create(input,List.of(),"admin");
        var id=created.path("id").asText();
        var values=service.get(id).path("loanDetails").path("productSpecificDetails").path("fields");
        assertEquals("No",values.path("longTermAgriSubsidyExpected").asText());
        assertEquals("",values.path("longTermAgriSubsidyScheme").asText());
        var update=created.deepCopy();
        update.with("loanDetails").with("productSpecificDetails").with("fields")
            .put("longTermAgriSubsidyExpected","Yes").put("longTermAgriSubsidyScheme","Another reference");
        var saved=service.update(id,update,List.of(),"admin").path("loanDetails").path("productSpecificDetails").path("fields");
        assertEquals("No",saved.path("longTermAgriSubsidyExpected").asText());
        assertEquals("",saved.path("longTermAgriSubsidyScheme").asText());
    }

    @Test void manualSubsidyReferenceIsPreservedWhenProductHasNoConfiguredScheme() throws Exception {
        product.put("category","LONG_TERM_AGRI_LOAN").put("longTermAgriSubsidyApplicable","YES");
        var input=request();
        input.with("loanDetails").with("productSpecificDetails").with("fields").put("longTermAgriSubsidyScheme","Manual reference");
        var created=service.create(input,List.of(),"admin");
        assertEquals("Manual reference",created.path("loanDetails").path("productSpecificDetails").path("fields").path("longTermAgriSubsidyScheme").asText());
    }
    @Test void alliedApplicationUsesConfiguredSubtypeAndUnitOnCreateAndUpdate() throws Exception {
        product.put("category","ALLIED_AGRICULTURE_LOANS").put("categoryGroup","AGRICULTURAL_LOANS")
            .put("alliedActivitySubType","Milk Production & Cattle Rearing").put("alliedUnitType","Animal");
        var created=service.create(request(),List.of(),"admin");
        var id=created.path("id").asText();
        var values=service.get(id).path("loanDetails").path("productSpecificDetails").path("fields");
        assertEquals("Milk Production & Cattle Rearing",values.path("alliedActivitySubType").asText());
        assertEquals("Animal",values.path("alliedUnitType").asText());
        var update=service.get(id);
        update.with("loanDetails").with("productSpecificDetails").with("fields").put("alliedUnitType","Bird");
        assertTrue(assertThrows(IllegalArgumentException.class,()->service.update(id,update,List.of(),"admin"))
            .getMessage().contains("alliedUnitType"));
        update.with("loanDetails").with("productSpecificDetails").with("fields").put("alliedUnitType","animal");
        assertEquals("Animal",service.update(id,update,List.of(),"admin").path("loanDetails").path("productSpecificDetails")
            .path("fields").path("alliedUnitType").asText());
    }
    @Test void alliedApplicationKeepsManualValuesWhenProductHasNoConfiguredValues() throws Exception {
        product.put("category","ALLIED_AGRICULTURE_LOANS");
        var input=request();
        input.with("loanDetails").with("productSpecificDetails").with("fields")
            .put("alliedActivitySubType","Local activity").put("alliedUnitType","Shed");
        var values=service.create(input,List.of(),"admin").path("loanDetails").path("productSpecificDetails").path("fields");
        assertEquals("Local activity",values.path("alliedActivitySubType").asText());
        assertEquals("Shed",values.path("alliedUnitType").asText());
    }
    @Test void businessVintageUsesOrganisationIncorporationDateOnCreateAndUpdate() throws Exception {
        Customer customer=customers.findById("C-TEST").orElseThrow();
        var today=java.time.LocalDate.now(java.time.ZoneId.of("Asia/Kolkata"));
        customer.setDob(today.minusMonths(14));
        var input=request();
        input.with("loanDetails").with("productSpecificDetails").with("fields").put("businessYearsInOperation",99);
        var created=service.create(input,List.of(),"admin");
        var savedYears=created.path("loanDetails").path("productSpecificDetails").path("fields").path("businessYearsInOperation").decimalValue();
        assertEquals(0,new java.math.BigDecimal("1.166666").compareTo(savedYears));
        customer.setDob(today.minusMonths(26));
        var updated=service.update(created.path("id").asText(),created,List.of(),"admin");
        assertEquals(0,new java.math.BigDecimal("2.166666").compareTo(updated.path("loanDetails").path("productSpecificDetails").path("fields").path("businessYearsInOperation").decimalValue()));
    }
    @Test void organisationApplicationUsesCurrentCustomerIncorporationDate() throws Exception {
        var today=java.time.LocalDate.now(java.time.ZoneId.of("Asia/Kolkata"));
        var customer=customers.findById("C-TEST").orElseThrow();
        customer.setDob(today.minusYears(2));
        var input=request();
        input.with("customerDetails").put("dob","2000-01-01");
        var created=service.create(input,List.of(),"admin");
        assertEquals(customer.getDob().toString(),created.path("customerDetails").path("dob").asText());
        customer.setDob(today.minusYears(3));
        var updated=service.update(created.path("id").asText(),created,List.of(),"admin");
        assertEquals(customer.getDob().toString(),updated.path("customerDetails").path("dob").asText());
    }
    @Test void missingOrganisationIncorporationDateDoesNotKeepUntrustedVintage() throws Exception {
        var input=request();
        input.with("loanDetails").with("productSpecificDetails").with("fields").put("businessYearsInOperation",99);
        var created=service.create(input,List.of(),"admin");
        assertTrue(created.path("loanDetails").path("productSpecificDetails").path("fields").path("businessYearsInOperation").isMissingNode());
    }
    @Test void businessVintageIsAddedWhenClientOmitsProductFields() throws Exception {
        var today=java.time.LocalDate.now(java.time.ZoneId.of("Asia/Kolkata"));
        customers.findById("C-TEST").orElseThrow().setDob(today.minusYears(2));
        var created=service.create(request(),List.of(),"admin");
        assertEquals(2,created.path("loanDetails").path("productSpecificDetails").path("fields").path("businessYearsInOperation").asInt());
    }
    @Test void msmeVintageIsDerivedFromOrganisationOnCreateAndUpdate() throws Exception {
        product.put("category","MSME_LOAN").put("businessVintageYears",1);
        var today=java.time.LocalDate.now(java.time.ZoneId.of("Asia/Kolkata"));
        var customer=customers.findById("C-TEST").orElseThrow();
        customer.setDob(today.minusMonths(14));
        var input=request();
        input.with("loanDetails").with("productSpecificDetails").with("fields").put("msmeYearsInOperation",99);
        var created=service.create(input,List.of(),"admin");
        assertEquals(0,new java.math.BigDecimal("1.166666").compareTo(created.path("loanDetails").path("productSpecificDetails").path("fields").path("msmeYearsInOperation").decimalValue()));
        customer.setDob(today.minusMonths(26));
        var updated=service.update(created.path("id").asText(),created,List.of(),"admin");
        assertEquals(0,new java.math.BigDecimal("2.166666").compareTo(updated.path("loanDetails").path("productSpecificDetails").path("fields").path("msmeYearsInOperation").decimalValue()));
    }
    @Test void msmeUdyamRegistrationNumberRetainsLettersAndHyphensOnCreateAndUpdate() throws Exception {
        product.put("category", "MSME_LOAN");
        var input = request();
        input.with("loanDetails").with("productSpecificDetails").with("fields")
            .put("msmeUdyamRegistrationNumber", "UDYAM-KA-01-1234567");
        var created = service.create(input, List.of(), "admin");
        var id = created.path("id").asText();
        var loaded = service.get(id);
        assertEquals("UDYAM-KA-01-1234567", loaded.path("loanDetails").path("productSpecificDetails")
            .path("fields").path("msmeUdyamRegistrationNumber").asText());
        loaded.with("loanDetails").with("productSpecificDetails").with("fields")
            .put("msmeUdyamRegistrationNumber", "UDYAM-MH-02-7654321");
        service.update(id, loaded, List.of(), "admin");
        assertEquals("UDYAM-MH-02-7654321", service.get(id).path("loanDetails").path("productSpecificDetails")
            .path("fields").path("msmeUdyamRegistrationNumber").asText());
    }
    @Test void msmeVintageMinimumCannotBeBypassedAndMissingDateRequiresUpdate() throws Exception {
        product.put("category","MSME_LOAN").put("businessVintageYears",2);
        var today=java.time.LocalDate.now(java.time.ZoneId.of("Asia/Kolkata"));
        var customer=customers.findById("C-TEST").orElseThrow();
        customer.setDob(today.minusMonths(23));
        var input=request();
        input.with("loanDetails").with("productSpecificDetails").with("fields").put("msmeYearsInOperation",99);
        assertTrue(assertThrows(IllegalArgumentException.class,()->service.create(input,List.of(),"admin")).getMessage().contains("at least 2 years"));
        customer.setDob(null);
        assertTrue(assertThrows(IllegalArgumentException.class,()->service.create(input,List.of(),"admin")).getMessage().contains("years in operation"));
        customer.setDob(today.minusMonths(24));
        assertEquals(2,service.create(input,List.of(),"admin").path("loanDetails").path("productSpecificDetails").path("fields").path("msmeYearsInOperation").asInt());
    }
    @Test void msmeVintageHandlesFutureDateAndDraftWithoutCustomerDate() throws Exception {
        product.put("category","MSME_LOAN").put("businessVintageYears",2);
        var customer=customers.findById("C-TEST").orElseThrow();
        customer.setDob(java.time.LocalDate.now(java.time.ZoneId.of("Asia/Kolkata")).plusDays(1));
        var input=request();
        input.with("loanDetails").with("productSpecificDetails").with("fields").put("msmeYearsInOperation",99);
        assertTrue(assertThrows(IllegalArgumentException.class,()->service.create(input,List.of(),"admin")).getMessage().contains("years in operation"));
        var draft=service.create(input.put("status","DRAFT"),List.of(),"admin");
        assertTrue(draft.path("loanDetails").path("productSpecificDetails").path("fields").path("msmeYearsInOperation").isMissingNode());
    }
    @Test void individualMsmeApplicantUsesEnteredBusinessVintage() throws Exception {
        product.put("category","MSME_LOAN").put("businessVintageYears",2);
        var customer=customers.findById("C-TEST").orElseThrow();
        customer.setType("Individual"); customer.setAnnualIncome(new java.math.BigDecimal("360000"));
        var input=request();
        var fields=input.with("loanDetails").with("productSpecificDetails").with("fields");
        fields.put("msmeYearsInOperation",1);
        assertTrue(assertThrows(IllegalArgumentException.class,()->service.create(input,List.of(),"admin")).getMessage().contains("at least 2 years"));
        fields.put("msmeYearsInOperation",2);
        assertEquals(2,service.create(input,List.of(),"admin").path("loanDetails").path("productSpecificDetails").path("fields").path("msmeYearsInOperation").asInt());
    }
    @Test void allBusinessCategoryLoansDeriveOrganisationVintage() throws Exception {
        var today=java.time.LocalDate.now(java.time.ZoneId.of("Asia/Kolkata"));
        var customer=customers.findById("C-TEST").orElseThrow();
        customer.setDob(today.minusMonths(14));
        for(String category:List.of("BUSINESS_LOAN","MSME_LOAN","WORKING_CAPITAL_LOAN","TERM_LOAN")) {
            product.put("category",category).put("categoryGroup","BUSINESS_LOANS");
            var input=request();
            var key="MSME_LOAN".equals(category)?"msmeYearsInOperation":"businessYearsInOperation";
            input.with("loanDetails").with("productSpecificDetails").with("fields").put(key,99);
            var created=service.create(input,List.of(),"admin");
            assertEquals(0,new java.math.BigDecimal("1.166666").compareTo(created.path("loanDetails").path("productSpecificDetails").path("fields").path(key).decimalValue()),category);
        }
    }
    @Test void nonBusinessCategoryDoesNotAddBusinessVintage() throws Exception {
        product.put("category","PERSONAL_LOAN").put("categoryGroup","RETAIL_LOANS");
        customers.findById("C-TEST").orElseThrow().setDob(java.time.LocalDate.now().minusYears(2));
        var created=service.create(request(),List.of(),"admin");
        assertTrue(created.path("loanDetails").path("productSpecificDetails").path("fields").path("businessYearsInOperation").isMissingNode());
    }
    @Test void businessLoanEnforcesProductMinimumVintageOnBackend() throws Exception {
        product.put("businessVintageYears",2);
        var customer=customers.findById("C-TEST").orElseThrow();
        var today=java.time.LocalDate.now(java.time.ZoneId.of("Asia/Kolkata"));
        customer.setDob(today.minusMonths(23));
        var input=request();
        input.with("loanDetails").with("productSpecificDetails").with("fields").put("businessYearsInOperation",99);
        assertTrue(assertThrows(IllegalArgumentException.class,()->service.create(input,List.of(),"admin")).getMessage().contains("at least 2 years"));
        customer.setDob(today.minusMonths(24));
        assertEquals(2,service.create(input,List.of(),"admin").path("loanDetails").path("productSpecificDetails").path("fields").path("businessYearsInOperation").asInt());
    }
    @Test void payloadRoundTripAndServerOwnedAudit() throws Exception {
        var r=service.create(request(),List.of(),"admin");
        assertTrue(r.path("id").asText().matches("APP-BL-[0-9]{8}-00001"));assertEquals("admin",r.path("createdBy").asText());
        assertEquals("PENDING",r.path("statusWorkflow").path("status").asText());assertEquals("Verified",r.path("customerDetails").path("kycStatus").asText());
        assertEquals("Test Organisation",r.path("customerName").asText());assertEquals(0,r.path("incomeEmployment").path("otherIncome").intValue());
        assertEquals("Test Director",r.path("organisationDetails").path("keyPersons").get(0).path("name").asText());assertEquals("S-1",r.path("metadata").path("salesOfficerId").asText());
        assertEquals(r,service.get(r.path("id").asText()));assertEquals("LP-TEST",r.path("productSnapshot").path("id").asText());
    }
    @Test void verifiedIndividualAndOrganisationApplicationsRoundTrip() throws Exception {
        var customer=customers.findById("C-TEST").orElseThrow();
        for(String type:List.of("Individual","Organisation")) {
            customer.setType(type);
            customer.setDisplayName(type+" Test");
            customer.setAnnualIncome("Individual".equals(type)?new java.math.BigDecimal("200000"):null);
            customer.setAadhaar("Individual".equals(type)?"123456789012":null);
            var created=service.create(request(),List.of(),"admin");
            var loaded=service.get(created.path("id").asText());
            assertEquals(type,loaded.path("customerDetails").path("customerType").asText());
            assertEquals(type+" Test",loaded.path("customerDetails").path("customerName").asText());
            assertEquals("PENDING",loaded.path("status").asText());
        }
    }
    @Test void pushedLoanSelectionKeepsProductMasterGroupAndType() throws Exception {
        product.put("productCode","PL001").put("productName","Personal Plan").put("categoryGroup","RETAIL_LOANS").put("category","PERSONAL_LOAN");
        var input=request();((ObjectNode)input.path("loanDetails")).put("loanCategory","RETAIL_LOANS").put("loanType","PERSONAL_LOAN");
        var result=service.create(input,List.of(),"admin");
        assertEquals("RETAIL_LOANS",result.path("loanDetails").path("loanCategory").asText());
        assertEquals("PERSONAL_LOAN",result.path("loanDetails").path("loanType").asText());
        assertEquals("LP-TEST",result.path("loanDetails").path("loanProduct").asText());
        assertEquals("Personal Plan",result.path("product").asText());
    }
    @Test void productEligibilityMatchesFrontendCasingAndWhitespace() throws Exception {
        product.put("status","approved");
        product.putArray("availabilityBranches").add(" ho-test ");
        product.putArray("customerType").add(" ORGANISATION ");
        var result=service.create(request(),List.of(),"admin");
        assertEquals("LP-TEST",result.path("loanDetails").path("loanProduct").asText());
    }
    @Test void disabledProductCannotStartANewApplication() throws Exception {
        product.put("isEnabled", false);
        var error = assertThrows(IllegalArgumentException.class,
            () -> service.create(request(), List.of(), "admin"));
        assertTrue(error.getMessage().contains("disabled"));
    }
    @Test void frontendProductNameAndCodeResolveToServerProductId() throws Exception {
        var input=request();var loan=(ObjectNode)input.path("loanDetails");
        loan.put("loanCategory","BUSINESS_LOANS").put("loanType","BUSINESS_LOAN").put("loanProduct","Business Product");
        loan.with("productSpecificDetails").put("productCode","BP001").put("productName","Business Product");
        var result=service.create(input,List.of(),"admin");
        assertEquals("LP-TEST",result.path("loanDetails").path("loanProduct").asText());
        assertEquals("LP-TEST",result.path("productSnapshot").path("id").asText());
        assertEquals("Business Product",result.path("loanDetails").path("productSpecificDetails").path("productName").asText());
    }
    @Test void pendingApplicationRequiresCurrentCustomerKycVerification() throws Exception {
        customers.findById("C-TEST").orElseThrow().setKycStatus("In Review");
        var ex=assertThrows(IllegalArgumentException.class,()->service.create(request(),List.of(),"admin"));
        assertTrue(ex.getMessage().contains("KYC"));
        assertEquals("DRAFT",service.create(request().put("status","DRAFT"),List.of(),"admin").path("status").asText());
    }
    @Test void inactiveCustomerCannotCreateOrUpdateLoanApplications() throws Exception {
        var customer=customers.findById("C-TEST").orElseThrow();
        customer.setStatus("Inactive");
        for(String status:List.of("DRAFT","PENDING")) {
            var error=assertThrows(IllegalArgumentException.class,()->service.create(request().put("status",status),List.of(),"admin"));
            assertTrue(error.getMessage().toLowerCase().contains("inactive"));
        }
        customer.setStatus("Active");
        var draft=service.create(request().put("status","DRAFT"),List.of(),"admin");
        customer.setStatus("Inactive");
        var update=request().put("status","DRAFT").put("applicationId",draft.path("id").asText());
        var error=assertThrows(IllegalArgumentException.class,()->service.update(draft.path("id").asText(),update,List.of(),"admin"));
        assertTrue(error.getMessage().toLowerCase().contains("inactive"));
    }
    @Test void organisationMonthlyLoanPaymentsFromCustomerAreIncludedInFoir() throws Exception {
        customers.findById("C-TEST").orElseThrow().setOrganisationExistingDebt(new java.math.BigDecimal("20000"));
        product.put("category","MSME_LOAN").put("interestRate",8).put("foirRequired","YES");
        var input=request();
        input.with("loanDetails").put("loanAmount",500000).put("tenureMonths",48).put("interestRate",8);
        input.with("incomeEmployment").put("grossMonthlyIncome",16667).put("otherMonthlyObligations",0);
        var saved=service.create(input.put("status","DRAFT"),List.of(),"admin");
        assertEquals(20000,saved.path("incomeEmployment").path("otherMonthlyObligations").asInt());
        assertEquals("193.2%",saved.path("eligibility").path("foir").asText());
    }
    @Test void organisationRoundedMonthlyRevenueIsSavedAndUsedForFoir() throws Exception {
        product.put("category","MSME_LOAN").put("interestRate",8).put("foirRequired","YES");
        var input=request();
        input.with("loanDetails").put("loanAmount",200000).put("tenureMonths",12).put("interestRate",8);
        input.with("incomeEmployment").put("grossMonthlyIncome",16667).put("otherMonthlyObligations",0);
        var created=service.create(input.put("status","DRAFT"),List.of(),"admin");
        var loaded=service.get(created.path("id").asText());
        assertEquals(16667,loaded.path("incomeEmployment").path("grossMonthlyIncome").asInt());
        assertEquals("104.4%",loaded.path("eligibility").path("foir").asText());
    }
    @Test void backendRecalculatesFlatLoanFiguresAndRejectsChangedProductRate() throws Exception {
        product.put("interestRateType","Fixed").put("interestRate",10).put("foirRequired","YES");
        var input=request();var loan=(ObjectNode)input.path("loanDetails");
        loan.put("loanAmount",12000).put("tenureMonths",12).put("interestRate",10).put("calculationMethod","Flat")
            .put("estimatedEmi",1).put("totalInterest",1).put("totalPayable",1);
        input.with("eligibility").put("foir","99%").put("eligibleLoanAmount",1);
        var result=service.create(input,List.of(),"admin");
        assertEquals(1100,result.path("loanDetails").path("estimatedEmi").asInt());
        assertEquals(1200,result.path("loanDetails").path("totalInterest").asInt());
        assertEquals(13200,result.path("loanDetails").path("totalPayable").asInt());
        assertEquals("2.2%",result.path("eligibility").path("foir").asText());
        assertTrue(result.path("eligibility").path("eligibleLoanAmount").asInt()>1);
        loan.put("interestRate",5);
        assertThrows(IllegalArgumentException.class,()->service.create(input,List.of(),"admin"));
    }
    @Test void zeroRateEstimatedEmiIncludesPrincipalAndFoir() throws Exception {
        product.put("interestRate",0).put("foirRequired","YES");
        var input=request();
        input.with("loanDetails").put("loanAmount",12000).put("tenureMonths",12)
            .put("estimatedEmi",500).put("totalPayable",0);
        input.with("incomeEmployment").put("grossMonthlyIncome",20000).put("otherMonthlyObligations",500);
        var result=service.create(input,List.of(),"admin");
        assertEquals(1000,result.path("loanDetails").path("estimatedEmi").asInt());
        assertEquals(0,result.path("loanDetails").path("totalInterest").asInt());
        assertEquals(12000,result.path("loanDetails").path("totalPayable").asInt());
        assertEquals("7.5%",result.path("eligibility").path("foir").asText());
        assertEquals(1000000,result.path("eligibility").path("eligibleLoanAmount").asInt());
    }
    @Test void productWithoutFoirUsesConfiguredLimitsAndNotIncome() throws Exception {
        product.put("foirRequired","NO").put("maximumFoir",50);
        var input=request();
        input.with("eligibility").put("foir","99%").put("eligibleLoanAmount",999999);
        var result=service.create(input,List.of(),"admin");
        assertEquals("0%",result.path("eligibility").path("foir").asText());
        assertEquals(1000000,result.path("eligibility").path("eligibleLoanAmount").asInt());
        assertEquals(8333,result.path("loanDetails").path("estimatedEmi").asInt());
    }
    @Test void requiredFoirUsesExistingObligationsAndProposedEmi() throws Exception {
        product.put("foirRequired","YES");
        var input=request();
        input.with("loanDetails").put("loanAmount",12000).put("tenureMonths",12);
        input.with("incomeEmployment").put("grossMonthlyIncome",20000).put("otherMonthlyObligations",5000);
        input.with("eligibility").put("foir","0%");
        var result=service.create(input,List.of(),"admin");
        assertEquals("30.0%",result.path("eligibility").path("foir").asText());
        assertEquals(1000000,result.path("eligibility").path("eligibleLoanAmount").asInt());
        assertEquals("30.0%",service.get(result.path("id").asText()).path("eligibility").path("foir").asText());
    }
    @Test void requiredFoirReportsRatioWithoutProductThreshold() throws Exception {
        product.put("foirRequired","YES");
        var input=request();
        input.with("loanDetails").put("loanAmount",12000).put("tenureMonths",12);
        input.with("incomeEmployment").put("grossMonthlyIncome",20000).put("otherMonthlyObligations",5020);
        var result=service.create(input,List.of(),"admin");
        assertEquals("30.1%",result.path("eligibility").path("foir").asText());
        assertEquals(1000000,result.path("eligibility").path("eligibleLoanAmount").asInt());
    }
    @Test void requiredFoirAboveFiftyIsBlockedOnlyWhenSubmitting() throws Exception {
        product.put("foirRequired","YES");
        var input=request();
        input.with("loanDetails").put("loanAmount",12000).put("tenureMonths",12);
        input.with("incomeEmployment").put("grossMonthlyIncome",20000).put("otherMonthlyObligations",9020);
        var error=assertThrows(IllegalArgumentException.class,()->service.create(input,List.of(),"admin"));
        assertTrue(error.getMessage().contains("50%"));
        var draft=service.create(input.put("status","DRAFT"),List.of(),"admin");
        assertEquals("50.1%",draft.path("eligibility").path("foir").asText());
        input.with("incomeEmployment").put("otherMonthlyObligations",9000);
        assertEquals("50.0%",service.create(input.put("status","PENDING"),List.of(),"admin").path("eligibility").path("foir").asText());
        product.put("foirRequired","NO");
        input.with("incomeEmployment").put("otherMonthlyObligations",15000);
        assertEquals("0%",service.create(input,List.of(),"admin").path("eligibility").path("foir").asText());
    }
    @Test void requiredFoirWithoutApplicableEmiCannotBeSubmitted() throws Exception {
        product.put("foirRequired","YES").put("emiStartRule","Not Applicable (N/A)");
        var input=request();
        assertThrows(IllegalArgumentException.class,()->service.create(input,List.of(),"admin"));
        assertEquals("DRAFT",service.create(input.put("status","DRAFT"),List.of(),"admin").path("status").asText());
    }
    @Test void requiredFoirNeedsMonthlyIncomeForSubmission() throws Exception {
        product.put("foirRequired","YES");
        var input=request();
        input.with("incomeEmployment").put("grossMonthlyIncome",0);
        assertThrows(IllegalArgumentException.class,()->service.create(input,List.of(),"admin"));
    }
    @Test void cashCreditIndicativeLimitUsesProductDrawingPowerAndCollateral() throws Exception {
        var input=request();
        var fields=input.with("loanDetails").with("productSpecificDetails").with("fields");
        fields.put("ccCurrentStockValue",500001).put("ccCurrentReceivables",350000).put("ccCurrentPayables",100000).put("ccOldestReceivableDays",30);
        input.with("collateral").put("propertyValue",1000000);
        product.put("category","CC").put("maximumAmount",1000000).put("ccSanctionedLimit",500000)
            .put("ltvPercent",80).put("ccDrawingPowerBasis","Stock + Receivables - Payable")
            .put("ccStockMarginPercent",25).put("ccReceivableMarginPercent",30).put("ccMaxReceivableAgeDays",90);
        assertEquals(500000,LoanApplicationFinancials.productLimitedAmount(input,product,null).intValue());
        product.put("maximumAmount",450000);
        assertEquals(450000,LoanApplicationFinancials.productLimitedAmount(input,product,null).intValue());
        product.put("maximumAmount",1000000);input.with("collateral").put("propertyValue",400000);
        assertEquals(320000,LoanApplicationFinancials.productLimitedAmount(input,product,null).intValue());
        product.put("ltvPercent",18.4);input.with("collateral").put("propertyValue",375);
        assertEquals(69,LoanApplicationFinancials.productLimitedAmount(input,product,null).intValue());
        product.put("ltvPercent",80);
        input.with("collateral").put("propertyValue",1000000);product.put("ccSanctionedLimit",1000000);
        assertEquals(520000,LoanApplicationFinancials.productLimitedAmount(input,product,null).intValue());
        product.put("ccDrawingPowerBasis","Stock and Receivables");
        assertEquals(620000,LoanApplicationFinancials.productLimitedAmount(input,product,null).intValue());
        product.put("ccDrawingPowerBasis","Stock");
        assertEquals(375000,LoanApplicationFinancials.productLimitedAmount(input,product,null).intValue());
        product.put("ccDrawingPowerBasis","Receivables");
        assertEquals(245000,LoanApplicationFinancials.productLimitedAmount(input,product,null).intValue());
        product.put("ccDrawingPowerBasis","Bank Assessment");assertNull(LoanApplicationFinancials.productLimitedAmount(input,product,null));
        product.put("ccDrawingPowerBasis","Stock + Receivables - Payable");fields.remove("ccCurrentPayables");
        assertNull(LoanApplicationFinancials.productLimitedAmount(input,product,null));
        fields.put("ccCurrentPayables",100000).put("ccOldestReceivableDays",91);
        assertNull(LoanApplicationFinancials.productLimitedAmount(input,product,null));
        fields.put("ccOldestReceivableDays",30);input.with("collateral").remove("propertyValue");
        assertNull(LoanApplicationFinancials.productLimitedAmount(input,product,null));
        input.with("collateral").put("propertyValue",1000000);product.put("ccStockMarginPercent","66.4");
        fields.put("ccCurrentStockValue",125).put("ccCurrentReceivables",0).put("ccCurrentPayables",1);
        assertEquals(41,LoanApplicationFinancials.productLimitedAmount(input,product,null).intValue());
        fields.put("ccCurrentPayables",1000);
        assertEquals(0,LoanApplicationFinancials.productLimitedAmount(input,product,null).intValue());
    }
    @Test void cashCreditIndicativeLimitIsAvailableInDraftAndSavedResponseWithoutEmi() throws Exception {
        product.put("category","CC").put("maximumAmount",1000000).put("ccSanctionedLimit",500000)
            .put("ltvPercent",80).put("ccDrawingPowerBasis","Stock")
            .put("ccStockMarginPercent",25).put("emiStartRule","Not Applicable (N/A)").put("foirRequired","YES");
        var input=request().put("status","DRAFT");
        input.with("collateral").put("propertyValue",1000000);
        input.with("loanDetails").with("productSpecificDetails").with("fields").put("ccCurrentStockValue",600000);
        var created=service.create(input,List.of(),"admin");
        assertEquals(450000,created.path("eligibility").path("eligibleLoanAmount").asInt());
        assertEquals(450000,service.get(created.path("id").asText()).path("eligibility").path("eligibleLoanAmount").asInt());
        assertTrue(assertThrows(IllegalArgumentException.class,()->service.create(input.deepCopy().put("status","PENDING"),List.of(),"admin")).getMessage().contains("FOIR"));
    }
    @Test void kccEligibleAmountUsesCreditAndCollateralLimits() throws Exception {
        product.put("category","KCC").put("maximumAmount",10000).put("kccInitialCreditLimit",9000)
            .put("kccMaxDrawingPower",8000).put("ltvPercent",80);
        var input=request();input.with("collateral").put("propertyValue",7500);
        assertEquals(6000,LoanApplicationFinancials.productLimitedAmount(input,product,
            java.math.BigDecimal.valueOf(10000)).intValue());
    }
    @Test void oldFoirFiguresAreNotReturnedWhenProductDidNotRequireFoir() throws Exception {
        product.put("foirRequired","NO");
        var created=service.create(request(),List.of(),"admin");
        var row=saved.get(created.path("id").asText());
        var persisted=(ObjectNode)mapper.readTree(row.getConfigJson());
        persisted.with("eligibility").put("foir","8.3%").put("eligibleLoanAmount",300012);
        row.setConfigJson(persisted.toString());
        var reloaded=service.get(row.getId());
        assertEquals("0%",reloaded.path("eligibility").path("foir").asText());
        assertEquals(1000000,reloaded.path("eligibility").path("eligibleLoanAmount").asInt());
        assertEquals("8.3%",mapper.readTree(row.getConfigJson()).path("eligibility").path("foir").asText());
    }
    @Test void productLimitUsesTheRelevantLoanPropertyAndNeverTheRequestedAmount() throws Exception {
        var input=request();
        var details=input.with("loanDetails").with("productSpecificDetails").with("fields");
        product.put("category","VEHICLE_LOAN").put("maximumAmount",500000).put("ltvPercent",80);
        details.put("vehicleInvoiceCost",65000);
        assertEquals(52000,LoanApplicationFinancials.productLimitedAmount(input,product,java.math.BigDecimal.valueOf(50000)).intValue());
        product.put("vehicleMaxLtvPercent",70);
        assertEquals(45500,LoanApplicationFinancials.productLimitedAmount(input,product,java.math.BigDecimal.valueOf(50000)).intValue());
        details.remove("vehicleInvoiceCost");
        assertNull(LoanApplicationFinancials.productLimitedAmount(input,product,java.math.BigDecimal.valueOf(50000)));
        product.remove(java.util.List.of("vehicleMaxLtvPercent","ltvPercent"));
        product.put("category","HOME_LOAN").put("ltvPercent",80);
        details.put("homePropertyValue",100000);
        assertEquals(80000,LoanApplicationFinancials.productLimitedAmount(input,product,java.math.BigDecimal.valueOf(50000)).intValue());
        product.remove("ltvPercent");
        product.put("category","EDUCATION_LOAN").put("maximumLoanToCostPercent",75);
        details.put("educationTotalCost",200000);
        assertEquals(150000,LoanApplicationFinancials.productLimitedAmount(input,product,java.math.BigDecimal.valueOf(50000)).intValue());
        product.put("category","BUSINESS_LOAN").put("maximumLoanToTurnoverRatioPercent",25);
        details.put("businessAnnualTurnover",400000);
        assertEquals(100000,LoanApplicationFinancials.productLimitedAmount(input,product,java.math.BigDecimal.valueOf(50000)).intValue());
        product.put("category","CROP_LOAN").put("eligibleFinancePercent",80).put("scaleOfFinancePerAcre",40000);
        details.put("cropCultivationCost",100000).put("agriLandAreaAcres",1);
        assertEquals(40000,LoanApplicationFinancials.productLimitedAmount(input,product,java.math.BigDecimal.valueOf(50000)).intValue());
    }
    @Test void olderVehicleApplicationShowsRecalculatedLimitWithoutChangingStoredRecord() throws Exception {
        var created=service.create(request(),List.of(),"admin");
        var row=saved.get(created.path("id").asText());
        var persisted=(ObjectNode)mapper.readTree(row.getConfigJson());
        persisted.with("productSnapshot").put("category","VEHICLE_LOAN").put("ltvPercent",80).put("maximumAmount",500000).put("foirRequired","YES");
        persisted.with("loanDetails").with("productSpecificDetails").with("fields").put("vehicleInvoiceCost",65000);
        persisted.with("eligibility").put("eligibleLoanAmount",1149871);
        row.setConfigJson(persisted.toString());
        assertEquals(52000,service.get(row.getId()).path("eligibility").path("eligibleLoanAmount").asInt());
        assertEquals(1149871,mapper.readTree(row.getConfigJson()).path("eligibility").path("eligibleLoanAmount").asInt());
    }

    @Test void cropLtvUsesCollateralAndBlocksSubmissionOrUpdateAboveLimit() throws Exception {
        product.put("category","CROP_LOAN").put("ltvPercent",80).put("eligibleFinancePercent",80).put("scaleOfFinancePerAcre",100000);
        var input=request();
        input.with("loanDetails").put("loanAmount",500000).with("productSpecificDetails").with("fields")
            .put("cropCultivationCost",700000).put("agriLandAreaAcres",5);
        input.with("collateral").put("propertyValue",500000);
        var error=assertThrows(IllegalArgumentException.class,()->service.create(input,List.of(),"admin"));
        assertTrue(error.getMessage().contains("maximum loan is 400000"));
        input.put("status","DRAFT");
        assertThrows(IllegalArgumentException.class,()->service.create(input,List.of(),"admin"));
        input.with("collateral").remove("propertyValue");
        var draft=service.create(input,List.of(),"admin");
        var submitted=draft.deepCopy().put("status","PENDING");
        assertThrows(IllegalArgumentException.class,()->service.update(draft.path("id").asText(),submitted,List.of(),"admin"));
        submitted.with("collateral").put("propertyValue",500000);
        submitted.with("loanDetails").put("loanAmount",400000);
        var accepted=service.update(draft.path("id").asText(),submitted,List.of(),"admin");
        assertEquals("PENDING",accepted.path("status").asText());
        assertEquals(400000,accepted.path("eligibility").path("eligibleLoanAmount").asInt());
        accepted.with("loanDetails").put("loanAmount",500000);
        assertThrows(IllegalArgumentException.class,()->service.update(draft.path("id").asText(),accepted,List.of(),"admin"));
    }

    @Test void generalLtvChecksCollateralForLoansWithoutDedicatedAsset() throws Exception {
        var input=request();
        input.with("collateral").put("propertyValue",500000);
        var fields=input.with("loanDetails").with("productSpecificDetails").with("fields");
        fields.put("cropCultivationCost",700000).put("educationTotalCost",700000).put("termLoanProjectCost",700000);
        for(String category:List.of("CROP_LOAN","SHORT_TERM_CROP_LOAN","EDUCATION_LOAN","TERM_LOAN","BUSINESS_LOAN","CC")) {
            product.put("category",category).put("ltvPercent",80);
            assertDoesNotThrow(()->LoanApplicationFinancials.validateLtv(input,product,new java.math.BigDecimal("400000")),category);
            assertThrows(IllegalArgumentException.class,()->LoanApplicationFinancials.validateLtv(input,product,new java.math.BigDecimal("400000.01")),category);
        }
        input.with("collateral").remove("propertyValue");
        assertThrows(IllegalArgumentException.class,()->LoanApplicationFinancials.validateLtv(input,product,new java.math.BigDecimal("100000")));
    }

    @Test void eachProductSpecificLtvLimitUsesItsConfiguredAssetValue() throws Exception {
        var input=request();
        var fields=input.with("loanDetails").with("productSpecificDetails").with("fields");
        for(String[] rule:new String[][]{{"VEHICLE_LOAN","vehicleMaxLtvPercent","vehicleInvoiceCost"},
            {"GOLD_LOAN","goldMaximumLtvPercent","goldAppraisedValue"},
            {"AGRICULTURAL_GOLD_LOAN","agriGoldLtvPercent","agriGoldAppraisedValue"},
            {"TRACTOR_LOAN","tractorMaxLtvPercent","tractorCost"},
            {"FARM_EQUIPMENT_LOAN","farmEquipmentMaxLtvPercent","farmEquipmentCost"},
            {"LAP","lapMaxLtvPercent","lapPropertyValue"}}) {
            var selected=mapper.createObjectNode().put("category",rule[0]).put("maximumAmount",1000000).put(rule[1],80);
            fields.put(rule[2],500000);
            assertDoesNotThrow(()->LoanApplicationFinancials.validateLtv(input,selected,new java.math.BigDecimal("400000")),rule[0]);
            assertThrows(IllegalArgumentException.class,()->LoanApplicationFinancials.validateLtv(input,selected,new java.math.BigDecimal("500000")),rule[0]);
            assertEquals(400000,LoanApplicationFinancials.productLimitedAmount(input,selected,new java.math.BigDecimal("500000")).intValue());
            fields.remove(rule[2]);
            assertThrows(IllegalArgumentException.class,()->LoanApplicationFinancials.validateLtv(input,selected,new java.math.BigDecimal("100000")),rule[0]);
        }
    }
    @Test void productLimitAccountsForGoldMarginAndPerGramLimit() throws Exception {
        var input=request();
        var fields=input.with("loanDetails").with("productSpecificDetails").with("fields");
        product.put("category","GOLD_LOAN").put("maximumAmount",500000).put("goldMarginPercent",25);
        fields.put("goldAppraisedValue",100000);
        assertEquals(75000,LoanApplicationFinancials.productLimitedAmount(input,product,null).intValue());
        fields.remove("goldAppraisedValue");
        assertNull(LoanApplicationFinancials.productLimitedAmount(input,product,null));
        product.remove("goldMarginPercent");
        product.put("category","AGRICULTURAL_GOLD_LOAN").put("agriGoldMaxLoanPerGram",5000);
        fields.put("agriGoldNetWeightGrams",10);
        assertEquals(50000,LoanApplicationFinancials.productLimitedAmount(input,product,null).intValue());
    }
    @Test void productLimitDoesNotGuessDrawingPowerWhenRequiredInputsAreMissing() throws Exception {
        var input=request();
        product.put("category","WORKING_CAPITAL_LOAN").put("drawingPowerApplicable","YES");
        assertNull(LoanApplicationFinancials.productLimitedAmount(input,product,null));
        product.put("category","OD").put("odDrawingPowerApplicable","YES");
        assertNull(LoanApplicationFinancials.productLimitedAmount(input,product,null));
        product.put("category","CC").put("ccDrawingPowerApplicable","YES");
        assertNull(LoanApplicationFinancials.productLimitedAmount(input,product,null));
    }
    @Test void submittedSlabLoanNeedsAMatchingConfiguredRate() throws Exception {
        product.put("interestRateType","Slab").put("interestApplicable",true);
        product.putArray("slabInterestRates").addObject().put("fromAmount",0).put("toAmount",10000).put("rate",8);
        var input=request();((ObjectNode)input.path("loanDetails")).put("loanAmount",12000).put("interestRate",8);
        assertThrows(IllegalArgumentException.class,()->service.create(input,List.of(),"admin"));
    }
    @Test void workingCapitalReceivablesDrawingPowerIsEnforcedAtSubmission() throws Exception {
        product.put("category", "WORKING_CAPITAL_LOAN").put("drawingPowerApplicable", "YES")
            .put("drawingPowerCalcMethod", "Book Debt Margin").put("wcBookDebtMarginPercent", 25)
            .put("wcEligibleReceivablesPeriodDays", 90);
        var input=request();
        var fields=input.with("loanDetails").with("productSpecificDetails").with("fields");
        fields.put("workingCapitalTotalReceivables",1000000).put("workingCapitalReceivables",800000)
            .put("workingCapitalReceivablesPeriodDays",90);
        input.with("loanDetails").put("loanAmount",700000);
        assertTrue(assertThrows(IllegalArgumentException.class,()->service.create(input,List.of(),"admin")).getMessage().contains("drawing power"));
        input.with("loanDetails").put("loanAmount",600000);
        assertNotNull(service.create(input,List.of(),"admin"));
        fields.put("workingCapitalTotalReceivables",500000);
        assertTrue(assertThrows(IllegalArgumentException.class,()->service.create(input,List.of(),"admin")).getMessage().contains("total receivables"));
        fields.put("workingCapitalTotalReceivables",1000000).put("workingCapitalReceivablesPeriodDays",91);
        assertTrue(assertThrows(IllegalArgumentException.class,()->service.create(input,List.of(),"admin")).getMessage().contains("older"));
        fields.remove("workingCapitalReceivablesPeriodDays");
        assertTrue(assertThrows(IllegalArgumentException.class,()->service.create(input,List.of(),"admin")).getMessage().contains("age"));
    }

    @Test void workingCapitalStockAndCombinedMethodsEnforceDrawingPower() throws Exception {
        product.put("category","WORKING_CAPITAL_LOAN").put("drawingPowerApplicable","YES")
            .put("drawingPowerCalcMethod","Stock Margin").put("wcStockMarginPercent",25)
            .put("maximumAmount",2000000);
        var input=request();
        var fields=input.with("loanDetails").with("productSpecificDetails").with("fields");
        fields.put("workingCapitalStockValue",300000);
        input.with("loanDetails").put("loanAmount",225000);
        assertNotNull(service.create(input,List.of(),"admin"));
        input.with("loanDetails").put("loanAmount",225001);
        assertTrue(assertThrows(IllegalArgumentException.class,()->service.create(input,List.of(),"admin")).getMessage().contains("drawing power"));
        product.put("drawingPowerCalcMethod","Stock and Book Debt Margin").put("wcBookDebtMarginPercent",30).put("wcEligibleReceivablesPeriodDays",90);
        fields.put("workingCapitalReceivables",1500000).put("workingCapitalReceivablesPeriodDays",60);
        input.with("loanDetails").put("loanAmount",1275000);
        assertNotNull(service.create(input,List.of(),"admin"));
        input.with("loanDetails").put("loanAmount",1275001);
        assertTrue(assertThrows(IllegalArgumentException.class,()->service.create(input,List.of(),"admin")).getMessage().contains("drawing power"));
        fields.remove("workingCapitalStockValue");
        assertThrows(IllegalArgumentException.class,()->service.create(input,List.of(),"admin"));
    }

    @Test void odStockDrawingPowerUsesStockOnlyAndCapsAtProductLimit() throws Exception {
        product.put("category","OD").put("odFacility","OD against Stock").put("odDrawingPowerBasis","Stock")
            .put("odDrawingPowerApplicable","NO").put("odMarginPercent",25).put("odSanctionedLimit",400000);
        var input=request();
        var fields=input.with("loanDetails").with("productSpecificDetails").with("fields");
        fields.put("odCurrentStockValue",600000).put("odCurrentReceivables",900000).put("odCurrentPayables",200000);
        input.with("loanDetails").put("loanAmount",400000);
        assertNotNull(service.create(input,List.of(),"admin"));
        input.with("loanDetails").put("loanAmount",400001);
        assertThrows(IllegalArgumentException.class,()->service.create(input,List.of(),"admin"));
        product.put("odSanctionedLimit",1000000);
        input.with("loanDetails").put("loanAmount",450001);
        assertThrows(IllegalArgumentException.class,()->service.create(input,List.of(),"admin"));
        fields.remove("odCurrentStockValue");
        assertThrows(IllegalArgumentException.class,()->service.create(input,List.of(),"admin"));
    }

      @Test void odFdDraftDerivesExpiryAndPeriodFromProductBuffer() throws Exception {
          product.put("category","OD").put("odFacility","OD against FD").put("odBufferDays",7);
          var draft=request().put("status","DRAFT").put("applicationDate","2027-09-07");
          draft.with("loanDetails").put("tenureMonths",100).with("productSpecificDetails").with("fields")
              .put("odFdMaturityDate","2028-11-24").put("odFdExpiryDate","2099-01-01");
          var saved=service.create(draft,List.of(),"admin");
          var fields=saved.path("loanDetails").path("productSpecificDetails").path("fields");
          assertEquals("2028-11-17",fields.path("odFdExpiryDate").asText());
          assertEquals(14,fields.path("odFdFacilityMonths").asInt());
          assertEquals(10,fields.path("odFdFacilityDays").asInt());
          assertTrue(saved.path("loanDetails").path("tenureMonths").isNull());
          draft.with("loanDetails").with("productSpecificDetails").with("fields").put("odFdMaturityDate","2027-09-14");
          assertThrows(IllegalArgumentException.class,()->service.create(draft,List.of(),"admin"));
      }

      @Test void odFdDraftRetainsAndValidatesIllustrativeDetails() throws Exception {
        product.put("category","OD").put("odFacility","OD against FD");
        var draft=request().put("status","DRAFT");
        assertNotNull(service.create(draft,List.of(),"admin"));
        var error=assertThrows(IllegalArgumentException.class,()->service.create(request(),List.of(),"admin"));
        assertTrue(error.getMessage().contains("FD"));
    }

      @Test void mockFdSubmissionAcceptsSampleAndPreservesUserInputsOnlyWhenEnabled() throws Exception {
          product.put("category","OD").put("odFacility","OD against FD").put("odDrawingPowerBasis","FD Value")
              .put("odMarginPercent",10).put("odSanctionedLimit",450000).put("foirRequired","NO")
              .put("interestApplicable",true).put("odFdSpreadPercent",2).putNull("interestRate");
          var input=request().put("applicationDate","2026-11-24");
          input.with("loanDetails").put("loanAmount",400000).put("interestRate",9);
          var fields=input.with("loanDetails").with("productSpecificDetails").with("fields");
          fields.put("odFdAccountNumber","FD-TEST-001").put("odFdHolderName","Test FD Holder")
              .put("odFdValue",500000).put("odFdInterestRate",7).put("odFdMaturityDate","2028-12-31")
              .put("odFdUtilizedEstimate",200000).put("odFdEstimateDays",30);
          assertThrows(IllegalArgumentException.class,()->service.create(input.deepCopy(),List.of(),"admin"));
          org.springframework.test.util.ReflectionTestUtils.setField(service,"mockFdTestEnabled",true);
          var result=service.create(input.deepCopy(),List.of(),"admin");
          var savedFields=result.path("loanDetails").path("productSpecificDetails").path("fields");
          assertEquals("PENDING",result.path("status").asText());
          assertEquals(0,new java.math.BigDecimal("9").compareTo(result.path("loanDetails").path("interestRate").decimalValue()));
          assertEquals("TEST_MOCK_UNVERIFIED",savedFields.path("odFdVerificationStatus").asText());
          assertEquals(200000,savedFields.path("odFdUtilizedEstimate").asInt());
          assertEquals(30,savedFields.path("odFdEstimateDays").asInt());
          var draft=service.create(input.deepCopy().put("status","DRAFT"),List.of(),"admin");
          var submitted=service.update(draft.path("id").asText(),draft.deepCopy().put("status","PENDING"),List.of(),"admin");
          assertEquals("PENDING",submitted.path("status").asText());
          assertEquals("TEST_MOCK_UNVERIFIED",submitted.path("loanDetails").path("productSpecificDetails").path("fields").path("odFdVerificationStatus").asText());
          var mvc=MockMvcBuilders.standaloneSetup(new LoanApplicationController(service,mapper)).build();
          mvc.perform(post("/api/loan-applications").contentType(org.springframework.http.MediaType.APPLICATION_JSON)
              .content(input.toString()).principal(()->"admin"))
              .andExpect(status().isCreated())
              .andExpect(jsonPath("$.loanDetails.productSpecificDetails.fields.odFdVerificationStatus").value("TEST_MOCK_UNVERIFIED"));
          var customer=customers.findById("C-TEST").orElseThrow();
          customer.setKycStatus("Pending");
          assertTrue(assertThrows(IllegalArgumentException.class,()->service.create(input.deepCopy(),List.of(),"admin")).getMessage().contains("KYC"));
          customer.setKycStatus("Verified");
          var nonMock=input.deepCopy();
          nonMock.with("loanDetails").with("productSpecificDetails").with("fields").put("odFdAccountNumber","FD-OTHER");
          assertThrows(IllegalArgumentException.class,()->service.create(nonMock,List.of(),"admin"));
          var altered=input.deepCopy();
          altered.with("loanDetails").with("productSpecificDetails").with("fields").put("odFdValue",700000);
          assertThrows(IllegalArgumentException.class,()->service.create(altered,List.of(),"admin"));
          var tooHigh=input.deepCopy();
          tooHigh.with("loanDetails").put("loanAmount",450001);
          assertThrows(IllegalArgumentException.class,()->service.create(tooHigh,List.of(),"admin"));
          var wrongRate=input.deepCopy();
          wrongRate.with("loanDetails").put("interestRate",10);
          assertThrows(IllegalArgumentException.class,()->service.create(wrongRate,List.of(),"admin"));
      }

    @Test void odAgainstFdAllowsDraftButBlocksSubmissionUntilFdFieldsExist() throws Exception {
        product.put("category","OD").put("odFacility","OD against FD");
        var draft=request().put("status","DRAFT");
        var fields=draft.with("loanDetails").with("productSpecificDetails").with("fields");
        fields.put("odFdAccountNumber","FD-001").put("odFdHolderName","Test Holder").put("odFdValue",500000)
            .put("odFdLienAmount",400000).put("odFdInterestRate",7).put("odFdMaturityDate","2028-01-01")
            .put("odFdUtilizedEstimate",200000).put("odFdEstimateDays",30);
        var savedDraft=service.create(draft,List.of(),"admin");
        assertEquals(500000,savedDraft.path("loanDetails").path("productSpecificDetails").path("fields").path("odFdValue").asInt());
        assertEquals("FD-001",service.get(savedDraft.path("id").asText()).path("loanDetails").path("productSpecificDetails").path("fields").path("odFdAccountNumber").asText());
        fields.put("odFdLienAmount",500001);
        assertThrows(IllegalArgumentException.class,()->service.create(draft,List.of(),"admin"));
        fields.put("odFdLienAmount",400000).put("odFdInterestRate",101);
        assertThrows(IllegalArgumentException.class,()->service.create(draft,List.of(),"admin"));
        fields.put("odFdInterestRate",7).put("odFdEstimateDays",1.5);
        assertThrows(IllegalArgumentException.class,()->service.create(draft,List.of(),"admin"));
        var error=assertThrows(IllegalArgumentException.class,()->service.create(request(),List.of(),"admin"));
        assertTrue(error.getMessage().contains("FD"));
    }

    @Test void fdDraftCannotBeSubmittedWhenMockIsDisabled() throws Exception {
        product.put("category", "OD").put("odFacility", "OD against FD")
            .put("odDrawingPowerBasis", "FD Value").put("odMarginPercent", 10)
            .put("odSanctionedLimit", 450000).put("odFdSpreadPercent", 2);
        var draft = request().put("status", "DRAFT");
        draft.with("loanDetails").put("loanAmount", 450000).with("productSpecificDetails").with("fields")
            .put("odFdAccountNumber", "FD-TEST-001").put("odFdHolderName", "Mock Customer")
            .put("odFdValue", 500000).put("odFdLienAmount", 500000)
            .put("odFdInterestRate", 7).put("odFdMaturityDate", "2028-01-01")
            .put("odFdUtilizedEstimate", 200000).put("odFdEstimateDays", 30);
        var savedDraft = service.create(draft, List.of(), "admin");
        var submit = savedDraft.deepCopy().put("status", "PENDING");
        var error = assertThrows(IllegalArgumentException.class,
            () -> service.update(savedDraft.path("id").asText(), submit, List.of(), "admin"));
        assertTrue(error.getMessage().contains("Mock FD submission is disabled"));
        assertEquals("DRAFT", service.get(savedDraft.path("id").asText()).path("status").asText());
    }

    @Test void submittedOdStockShowsIndicativeAmountWhenRetrieved() throws Exception {
        product.put("category","OD").put("odFacility","OD against Stock").put("odDrawingPowerBasis","Stock")
            .put("odMarginPercent",10).put("odSanctionedLimit",1000000).put("maximumAmount",1000000)
            .put("ltvPercent",80).put("foirRequired","NO").put("emiStartRule","Not Applicable (N/A)");
        var input=request();
        input.with("loanDetails").put("loanAmount",360000).with("productSpecificDetails").with("fields").put("odCurrentStockValue",400000);
        input.with("collateral").put("propertyValue",600000);
        var created=service.create(input,List.of(),"admin");
        assertEquals(360000,created.path("eligibility").path("eligibleLoanAmount").asInt());
        assertEquals(360000,service.get(created.path("id").asText()).path("eligibility").path("eligibleLoanAmount").asInt());
    }

    @Test void odStockAcceptsExactDecimalMarginBoundary() throws Exception {
        product.put("category","OD").put("odFacility","OD against Stock").put("odDrawingPowerBasis","Stock")
            .put("odMarginPercent","66.4").put("odSanctionedLimit",400000).put("minimumAmount",1);
        var input=request();
        input.with("loanDetails").put("loanAmount",42).with("productSpecificDetails").with("fields").put("odCurrentStockValue",125);
        assertNotNull(service.create(input,List.of(),"admin"));
        input.with("loanDetails").put("loanAmount","42.01");
        assertTrue(assertThrows(IllegalArgumentException.class,()->service.create(input,List.of(),"admin")).getMessage().contains("drawing power"));
    }

    @Test void odStockStatementDateIsRequiredWhenConfigured() throws Exception {
        product.put("category","OD").put("odFacility","OD against Stock").put("odDrawingPowerBasis","Stock")
            .put("odMarginPercent",25).put("odSanctionedLimit",400000).put("odStockStatementRequired","YES");
        var input=request();
        input.with("loanDetails").with("productSpecificDetails").with("fields").put("odCurrentStockValue",600000);
        var error=assertThrows(IllegalArgumentException.class,()->service.create(input,List.of(),"admin"));
        assertTrue(error.getMessage().contains("statement date"));
    }

    @Test void overdraftAmountsMatchTheFrontendAndRoundTrip() throws Exception {
        product.put("category","OD");
        for(String field:List.of("odAnnualTurnover","odCurrentStockValue","odCurrentReceivables","odCurrentPayables","odExistingBusinessFacilities")) {
            var input=request();
            var fields=input.with("loanDetails").with("productSpecificDetails").with("fields");
            fields.put(field,99999999);
            var result=service.create(input,List.of(),"admin");
            assertEquals(99999999,service.get(result.path("id").asText()).path("loanDetails").path("productSpecificDetails").path("fields").path(field).asInt());
            for(String invalid:List.of("-1","1.5","100000000","abc")) {
                fields.put(field,invalid);
                assertThrows(IllegalArgumentException.class,()->service.create(input,List.of(),"admin"));
            }
        }
    }
    @Test void educationSubjectMustMatchProductAndRoundTrips() throws Exception {
        product.put("category","EDUCATION_LOAN").put("eligibleCourseCategory","Engineering").put("courseTypeProgram","M.Tech");
        var input=request();
        var fields=input.with("loanDetails").with("productSpecificDetails").with("fields");
        fields.put("educationStudyLevel","PG").put("educationCourseProgram","M.Tech");
        assertThrows(IllegalArgumentException.class,()->service.create(input,List.of(),"admin"));
        fields.put("educationCourseCategory","Medical");
        assertThrows(IllegalArgumentException.class,()->service.create(input,List.of(),"admin"));
        fields.put("educationCourseCategory"," engineering ");
        var created=service.create(input,List.of(),"admin");
        assertEquals(" engineering ",service.get(created.path("id").asText()).path("loanDetails").path("productSpecificDetails").path("fields").path("educationCourseCategory").asText());
    }

    @Test void educationSubjectMayRemainBlankInDraft() throws Exception {
        product.put("category","EDUCATION_LOAN").put("eligibleCourseCategory","Engineering");
        var input=request().put("status","DRAFT");
        var fields=input.with("loanDetails").with("productSpecificDetails").with("fields");
        fields.put("educationStudyLevel","UG").put("educationCourseProgram","Undergraduate");
        assertNotNull(service.create(input,List.of(),"admin"));
    }

    @Test void cashCreditTradePayablesReduceEachDrawingPowerBasis() throws Exception {
        product.put("category","CC").put("ccDrawingPowerBasis","Stock + Receivables - Payable")
            .put("ccStockMarginPercent",25).put("ccReceivableMarginPercent",30).put("ccBookDebtsConsidered","YES")
            .put("ccMaxReceivableAgeDays",90).put("ccSanctionedLimit",500000);
        var input=request();
        var fields=input.with("loanDetails").with("productSpecificDetails").with("fields");
        fields.put("ccCurrentStockValue",400000).put("ccCurrentReceivables",300000).put("ccCurrentPayables",100000);
        input.with("loanDetails").put("loanAmount",410000);
        assertNotNull(service.create(input,List.of(),"admin"));
        input.with("loanDetails").put("loanAmount",410001);
        assertTrue(assertThrows(IllegalArgumentException.class,()->service.create(input,List.of(),"admin")).getMessage().contains("drawing power"));
        product.put("ccDrawingPowerBasis","Stock"); input.with("loanDetails").put("loanAmount",300001);
        assertTrue(assertThrows(IllegalArgumentException.class,()->service.create(input,List.of(),"admin")).getMessage().contains("drawing power"));
        product.put("ccDrawingPowerBasis","Receivables"); input.with("loanDetails").put("loanAmount",210001);
        assertTrue(assertThrows(IllegalArgumentException.class,()->service.create(input,List.of(),"admin")).getMessage().contains("drawing power"));
        product.put("ccDrawingPowerBasis","Stock and Receivables"); input.with("loanDetails").put("loanAmount",500000);
        assertNotNull(service.create(input,List.of(),"admin"));
        fields.remove("ccCurrentPayables");
        assertNotNull(service.create(input,List.of(),"admin"));
        product.put("ccDrawingPowerBasis","Stock"); input.with("loanDetails").put("loanAmount",300000);
        assertNotNull(service.create(input,List.of(),"admin"));
        product.put("ccDrawingPowerBasis","Receivables"); input.with("loanDetails").put("loanAmount",210000);
        assertNotNull(service.create(input,List.of(),"admin"));
        product.put("ccDrawingPowerBasis","Stock + Receivables - Payable");
        assertTrue(assertThrows(IllegalArgumentException.class,()->service.create(input,List.of(),"admin")).getMessage().contains("payables"));
        assertNotNull(service.create(input.deepCopy().put("status","DRAFT"),List.of(),"admin"));
        fields.put("ccCurrentPayables",0); input.with("loanDetails").put("loanAmount",210000);
        assertNotNull(service.create(input,List.of(),"admin"));
        fields.put("ccCurrentPayables",600000); input.with("loanDetails").put("loanAmount",1000);
        assertTrue(assertThrows(IllegalArgumentException.class,()->service.create(input,List.of(),"admin")).getMessage().contains("drawing power"));
        product.put("ccDrawingPowerBasis","Stock + Receivables - Payable").put("ccStockMarginPercent","66.4").put("minimumAmount",1);
        fields.put("ccCurrentStockValue",125).put("ccCurrentReceivables",0).put("ccCurrentPayables",1); input.with("loanDetails").put("loanAmount",41);
        assertNotNull(service.create(input,List.of(),"admin"));
        input.with("loanDetails").put("loanAmount","41.01");
        assertTrue(assertThrows(IllegalArgumentException.class,()->service.create(input,List.of(),"admin")).getMessage().contains("drawing power"));
    }

    @Test void cashCreditRequestedLimitUsesProductDrawingPowerAndCap() throws Exception {
        product.put("category", "CC").put("ccDrawingPowerApplicable", "YES").put("ccDrawingPowerBasis", "Stock and Receivables")
            .put("ccStockMarginPercent", 25).put("ccReceivableMarginPercent", 30).put("ccBookDebtsConsidered", "YES")
            .put("ccMaxReceivableAgeDays", 90).put("ccSanctionedLimit", 1000000);
        var input=request();
        input.with("loanDetails").put("loanAmount",1000000);
        var fields=input.with("loanDetails").with("productSpecificDetails").with("fields");
        fields.put("ccCurrentStockValue",300000).put("ccCurrentReceivables",1500000).put("ccCurrentPayables",0).put("ccOldestReceivableDays",90);
        assertNotNull(service.create(input,List.of(),"admin"));
        input.with("loanDetails").put("loanAmount",300000);
        fields.put("ccCurrentReceivables",100000);
        assertThrows(IllegalArgumentException.class,()->service.create(input,List.of(),"admin"));
        input.with("loanDetails").put("loanAmount",295000);
        assertNotNull(service.create(input,List.of(),"admin"));
        input.with("loanDetails").put("loanAmount",295001);
        assertThrows(IllegalArgumentException.class,()->service.create(input,List.of(),"admin"));
        fields.remove("ccCurrentReceivables");
        assertThrows(IllegalArgumentException.class,()->service.create(input,List.of(),"admin"));
    }

    @Test void cashCreditEditPreservesExistingBookDebtsWhenProductStopsConsideringThem() throws Exception {
        product.put("category","CC").put("ccBookDebtsConsidered","YES").put("ccMaxReceivableAgeDays",120);
        var input=request();
        var fields=input.with("loanDetails").with("productSpecificDetails").with("fields");
        fields.put("ccCurrentReceivables",120).put("ccOldestReceivableDays",95);
        var created=service.create(input,List.of(),"admin");
        product.put("ccBookDebtsConsidered","NO").put("ccMaxReceivableAgeDays",90);
        var updated=service.update(created.path("id").asText(),created,List.of(),"admin");
        var stored=updated.path("loanDetails").path("productSpecificDetails").path("fields");
        assertEquals(120,stored.path("ccCurrentReceivables").asInt());
        var changed=updated.deepCopy();
        changed.with("loanDetails").with("productSpecificDetails").with("fields").put("ccCurrentReceivables",121);
        assertThrows(IllegalArgumentException.class,()->service.update(created.path("id").asText(),changed,List.of(),"admin"));
    }

    @Test void cashCreditSanctionedLimitAndBookDebtRulesApplyWithoutAutomaticDrawingPower() throws Exception {
        product.put("category","CC").put("ccDrawingPowerApplicable","NO")
            .put("ccBookDebtsConsidered","NO").put("ccSanctionedLimit",120000);
        var input=request();
        var fields=input.with("loanDetails").with("productSpecificDetails").with("fields");
        fields.put("ccCurrentReceivables",1);
        assertThrows(IllegalArgumentException.class,()->service.create(input,List.of(),"admin"));
        fields.put("ccCurrentReceivables",0);
        input.with("loanDetails").put("loanAmount",120001);
        assertThrows(IllegalArgumentException.class,()->service.create(input,List.of(),"admin"));
        input.with("loanDetails").put("loanAmount",120000);
        assertNotNull(service.create(input,List.of(),"admin"));
    }

    @Test void cashCreditNewBasisAndPreviouslyDisabledStillEnforceDrawingPower() throws Exception {
        product.put("category","CC").put("ccDrawingPowerApplicable","NO")
            .put("ccDrawingPowerBasis","Receivables/Book debts").put("ccReceivableMarginPercent",30)
            .put("ccBookDebtsConsidered","YES").put("ccMaxReceivableAgeDays",90).put("ccSanctionedLimit",1000000);
        var input=request();
        input.with("loanDetails").put("loanAmount",70001);
        input.with("loanDetails").with("productSpecificDetails").with("fields")
            .put("ccCurrentReceivables",100000).put("ccCurrentPayables",0).put("ccOldestReceivableDays",90);
        assertTrue(assertThrows(IllegalArgumentException.class,()->service.create(input,List.of(),"admin")).getMessage().contains("drawing power"));
        product.put("ccDrawingPowerBasis","Stock and Receivables/Book debts ").put("ccStockMarginPercent",25);
        input.with("loanDetails").with("productSpecificDetails").with("fields").put("ccCurrentStockValue",300000);
        input.with("loanDetails").put("loanAmount",295000);
        assertNotNull(service.create(input,List.of(),"admin"));
        input.with("loanDetails").put("loanAmount",295001);
        assertTrue(assertThrows(IllegalArgumentException.class,()->service.create(input,List.of(),"admin")).getMessage().contains("drawing power"));
        product.remove("ccDrawingPowerBasis");
        assertTrue(assertThrows(IllegalArgumentException.class,()->service.create(input,List.of(),"admin")).getMessage().contains("basis"));
    }

    @Test void stockOnlyDrawingPowerIgnoresUnselectedReceivablesAndTheirAge() throws Exception {
        product.put("category","CC").put("ccDrawingPowerApplicable","YES").put("ccDrawingPowerBasis","Stock")
            .put("ccStockMarginPercent",25).put("ccReceivableMarginPercent",30).put("ccBookDebtsConsidered","YES")
            .put("ccMaxReceivableAgeDays",90).put("ccSanctionedLimit",1000000);
        var input=request();
        input.with("loanDetails").put("loanAmount",200000);
        var fields=input.with("loanDetails").with("productSpecificDetails").with("fields");
        fields.put("ccCurrentStockValue",300000).put("ccCurrentReceivables",1500000).put("ccCurrentPayables",0).put("ccOldestReceivableDays",95);
        assertNotNull(service.create(input,List.of(),"admin"));
        input.with("loanDetails").put("loanAmount",225001);
        assertTrue(assertThrows(IllegalArgumentException.class,()->service.create(input,List.of(),"admin")).getMessage().contains("drawing power"));
    }

    @Test void receivablesOnlyDrawingPowerExcludesStockAndEnforcesReceivableAge() throws Exception {
        product.put("category","CC").put("ccDrawingPowerApplicable","YES").put("ccDrawingPowerBasis","Receivables")
            .put("ccReceivableMarginPercent",30).put("ccBookDebtsConsidered","YES")
            .put("ccMaxReceivableAgeDays",90).put("ccSanctionedLimit",1000000);
        var input=request();
        input.with("loanDetails").put("loanAmount",70000);
        var fields=input.with("loanDetails").with("productSpecificDetails").with("fields");
        fields.put("ccCurrentStockValue",300000).put("ccCurrentReceivables",100000).put("ccCurrentPayables",0).put("ccOldestReceivableDays",90);
        assertNotNull(service.create(input,List.of(),"admin"));
        input.with("loanDetails").put("loanAmount",70001);
        assertTrue(assertThrows(IllegalArgumentException.class,()->service.create(input,List.of(),"admin")).getMessage().contains("drawing power"));
        input.with("loanDetails").put("loanAmount",70000); fields.put("ccOldestReceivableDays",91);
        assertTrue(assertThrows(IllegalArgumentException.class,()->service.create(input,List.of(),"admin")).getMessage().contains("90"));
    }

    @Test void cashCreditReceivableAgeCannotExceedProductLimit() throws Exception {
        product.put("category", "CC").put("ccBookDebtsConsidered", "YES").put("ccMaxReceivableAgeDays", 90);
        var input=request();
        var fields=input.with("loanDetails").with("productSpecificDetails").with("fields");
        fields.put("ccOldestReceivableDays", 90);
        assertNotNull(service.create(input, List.of(), "admin"));
        fields.put("ccOldestReceivableDays", 91);
        var error=assertThrows(IllegalArgumentException.class, () -> service.create(input, List.of(), "admin"));
        assertTrue(error.getMessage().contains("90"));
        fields.put("ccOldestReceivableDays", "1.5");
        assertThrows(IllegalArgumentException.class, () -> service.create(input, List.of(), "admin"));
        fields.remove("ccOldestReceivableDays");
        assertNotNull(service.create(input, List.of(), "admin"));
    }

    @Test void cashCreditDemandAndLapAmountsMatchFrontend() throws Exception {
        var cases=Map.of("CC",List.of("ccAnnualTurnover","ccCurrentStockValue","ccCurrentReceivables","ccCurrentPayables"),
            "DL",List.of("demandLoanSecurityValue"),"LAP",List.of("lapPropertyValue","lapApplicantContribution"));
        for(var entry:cases.entrySet()) {
            product.put("category",entry.getKey());
            if("LAP".equals(entry.getKey()))product.put("lapEncumbranceCertificateRequired","YES").put("lapPropertyDocumentRequired","YES").put("lapTaxPaidReceiptRequired","YES");
            for(String field:entry.getValue()) {
                var input=request();
                List<MockMultipartFile> uploads=new ArrayList<>();
                if("LAP".equals(entry.getKey()))for(String name:List.of("Encumbrance Certificate","Property Document","Tax Paid Receipt")) {
                    input.withArray("loanDocuments").addObject().put("documentMasterId","").put("documentType","Other").put("documentName",name).put("fileIndex",uploads.size());
                    byte[] proof=com.los.documentStorage.DocumentTestFiles.pdf();
                    byte[] distinct=Arrays.copyOf(proof,proof.length+uploads.size()); Arrays.fill(distinct,proof.length,distinct.length,(byte)' ');
                    uploads.add(new MockMultipartFile("loanDocuments","proof.pdf","application/pdf",distinct));
                }
                var fields=input.with("loanDetails").with("productSpecificDetails").with("fields");
                if("LAP".equals(entry.getKey()))fields.put("lapSurveyNumber","SURVEY-1").put("lapSaleDate","2020-01-01");
                fields.put(field,99999999);
                var result=service.create(input,new ArrayList<>(uploads),"admin");
                assertEquals(99999999,service.get(result.path("id").asText()).path("loanDetails").path("productSpecificDetails").path("fields").path(field).asInt());
                for(String invalid:List.of("-1","1.5","100000000","abc")) {
                    fields.put(field,invalid);
                    assertThrows(IllegalArgumentException.class,()->service.create(input,new ArrayList<>(uploads),"admin"));
                }
            }
        }
    }
    @Test void agriculturalGoldAcceptsDecimalWeightsAndValidatesNewLimits() throws Exception {
        product.put("category","AGRICULTURAL_GOLD_LOAN");
        var input=request();
        var fields=input.with("loanDetails").with("productSpecificDetails").with("fields");
        fields.put("agriGoldGrossWeightGrams","25.75").put("agriGoldStoneDeductionGrams","1.25")
            .put("agriGoldNetWeightGrams","24.50").put("agriGoldAppraisedValue",99999999);
        var saved=service.create(input,List.of(),"admin");
        assertEquals("25.75",service.get(saved.path("id").asText()).path("loanDetails").path("productSpecificDetails").path("fields").path("agriGoldGrossWeightGrams").asText());
        fields.put("agriGoldAppraisedValue",100000000);
        assertThrows(IllegalArgumentException.class,()->service.create(input,List.of(),"admin"));
        fields.put("agriGoldAppraisedValue",50000);
        fields.put("agriGoldNetWeightGrams","12345678");
        assertThrows(IllegalArgumentException.class,()->service.create(input,List.of(),"admin"));
        fields.put("agriGoldNetWeightGrams","-1");
        assertThrows(IllegalArgumentException.class,()->service.create(input,List.of(),"admin"));
    }
    @Test void noEmiStartRuleEstimatesFullUsageWithoutInventingEmi() throws Exception {
        product.put("category","CC").put("interestRate",12).put("foirRequired","YES").put("emiStartRule","Not Applicable (N/A)");
        var input=request();
        input.with("loanDetails").put("loanAmount",12000).put("tenureMonths",12).put("interestRate",12);
        var result=service.create(input.put("status","DRAFT"),List.of(),"admin");
        assertTrue(result.path("loanDetails").path("estimatedEmi").isNull());
        assertEquals(1440,result.path("loanDetails").path("totalInterest").asInt());
        assertEquals(13440,result.path("loanDetails").path("totalPayable").asInt());
        assertEquals("",result.path("eligibility").path("foir").asText());
        var row=saved.get(result.path("id").asText());
        var old=(ObjectNode)mapper.readTree(row.getConfigJson());
        old.with("loanDetails").put("estimatedEmi",1066).put("totalInterest",794).put("totalPayable",12794);
        row.setConfigJson(old.toString());
        var loaded=service.get(row.getId());
        assertTrue(loaded.path("loanDetails").path("estimatedEmi").isNull());
        assertEquals(1440,loaded.path("loanDetails").path("totalInterest").asInt());
        assertEquals(13440,loaded.path("loanDetails").path("totalPayable").asInt());
        assertEquals(1066,mapper.readTree(row.getConfigJson()).path("loanDetails").path("estimatedEmi").asInt());
    }
    @Test void dailyOutstandingNoEmiIsSavedAndReloadedUsingApplicationDate() throws Exception {
        product.put("interestRate", 12).put("foirRequired", "NO")
            .put("emiStartRule", "Not Applicable (N/A)").put("interestBasis", "Actual/365")
            .put("calculationMethod", "Daily Outstanding Balance");
        var input = request().put("applicationDate", "2026-01-01");
        input.with("loanDetails").put("loanAmount", 100000).put("tenureMonths", 1).put("interestRate", 12)
            .put("calculationMethod", "Daily Outstanding Balance");
        var created = service.create(input, List.of(), "admin");
        var loaded = service.get(created.path("id").asText());
        assertEquals(0, new java.math.BigDecimal("1019.18").compareTo(created.path("loanDetails").path("totalInterest").decimalValue()));
        assertEquals(0, new java.math.BigDecimal("1019.18").compareTo(loaded.path("loanDetails").path("totalInterest").decimalValue()));
        assertTrue(loaded.path("loanDetails").path("estimatedEmi").isNull());
    }

    @Test void personalLoanMonthlyReducingCalculatesMonthlyInstalment() throws Exception {
        product.put("category","PERSONAL_LOAN").put("interestRate",12).put("foirRequired","NO")
            .put("calculationMethod","Reducing Balance / Monthly Reducing");
        var input=request();
        input.with("loanDetails").put("loanAmount",12000).put("tenureMonths",12).put("interestRate",12)
            .put("calculationMethod","Reducing Balance / Monthly Reducing");
        var saved=service.create(input,List.of(),"admin");
        assertEquals(1066,saved.path("loanDetails").path("estimatedEmi").asInt());
        assertEquals(794,saved.path("loanDetails").path("totalInterest").asInt());
        assertEquals("Reducing Balance / Monthly Reducing",service.get(saved.path("id").asText()).path("productSnapshot").path("calculationMethod").asText());
    }
    @Test void educationLoanKeepsAfterMoratoriumRuleInProductSnapshot() throws Exception {
        product.put("category","EDUCATION_LOAN").put("moratorium","YES").put("emiStartRule","After Moratorium");
        var input=request();
        input.with("loanDetails").with("productSpecificDetails").with("fields")
            .put("educationInstitutionType","Private").put("educationPrivateInstitutionRecognized","Yes");
        var created=service.create(input,List.of(),"admin");
        var loaded=service.get(created.path("id").asText());
        assertEquals("After Moratorium",loaded.path("productSnapshot").path("emiStartRule").asText());
        assertEquals("Yes",loaded.path("loanDetails").path("productSpecificDetails").path("fields").path("educationPrivateInstitutionRecognized").asText());
    }
    @Test void vehicleLoanPreservesManufactureYearAndCalculatesMonthlyReducing() throws Exception {
        product.put("category","VEHICLE_LOAN").put("interestRate",12).put("foirRequired","NO")
            .put("calculationMethod","Reducing Balance / Monthly Reducing");
        var input=request();
        input.with("loanDetails").put("loanAmount",12000).put("tenureMonths",12).put("interestRate",12)
            .put("calculationMethod","Reducing Balance / Monthly Reducing")
            .with("productSpecificDetails").with("fields").put("vehicleManufactureYear","2026");
        var result=service.create(input,List.of(),"admin");
        var loaded=service.get(result.path("id").asText());
        assertEquals(1066,loaded.path("loanDetails").path("estimatedEmi").asInt());
        assertEquals("2026",loaded.path("loanDetails").path("productSpecificDetails").path("fields").path("vehicleManufactureYear").asText());
        assertEquals("Reducing Balance / Monthly Reducing",loaded.path("productSnapshot").path("calculationMethod").asText());
    }
    @Test void vehicleDealerAndIdentificationDetailsSurviveCreateAndEdit() throws Exception {
        product.put("category","VEHICLE_LOAN").put("foirRequired","NO");
        var input=request().put("status","DRAFT");
        var fields=input.with("loanDetails").with("productSpecificDetails").with("fields");
        fields.put("vehicleRegistrationNumber","KA01AB1234")
            .put("vehicleChassisNumber","VIN123456")
            .put("vehicleEngineNumber","ENG123")
            .put("vehicleInvoiceNumber","INV-42")
            .put("vehicleSellerDealer","Test Motors")
            .put("vehicleDealerContactNumber","9876543210")
            .put("vehicleDealerAddress","Main Road, Bengaluru");
        var created=service.create(input,List.of(),"admin");
        var loaded=service.get(created.path("id").asText());
        var savedFields=loaded.path("loanDetails").path("productSpecificDetails").path("fields");
        for(String key:List.of("vehicleRegistrationNumber","vehicleChassisNumber","vehicleEngineNumber",
                "vehicleInvoiceNumber","vehicleSellerDealer","vehicleDealerContactNumber","vehicleDealerAddress"))
            assertEquals(fields.path(key).asText(),savedFields.path(key).asText(),key);
        loaded.with("loanDetails").with("productSpecificDetails").with("fields")
            .put("vehicleDealerAddress","New Road, Mysuru");
        var updated=service.update(created.path("id").asText(),loaded,List.of(),"admin");
        var afterEdit=service.get(updated.path("id").asText()).path("loanDetails").path("productSpecificDetails").path("fields");
        assertEquals("New Road, Mysuru",afterEdit.path("vehicleDealerAddress").asText());
        assertEquals("VIN123456",afterEdit.path("vehicleChassisNumber").asText());
    }
    @Test void cashCreditStockSecurityIsPreservedInApplicationSnapshot() throws Exception {
        product.put("category","CC").put("secured","YES").put("collateralType","Hypothecation of Stock & Receivables");
        var input=request();
        input.with("collateral").put("required","Yes").put("type","Hypothecation of Stock & Receivables");
        var saved=service.create(input,List.of(),"admin");
        var loaded=service.get(saved.path("id").asText());
        assertEquals("Hypothecation of Stock & Receivables",loaded.path("productSnapshot").path("collateralType").asText());
        assertEquals("Hypothecation of Stock & Receivables",loaded.path("collateral").path("type").asText());
    }
    @Test void goldWeightsSupportDecimalsAndRejectInvalidValues() throws Exception {
        product.put("category","GOLD_LOAN").put("goldRatePerGram",10200);
        var valid=request();
        var fields=valid.with("loanDetails").with("productSpecificDetails").with("fields");
        fields.put("goldGrossWeightGrams",25.75).put("goldStoneDeductionGrams",1.25).put("goldNetWeightGrams",99);
        var saved=service.create(valid,List.of(),"admin");
        assertEquals(25.75,saved.path("loanDetails").path("productSpecificDetails").path("fields").path("goldGrossWeightGrams").asDouble());
        assertEquals(24.50,saved.path("loanDetails").path("productSpecificDetails").path("fields").path("goldNetWeightGrams").asDouble());
        fields.put("goldGrossWeightGrams",-1);
        assertThrows(IllegalArgumentException.class,()->service.create(valid,List.of(),"admin"));
    }
    @Test void goldAppraisalUsesProductRateAndNetWeightOnCreateAndUpdate() throws Exception {
        product.put("category","GOLD_LOAN").put("goldRatePerGram",10200).put("goldMarginPercent",20).put("maximumAmount",500000);
        var input=request();
        input.with("loanDetails").put("loanAmount",50000);
        var fields=input.with("loanDetails").with("productSpecificDetails").with("fields");
        fields.put("goldGrossWeightGrams",20).put("goldStoneDeductionGrams",12).put("goldNetWeightGrams",8).put("goldAppraisedValue",999999);
        var created=service.create(input,List.of(),"admin");
        assertEquals(0,new java.math.BigDecimal("81600.00").compareTo(created.path("loanDetails").path("productSpecificDetails").path("fields").path("goldAppraisedValue").decimalValue()));
        assertEquals(65280,created.path("eligibility").path("eligibleLoanAmount").asInt());
        var updatedInput=created.deepCopy();
        updatedInput.with("loanDetails").with("productSpecificDetails").with("fields").put("goldStoneDeductionGrams",13).put("goldNetWeightGrams",8);
        var updated=service.update(created.path("id").asText(),updatedInput,List.of(),"admin");
        assertEquals(0,new java.math.BigDecimal("71400.00").compareTo(updated.path("loanDetails").path("productSpecificDetails").path("fields").path("goldAppraisedValue").decimalValue()));
    }
    @Test void goldAppraisalRequiresInputsAndRejectsImpossibleWeights() throws Exception {
        product.put("category","GOLD_LOAN").put("goldRatePerGram",10200);
        var input=request();
        var fields=input.with("loanDetails").with("productSpecificDetails").with("fields");
        fields.put("goldGrossWeightGrams",20).put("goldStoneDeductionGrams",21).put("goldNetWeightGrams",9);
        assertThrows(IllegalArgumentException.class,()->service.create(input,List.of(),"admin"));
        fields.put("goldStoneDeductionGrams",12);
        product.remove("goldRatePerGram");
        assertThrows(IllegalArgumentException.class,()->service.create(input,List.of(),"admin"));
        input.put("status","DRAFT");
        fields.put("goldAppraisedValue",999999);
        var draft=service.create(input,List.of(),"admin");
        assertTrue(draft.path("loanDetails").path("productSpecificDetails").path("fields").path("goldAppraisedValue").isMissingNode());
    }
    @Test void goldAppraisalRoundsOnlyTheFinalValueToPaise() throws Exception {
        product.put("category","GOLD_LOAN").put("goldRatePerGram","10.05");
        var input=request();
        input.with("loanDetails").with("productSpecificDetails").with("fields").put("goldGrossWeightGrams","0.1");
        var result=service.create(input,List.of(),"admin");
        assertEquals(0,new java.math.BigDecimal("1.01").compareTo(result.path("loanDetails").path("productSpecificDetails").path("fields").path("goldAppraisedValue").decimalValue()));
    }
    @Test void slabUpperLimitsMatchFrontendForConsecutiveAndSharedBoundaries() throws Exception {
        product.put("interestRateType","Slab Based").put("interestApplicable",true);
        var slabs=product.putArray("slabInterestRates");
        slabs.addObject().put("fromAmount",1000).put("toAmount",499999).put("rate",8);
        slabs.addObject().put("fromAmount",500000).put("toAmount",1000000).put("rate",10);
        for(int[] pair:new int[][]{{499999,8},{500000,10},{1000000,10}}) {
            var input=request();input.with("loanDetails").put("loanAmount",pair[0]).put("interestRate",pair[1]);
            assertEquals(pair[1],service.create(input,List.of(),"admin").path("loanDetails").path("interestRate").asInt());
        }
        ((ObjectNode)slabs.get(0)).put("toAmount",500000);
        var shared=request();shared.with("loanDetails").put("loanAmount",500000).put("interestRate",10);
        assertEquals(10,service.create(shared,List.of(),"admin").path("loanDetails").path("interestRate").asInt());
    }
    @Test void enteredGuarantorMobileMustHaveTenDigits() throws Exception {
        var invalid=request();invalid.withArray("guarantors").addObject().put("name","Guarantor").put("mobile","123456789");
        assertThrows(IllegalArgumentException.class,()->service.create(invalid,List.of(),"admin"));
        var valid=request();valid.withArray("guarantors").addObject().put("name","Guarantor").put("mobile","9876543210");
        assertEquals("PENDING",service.create(valid,List.of(),"admin").path("status").asText());
    }
    @Test void existingMonthlyObligationsCannotExceedProductLimit() throws Exception {
        product.put("existingLoanAllowed","YES").put("maximumExistingObligations","3000.50");
        var input=request();input.with("incomeEmployment").put("otherMonthlyObligations",3000.50);
        assertEquals("PENDING",service.create(input,List.of(),"admin").path("status").asText());
        input.with("incomeEmployment").put("otherMonthlyObligations",3000.51);
        assertThrows(IllegalArgumentException.class,()->service.create(input,List.of(),"admin"));
    }
    @Test void interestBearingProductCannotUseAnUnconfiguredBrowserRate() throws Exception {
        product.put("interestApplicable",true).put("interestRateType","Fixed");
        assertThrows(IllegalArgumentException.class,()->service.create(request(),List.of(),"admin"));
        assertEquals("DRAFT",service.create(request().put("status","DRAFT"),List.of(),"admin").path("status").asText());
    }
    @Test void malformedGuarantorIncomeCannotBeStored() throws Exception {
        var input=request();input.withArray("guarantors").addObject().put("name","Guarantor").put("annualIncome",-1);
        assertThrows(IllegalArgumentException.class,()->service.create(input,List.of(),"admin"));
    }
    @Test void productCoBorrowerAndGuarantorRulesAreCheckedOnSubmission() throws Exception {
        product.put("coBorrowerRequired","YES").put("numberOfGuarantors",2);
        assertThrows(IllegalArgumentException.class,()->service.create(request(),List.of(),"admin"));
        var coOnly=request();coOnly.withArray("coApplicants").addObject().put("name","Co Applicant");
        assertThrows(IllegalArgumentException.class,()->service.create(coOnly,List.of(),"admin"));
        coOnly.withArray("guarantors").addObject().put("name","First Guarantor");
        coOnly.withArray("guarantors").addObject().put("name","Second Guarantor");
        assertEquals("PENDING",service.create(coOnly,List.of(),"admin").path("status").asText());
        product.put("coBorrowerRequired","NO").put("coApplicantAllowed","NO");
        assertThrows(IllegalArgumentException.class,()->service.create(coOnly,List.of(),"admin"));
    }
    @Test void revolvingProductCanSubmitWithoutTenure() throws Exception {
        product.put("category","OD");
        product.remove(List.of("minTenureMonths","maxTenureMonths"));
        var input=request();((ObjectNode)input.path("loanDetails")).put("tenureMonths",0);
        assertEquals("PENDING",service.create(input,List.of(),"admin").path("status").asText());
    }
    @Test void revolvingProductRejectsTenureOutsideItsConfiguredRange() throws Exception {
        product.put("category","OD").put("minTenureMonths",10).put("maxTenureMonths",20);
        var input=request();input.with("loanDetails").put("tenureMonths",0);
        assertThrows(IllegalArgumentException.class,()->service.create(input,List.of(),"admin"));
    }
    @Test void educationApplicationIdUsesServerDateNotClientApplicationDate() throws Exception {
        product.put("productCode","EL001").put("category","EDUCATION_LOAN");
        var input=request().put("applicationDate","2025-01-01");
        var result=service.create(input,List.of(),"admin");
        String today=java.time.LocalDate.now(java.time.ZoneId.of("Asia/Kolkata"))
            .format(java.time.format.DateTimeFormatter.BASIC_ISO_DATE);
        assertEquals("APP-EL-"+today+"-00001",result.path("id").asText());
        assertEquals(result.path("id").asText(),result.path("applicationId").asText());
        assertEquals("2025-01-01",result.path("applicationDate").asText());
    }
    @Test void browserCannotChooseTheApplicationIdType() throws Exception {
        var input=request();
        ((ObjectNode)input.path("loanDetails")).put("loanCategory","RETAIL_LOANS").put("loanType","EDUCATION_LOAN");
        assertThrows(IllegalArgumentException.class,()->service.create(input,List.of(),"admin"));
        assertTrue(saved.isEmpty());
    }
    @Test void productCannotBeSubmittedUnderAnotherGroupOrType() throws Exception {
        var wrongGroup=request();((ObjectNode)wrongGroup.path("loanDetails")).put("loanCategory","RETAIL_LOANS");
        assertThrows(IllegalArgumentException.class,()->service.create(wrongGroup,List.of(),"admin"));
        var wrongType=request();((ObjectNode)wrongType.path("loanDetails")).put("loanType","PERSONAL_LOAN");
        assertThrows(IllegalArgumentException.class,()->service.create(wrongType,List.of(),"admin"));
        verify(applications,never()).saveAndFlush(any());
    }
    @Test void submittedBranchMustBelongToCustomer() throws Exception {
        customers.findById("C-TEST").orElseThrow().setAccountBranchId("HO-CUSTOMER");
        var ex=assertThrows(IllegalArgumentException.class,()->service.create(request(),List.of(),"admin"));
        assertTrue(ex.getMessage().toLowerCase(Locale.ROOT).contains("branch"));
        verify(applications,never()).saveAndFlush(any());
    }
    @Test void earlierDraftKeepsItsBranchAfterCustomerTransfer() throws Exception {
        var draft = service.create(request().put("status", "DRAFT"), List.of(), "admin");
        customers.findById("C-TEST").orElseThrow().setAccountBranchId("BRN-NEW");
        var edit = request().put("status", "DRAFT");
        edit.put("applicationId", draft.path("id").asText());
        ((ObjectNode) edit.path("customerDetails")).put("branchCode", "BRN-NEW");
        var savedDraft = service.update(draft.path("id").asText(), edit, List.of(), "admin");
        assertEquals("HO-TEST", savedDraft.path("branch").asText());
        assertEquals("HO-TEST", savedDraft.path("customerDetails").path("branchCode").asText());
    }
    @Test void registeredBranchNameResolvesToCanonicalBranchId() throws Exception {
        Customer customer=customers.findById("C-TEST").orElseThrow();customer.setAccountBranchId(null);customer.setRegisteredBranch("Kundapura");
        Branch branch=branches.findByBranchIdIgnoreCase("HO-TEST").orElseThrow();
        branch.setBranchName("Kundapura");
        when(branches.findAll()).thenReturn(List.of(branch));
        var result=service.create(request(),List.of(),"admin");
        assertEquals("HO-TEST",result.path("branch").asText());
        assertEquals("HO-TEST",result.path("customerDetails").path("branchCode").asText());
    }
    @Test void productBearingApplicationRequiresCustomerOwnedBranch() throws Exception {
        customers.findById("C-TEST").orElseThrow().setAccountBranchId(null);
        var error=assertThrows(IllegalArgumentException.class,()->service.create(request(),List.of(),"admin"));
        assertTrue(error.getMessage().toLowerCase(Locale.ROOT).contains("branch"));
        var draft=request().put("status","DRAFT");
        assertThrows(IllegalArgumentException.class,()->service.create(draft,List.of(),"admin"));
        verify(applications,never()).saveAndFlush(any());
    }
    @Test void enteredApplicationDateSurvivesSaveAndReload() throws Exception {
        var r=service.create(request().put("applicationDate","2025-08-15"),List.of(),"admin");
        assertEquals("2025-08-15",service.get(r.path("id").asText()).path("applicationDate").asText());
        var n=request();n.remove("applicationDate");
        assertEquals(java.time.LocalDate.now().toString(),service.create(n,List.of(),"admin").path("applicationDate").asText());
        assertThrows(IllegalArgumentException.class,()->service.create(request().put("applicationDate","2025-02-30"),List.of(),"admin"));
    }
    @Test void draftCanOmitProductAmountAndBranch() throws Exception {
        var n=request();n.put("status","DRAFT");((ObjectNode)n.path("loanDetails")).put("loanProduct","").putNull("loanAmount").putNull("tenureMonths");((ObjectNode)n.path("customerDetails")).put("branchCode","");
        var result=service.create(n,List.of(),"admin");
        assertEquals("DRAFT",result.path("status").asText());
        assertTrue(result.path("id").asText().matches("APP-GEN-[0-9]{8}-00001"));
    }
    @Test void developerPayloadRoundTripsNestedFieldsAndCanOmitUploadMetadata() throws Exception {
        product.put("foirRequired","YES").put("maximumFoir",50);
        var input=request();input.remove("loanDocuments");
        input.withArray("coApplicants").addObject().put("name","Co Applicant").put("incomeConsideredInEligibility",true).put("netMonthlyIncome",25000);
        input.withArray("guarantors").addObject().put("name","Guarantor").put("annualIncome",360000);
        input.with("loanDetails").with("productSpecificDetails").with("fields").put("assetValue",125000);
        input.with("eligibility").put("foir","42.5%").put("eligibleLoanAmount",500000);
        input.with("creditDetails").put("creditBureau","CIBIL");
        var result=service.create(input,List.of(),"admin");
        assertEquals("Co Applicant",result.path("coApplicants").get(0).path("name").asText());
        assertEquals(360000,result.path("guarantors").get(0).path("annualIncome").asInt());
        assertEquals(125000,result.path("loanDetails").path("productSpecificDetails").path("fields").path("assetValue").asInt());
        assertEquals("11.1%",result.path("eligibility").path("foir").asText());
        assertEquals("CIBIL",service.get(result.path("id").asText()).path("creditDetails").path("creditBureau").asText());
    }
    @Test void coApplicantIncomeAndEligibilityFlagSurviveDraftEdits() throws Exception {
        var initial=request().put("status","DRAFT");
        initial.withArray("coApplicants").addObject().put("name","Co Applicant")
            .put("incomeConsideredInEligibility",true).put("netMonthlyIncome",25000);
        var created=service.create(initial,List.of(),"admin");
        var changed=created.deepCopy();
        ((ObjectNode)changed.withArray("coApplicants").get(0)).put("relationship","Sibling");
        var updated=service.update(created.path("id").asText(),changed,List.of(),"admin");
        assertTrue(updated.path("coApplicants").get(0).path("incomeConsideredInEligibility").asBoolean());
        assertEquals(25000,updated.path("coApplicants").get(0).path("netMonthlyIncome").asInt());
        var retrieved=service.get(created.path("id").asText());
        assertEquals("Sibling",retrieved.path("coApplicants").get(0).path("relationship").asText());
        assertEquals(25000,retrieved.path("coApplicants").get(0).path("netMonthlyIncome").asInt());
        ((ObjectNode)retrieved.withArray("coApplicants").get(0)).put("netMonthlyIncome",26000).put("incomeConsideredInEligibility",false);
        var refreshed=service.update(created.path("id").asText(),retrieved,List.of(),"admin");
        assertEquals(26000,refreshed.path("coApplicants").get(0).path("netMonthlyIncome").asInt());
        assertFalse(refreshed.path("coApplicants").get(0).path("incomeConsideredInEligibility").asBoolean());
    }
    @Test void loanUploadsAllowFiftyMegabytesCombinedAndTenMegabytesPerFile() throws Exception {
        var input=request().put("status","DRAFT");
        var descriptors=input.withArray("loanDocuments");
        byte[] pdf=com.los.documentStorage.DocumentTestFiles.largePdf(10*1024*1024);
        List<MockMultipartFile> uploads=new ArrayList<>();
        for(int i=0;i<5;i++) {
            descriptors.addObject().put("documentType","Proof "+i).put("fileIndex",i);
            byte[] distinct=pdf.clone(); distinct[distinct.length-1024]=(byte)('A'+i);
            uploads.add(new MockMultipartFile("loanDocuments","file"+i+".pdf","application/pdf",distinct));
        }
        assertEquals(5,service.create(input,new ArrayList<>(uploads),"admin").path("loanDocuments").size());
        descriptors.addObject().put("documentType","Proof").put("fileIndex",5);
        uploads.add(new MockMultipartFile("loanDocuments","extra.pdf","application/pdf","%PDF-extra".getBytes()));
        var error=assertThrows(IllegalArgumentException.class,()->service.create(input,new ArrayList<>(uploads),"admin"));
        assertTrue(error.getMessage().contains("50 MB"));
        byte[] tooLarge=new byte[10*1024*1024+1];
        var oversized=new MockMultipartFile("loanDocuments","large.pdf","application/pdf",tooLarge);
        assertTrue(assertThrows(IllegalArgumentException.class,()->LoanUploadValidator.validate(oversized)).getMessage().contains("10 MB"));
    }
    @Test void draftUpdatePreservesIdCreatorDateAndExistingFiles() throws Exception {
        var initial=request().put("status","DRAFT");
        initial.withArray("loanDocuments").addObject().put("documentType","Proof").put("fileIndex",0);
        var created=service.create(initial,List.of(new MockMultipartFile("loanDocuments","proof.pdf","application/pdf",com.los.documentStorage.DocumentTestFiles.pdf())),"creator");
        String id=created.path("id").asText();
        var changed=request().put("status","DRAFT").put("applicationId",id).put("applicationDate","2026-10-15");
        changed.remove("loanDocuments");
        changed.with("statusWorkflow").put("remarks","Revised draft");
        var updated=service.update(id,changed,List.of(),"editor");
        assertEquals(id,updated.path("id").asText());
        assertEquals("creator",updated.path("createdBy").asText());
        assertEquals("2026-10-15",updated.path("applicationDate").asText());
        assertEquals("Revised draft",updated.path("statusWorkflow").path("remarks").asText());
        assertEquals(1,updated.path("loanDocuments").size());
        assertEquals(created.path("loanDocuments").get(0).path("id"),updated.path("loanDocuments").get(0).path("id"));
        assertEquals(1,saved.size());
    }
    @Test void draftCanSubmitUsingPreviouslyUploadedMandatoryDocument() throws Exception {
        when(masters.findAllByOrderByDocumentNameAsc()).thenReturn(List.of(requirement()));
        var initial=request().put("status","DRAFT");
        initial.withArray("loanDocuments").addObject().put("documentMasterId","DM-TEST").put("documentType","Bank Statement").put("fileIndex",0);
        var created=service.create(initial,List.of(new MockMultipartFile("loanDocuments","statement.pdf","application/pdf",com.los.documentStorage.DocumentTestFiles.pdf())),"creator");
        String id=created.path("id").asText();
        var submitted=request().put("applicationId",id);
        submitted.remove("loanDocuments");
        var result=service.update(id,submitted,List.of(),"editor");
        assertEquals("PENDING",result.path("status").asText());
        assertEquals(1,result.path("loanDocuments").size());
    }
    @Test void pendingUpdateKeepsApplicationAndExistingFiles() throws Exception {
        when(masters.findAllByOrderByDocumentNameAsc()).thenReturn(List.of(requirement()));
        var initial=request();
        initial.withArray("loanDocuments").addObject().put("documentMasterId","DM-TEST").put("documentType","Bank Statement").put("fileIndex",0);
        var created=service.create(initial,List.of(new MockMultipartFile("loanDocuments","statement.pdf","application/pdf",com.los.documentStorage.DocumentTestFiles.pdf())),"creator");
        String id=created.path("id").asText();
        var changed=request().put("applicationId",id);
        changed.remove("loanDocuments");
        changed.with("loanDetails").put("loanAmount",120000);
        changed.with("statusWorkflow").put("remarks","Updated pending application");
        var updated=service.update(id,changed,List.of(),"editor");
        assertEquals(id,updated.path("id").asText());
        assertEquals("PENDING",updated.path("status").asText());
        assertEquals("PENDING",updated.path("statusWorkflow").path("status").asText());
        assertEquals(120000,updated.path("loanDetails").path("loanAmount").asInt());
        assertEquals("Updated pending application",updated.path("statusWorkflow").path("remarks").asText());
        assertEquals(created.path("loanDocuments").get(0).path("id"),updated.path("loanDocuments").get(0).path("id"));
        assertEquals("creator",updated.path("createdBy").asText());
        assertEquals(1,saved.size());
    }
    @Test void updateRejectsMismatchedIdAndNonDraftApplication() throws Exception {
        var created=service.create(request().put("status","DRAFT"),List.of(),"creator");
        String id=created.path("id").asText();
        var wrong=request().put("status","DRAFT").put("applicationId","OTHER-ID");
        assertThrows(IllegalArgumentException.class,()->service.update(id,wrong,List.of(),"editor"));
        var submitted=service.create(request(),List.of(),"creator");
        var edit=request().put("status","DRAFT").put("applicationId",submitted.path("id").asText());
        assertThrows(IllegalArgumentException.class,()->service.update(submitted.path("id").asText(),edit,List.of(),"editor"));
        saved.get(submitted.path("id").asText()).setStatus("UNDER_REVIEW");
        edit.put("status","PENDING");
        assertThrows(IllegalArgumentException.class,()->service.update(submitted.path("id").asText(),edit,List.of(),"editor"));
    }
    @Test void cannotCreateApprovedApplication() throws Exception {
        var n=request().put("status","APPROVED");assertThrows(IllegalArgumentException.class,()->service.create(n,List.of(),"admin"));verify(applications,never()).saveAndFlush(any());
    }
    @Test void rejectsUnapprovedProductAndUnavailableBranch() {
        product.put("status","PENDING");assertThrows(IllegalArgumentException.class,()->service.create(request(),List.of(),"admin"));
        product.put("status","APPROVED");product.putArray("availabilityBranches").add("OTHER");assertThrows(IllegalArgumentException.class,()->service.create(request(),List.of(),"admin"));
    }
    @Test void rejectsOutOfRangeLoanAndForeignCustomerDocument() throws Exception {
        var n=request();((ObjectNode)n.path("loanDetails")).put("loanAmount",9999999);assertThrows(IllegalArgumentException.class,()->service.create(n,List.of(),"admin"));
        var other=request();other.withArray("customerDocuments").addObject().put("documentId","FOREIGN-DOC");assertThrows(IllegalArgumentException.class,()->service.create(other,List.of(),"admin"));
    }
    DocumentMaster requirement() {
        DocumentMaster r=new DocumentMaster();r.setId("DM-TEST");r.setDocumentCode("BANK");r.setDocumentName("Bank Statement");r.setStatus("ACTIVE");r.setCreatedAt(java.time.LocalDateTime.now());r.setUpdatedAt(r.getCreatedAt());
        r.setConfigJson("""
            {"customerType":"Both","workflowStages":["Loan Application"],"loanProducts":["Business Loan"],"mandatory":true,"multipleFilesAllowed":false,"allowedFileTypes":["PDF"],"maxFileSizeMb":5,"displayOrder":1}
            """);return r;
    }
    @Test void pendingDocumentChangePreventsSubmissionWithoutBypassingRequirement() throws Exception {
        var document=requirement();
        when(masters.findAllByOrderByDocumentNameAsc()).thenReturn(List.of(document));
        when(masters.pendingApprovalDocumentIds()).thenReturn(List.of(document.getId()));
        var error=assertThrows(IllegalArgumentException.class,()->service.create(request(),List.of(),"admin"));
        assertTrue(error.getMessage().contains("awaiting Document Master approval"));
        assertEquals("DRAFT",service.create(request().put("status","DRAFT"),List.of(),"admin").path("status").asText());
    }
    @Test void pendingProductRequirementCannotBeUploadedInDraftUsingSyntheticName() throws Exception {
        var document=requirement(); product.put("bankStatementRequired","YES");
        when(masters.findAllByOrderByDocumentNameAsc()).thenReturn(List.of(document));
        when(masters.pendingApprovalDocumentIds()).thenReturn(List.of(document.getId()));
        var input=request().put("status","DRAFT");
        input.withArray("loanDocuments").addObject().put("documentMasterId","").put("documentType","Other").put("documentName","Bank Statement").put("fileIndex",0);
        var file=new MockMultipartFile("loanDocuments","proof.pdf","application/pdf",com.los.documentStorage.DocumentTestFiles.pdf());
        assertTrue(assertThrows(IllegalArgumentException.class,()->service.create(input,List.of(file),"admin")).getMessage().contains("awaiting Document Master approval"));
    }
    @Test void earlierProductlessUploadMustMeetRestoredMasterPolicy() throws Exception {
        var draft=request().put("status","DRAFT");
        draft.with("loanDetails").put("loanProduct","");
        draft.withArray("loanDocuments").addObject().put("documentType","Bank Statement").put("fileIndex",0);
        var file=new MockMultipartFile("loanDocuments","statement.png","image/png",com.los.documentStorage.DocumentTestFiles.image("png"));
        var savedDraft=service.create(draft,List.of(file),"admin");
        var document=requirement(); product.put("bankStatementRequired","YES");
        when(masters.findAllByOrderByDocumentNameAsc()).thenReturn(List.of(document));
        var submit=request().put("applicationId",savedDraft.path("id").asText());
        var error=assertThrows(IllegalArgumentException.class,()->service.update(savedDraft.path("id").asText(),submit,List.of(),"admin"));
        assertTrue(error.getMessage().contains("existing file format or size"));
    }
    @Test void optionalPendingDocumentDoesNotBlockLoanSubmission() throws Exception {
        var document=requirement(); document.setConfigJson(document.getConfigJson().replace("\"mandatory\":true","\"mandatory\":false"));
        when(masters.findAllByOrderByDocumentNameAsc()).thenReturn(List.of(document));
        when(masters.pendingApprovalDocumentIds()).thenReturn(List.of(document.getId()));
        assertEquals("PENDING",service.create(request(),List.of(),"admin").path("status").asText());
    }
    @Test void pendingGuarantorDocumentDoesNotBlockWhenThereIsNoGuarantor() throws Exception {
        var document=requirement(); var config=(ObjectNode)mapper.readTree(document.getConfigJson());
        config.put("policyVersion",2); config.putArray("applicantRoles").add("Guarantor");
        document.setConfigJson(config.toString());
        when(masters.findAllByOrderByDocumentNameAsc()).thenReturn(List.of(document));
        when(masters.pendingApprovalDocumentIds()).thenReturn(List.of(document.getId()));
        assertEquals("PENDING",service.create(request(),List.of(),"admin").path("status").asText());
    }
    @Test void pendingOrganisationSpecificPolicyRequiresConstitution() throws Exception {
        var document=requirement();
        var config=(ObjectNode)mapper.readTree(document.getConfigJson());
        config.put("policyVersion",2); config.putArray("organisationTypes").add("Partnership");
        document.setConfigJson(config.toString());
        when(masters.findAllByOrderByDocumentNameAsc()).thenReturn(List.of(document));
        when(masters.pendingApprovalDocumentIds()).thenReturn(List.of(document.getId()));
        assertTrue(assertThrows(IllegalArgumentException.class,()->service.create(request(),List.of(),"admin")).getMessage().contains("constitution"));
    }
    @Test void mandatoryDocumentsEnforcedButDraftAllowed() throws Exception {
        when(masters.findAllByOrderByDocumentNameAsc()).thenReturn(List.of(requirement()));assertThrows(IllegalArgumentException.class,()->service.create(request(),List.of(),"admin"));
        assertEquals("DRAFT",service.create(request().put("status","DRAFT"),List.of(),"admin").path("status").asText());
    }
    @Test void msmeProductRequiredDocumentCanBeUploadedWithoutDocumentMaster() throws Exception {
        product.put("category","MSME_LOAN").put("itrRequired","YES").put("bankStatementRequired","NO");
        var missing=assertThrows(IllegalArgumentException.class,()->service.create(request(),List.of(),"admin"));
        assertTrue(missing.getMessage().contains("ITR"));
        var input=request();
        input.withArray("loanDocuments").addObject().put("documentMasterId","").put("documentType","Other").put("documentName","ITR").put("fileIndex",0);
        var uploaded=new MockMultipartFile("loanDocuments","itr.pdf","application/pdf",com.los.documentStorage.DocumentTestFiles.pdf());
        var result=service.create(input,List.of(uploaded),"admin");
        assertEquals("PENDING",result.path("status").asText());
        assertEquals("ITR",result.path("loanDocuments").get(0).path("documentType").asText());
        assertEquals("ITR",result.path("documentRequirements").get(0).path("documentName").asText());
    }
    @Test void productDocumentFlagsAreEnforcedOnSubmissionAcrossLoanTypes() throws Exception {
        for(String[] rule:new String[][]{
            {"BUSINESS_LOAN","bankStatementRequired","Bank Statement"},
            {"TRACTOR_LOAN","tractorInvoiceRequired","Tractor Invoice"},
            {"FARM_EQUIPMENT_LOAN","farmEquipmentInvoiceRequired","Farm Equipment Invoice"},
            {"ALLIED_AGRICULTURE_LOANS","alliedProjectReportRequired","Project Report"},
            {"OD","odStockStatementRequired","Stock Statement"},
            {"CC","ccStockStatementRequired","Stock Statement"},
            {"HOME_LOAN","guarantorDocumentsRequired","Guarantor Document"}}) {
            product.put("category",rule[0]).put(rule[1],"YES");
            var missing=assertThrows(IllegalArgumentException.class,()->service.create(request(),List.of(),"admin"),rule[0]);
            assertTrue(missing.getMessage().contains(rule[2]),rule[0]);
            assertEquals("DRAFT",service.create(request().put("status","DRAFT"),List.of(),"admin").path("status").asText(),rule[0]);
            var input=request();
            input.withArray("loanDocuments").addObject().put("documentMasterId","").put("documentType","Other").put("documentName",rule[2]).put("fileIndex",0);
            var file=new MockMultipartFile("loanDocuments","proof.pdf","application/pdf",com.los.documentStorage.DocumentTestFiles.pdf());
            var result=service.create(input,List.of(file),"admin");
            assertEquals("PENDING",result.path("status").asText(),rule[0]);
            assertEquals(rule[2],result.path("loanDocuments").get(result.path("loanDocuments").size()-1).path("documentType").asText(),rule[0]);
            product.remove(rule[1]);
        }
    }
    @Test void productFlagPromotesOnlyMatchedMasterDocumentAndPreservesPolicy() throws Exception {
        var master=requirement();
        master.setConfigJson("""
            {"customerType":"Both","workflowStages":["Loan Application"],"loanProducts":["Business Loan"],
             "mandatory":false,"multipleFilesAllowed":false,"allowedFileTypes":["PDF"],"maxFileSizeMb":2,"displayOrder":1,
             "documentTypeAssignments":[{"documentType":"Income Proof","documentNames":["Bank Statement","Optional Salary Slip"]}]}
            """);
        when(masters.findAllByOrderByDocumentNameAsc()).thenReturn(List.of(master));
        product.put("bankStatementRequired","YES");
        assertTrue(assertThrows(IllegalArgumentException.class,()->service.create(request(),List.of(),"admin")).getMessage().contains("Bank Statement"));
        var input=request();
        input.withArray("loanDocuments").addObject().put("documentMasterId","DM-TEST").put("documentType","Income Proof").put("documentName","Bank Statement").put("fileIndex",0);
        var result=service.create(input,List.of(new MockMultipartFile("loanDocuments","bank.pdf","application/pdf",com.los.documentStorage.DocumentTestFiles.pdf())),"admin");
        assertEquals("PENDING",result.path("status").asText());
        assertEquals(1,result.path("documentRequirements").size());
        assertEquals("Bank Statement",result.path("documentRequirements").get(0).path("productMandatoryNames").path("Bank Statement").asText());
        assertEquals(2,result.path("documentRequirements").get(0).path("maxFileSizeMb").asInt());
    }
    @Test void previouslyUploadedProductDocumentRemainsValidWhenMatchingMasterIsAdded() throws Exception {
        product.put("category","MSME_LOAN").put("itrRequired","YES");
        var input=request().put("status","DRAFT");
        input.withArray("loanDocuments").addObject().put("documentMasterId","").put("documentType","Other").put("documentName","ITR").put("fileIndex",0);
        var draft=service.create(input,List.of(new MockMultipartFile("loanDocuments","itr.pdf","application/pdf",com.los.documentStorage.DocumentTestFiles.pdf())),"admin");
        var master=requirement();
        master.setConfigJson("""
            {"customerType":"Both","workflowStages":["Loan Application"],"loanProducts":["MSME Loan"],
             "mandatory":false,"multipleFilesAllowed":false,"allowedFileTypes":["PDF"],"maxFileSizeMb":2,"displayOrder":1,
             "documentTypeAssignments":[{"documentType":"Income Proof","documentNames":["Income Tax Return"]}]}
            """);
        when(masters.findAllByOrderByDocumentNameAsc()).thenReturn(List.of(master));
        var submit=draft.deepCopy().put("status","PENDING");
        submit.remove("loanDocuments");
        var result=service.update(draft.path("id").asText(),submit,List.of(),"admin");
        assertEquals("PENDING",result.path("status").asText());
        assertEquals(1,result.path("loanDocuments").size());
        assertEquals("ITR",result.path("documentRequirements").get(0).path("productMandatoryNames").path("Income Tax Return").asText());
    }
    @Test void previouslyUploadedMasterDocumentRemainsValidWhenProductUsesDefaultRequirement() throws Exception {
        product.put("category","MSME_LOAN").put("itrRequired","YES");
        var master=requirement();
        master.setConfigJson("""
            {"customerType":"Both","workflowStages":["Loan Application"],"loanProducts":["MSME Loan"],
             "mandatory":false,"multipleFilesAllowed":false,"allowedFileTypes":["PDF"],"maxFileSizeMb":2,"displayOrder":1,
             "documentTypeAssignments":[{"documentType":"Income Proof","documentNames":["Income Tax Return"]}]}
            """);
        when(masters.findAllByOrderByDocumentNameAsc()).thenReturn(List.of(master));
        var input=request().put("status","DRAFT");
        input.withArray("loanDocuments").addObject().put("documentMasterId","DM-TEST").put("documentType","Income Proof").put("documentName","Income Tax Return").put("fileIndex",0);
        var draft=service.create(input,List.of(new MockMultipartFile("loanDocuments","itr.pdf","application/pdf",com.los.documentStorage.DocumentTestFiles.pdf())),"admin");
        when(masters.findAllByOrderByDocumentNameAsc()).thenReturn(List.of());
        var submit=draft.deepCopy().put("status","PENDING");
        submit.remove("loanDocuments");
        var result=service.update(draft.path("id").asText(),submit,List.of(),"admin");
        assertEquals("PENDING",result.path("status").asText());
        assertEquals(1,result.path("loanDocuments").size());
        assertEquals("ITR",result.path("documentRequirements").get(0).path("documentName").asText());
    }
    @Test void productCodeAssignedDocumentIsRequiredOnSubmission() throws Exception {
        var master=requirement();var config=(ObjectNode)mapper.readTree(master.getConfigJson());config.putArray("loanProducts").add("BP001");master.setConfigJson(config.toString());
        when(masters.findAllByOrderByDocumentNameAsc()).thenReturn(List.of(master));
        assertThrows(IllegalArgumentException.class,()->service.create(request(),List.of(),"admin"));
        verify(applications,never()).saveAndFlush(any());
    }
    @Test void uploadSavedAgainstMasterAndPendingVerification() throws Exception {
        when(masters.findAllByOrderByDocumentNameAsc()).thenReturn(List.of(requirement()));var n=request();n.withArray("loanDocuments").addObject().put("documentMasterId","DM-TEST").put("documentType","Bank Statement").put("fileIndex",0);
        var r=service.create(n,List.of(new MockMultipartFile("loanDocuments","statement.pdf","application/pdf",com.los.documentStorage.DocumentTestFiles.pdf())),"admin");
        assertEquals("DM-TEST",r.path("loanDocuments").get(0).path("documentMasterId").asText());assertEquals("Pending",r.path("loanDocuments").get(0).path("status").asText());verify(storage).upload(anyString(),any(),eq("application/pdf"));
    }
    @Test void duplicateLoanFileInTheSameSubmissionIsRejected() throws Exception {
        var input=request().put("status","DRAFT");
        input.withArray("loanDocuments").addObject().put("documentType","Proof").put("fileIndex",0);
        input.withArray("loanDocuments").addObject().put("documentType","Proof").put("fileIndex",1);
        byte[] content=com.los.documentStorage.DocumentTestFiles.pdf();
        var first=new MockMultipartFile("loanDocuments","first.pdf","application/pdf",content);
        var renamed=new MockMultipartFile("loanDocuments","renamed.pdf","application/pdf",content);
        var error=assertThrows(IllegalArgumentException.class,()->service.create(input,List.of(first,renamed),"admin"));
        assertTrue(error.getMessage().contains("already been added"),error.getMessage());
        verify(storage,never()).upload(anyString(),any(),anyString());
    }
    @Test void theSameLoanFileForDifferentDocumentTypesIsRejectedBeforeStorage() throws Exception {
        var input=request().put("status","DRAFT");
        input.withArray("loanDocuments").addObject().put("documentType","Income Proof").put("fileIndex",0);
        input.withArray("loanDocuments").addObject().put("documentType","Address Proof").put("fileIndex",1);
        byte[] content=com.los.documentStorage.DocumentTestFiles.pdf();
        var file=new MockMultipartFile("loanDocuments","proof.pdf","application/pdf",content);
        var error=assertThrows(IllegalArgumentException.class,()->service.create(input,List.of(file,file),"admin"));
        assertTrue(error.getMessage().contains("already"),error.getMessage());
        verify(storage,never()).upload(anyString(),any(),anyString());
    }
    @Test void duplicateExistingFileForDifferentRequirementIsRejectedBeforeStorage() throws Exception {
        var initial=request().put("status","DRAFT");
        initial.withArray("loanDocuments").addObject().put("documentType","Income Proof").put("fileIndex",0);
        byte[] content=com.los.documentStorage.DocumentTestFiles.pdf();
        var file=new MockMultipartFile("loanDocuments","proof.pdf","application/pdf",content);
        var created=service.create(initial,List.of(file),"admin");
        when(storage.download(anyString(),any())).thenReturn(new DocumentStorageService.StoredContent(content,"application/pdf"));
        var edit=request().put("status","DRAFT").put("applicationId",created.path("id").asText());
        edit.withArray("loanDocuments").addObject().put("documentType","Address Proof").put("fileIndex",0);
        var error=assertThrows(IllegalArgumentException.class,()->service.update(created.path("id").asText(),edit,List.of(file),"admin"));
        assertTrue(error.getMessage().contains("already"),error.getMessage());
        verify(storage,times(1)).upload(anyString(),any(),anyString());
    }
    @Test void duplicateLoanFileInAnExistingApplicationIsRejected() throws Exception {
        var input=request().put("status","DRAFT");
        input.withArray("loanDocuments").addObject().put("documentType","Proof").put("fileIndex",0);
        byte[] content=com.los.documentStorage.DocumentTestFiles.pdf();
        var first=new MockMultipartFile("loanDocuments","first.pdf","application/pdf",content);
        var created=service.create(input,List.of(first),"admin");
        when(storage.download(anyString(),any())).thenReturn(new DocumentStorageService.StoredContent(content,"application/pdf"));
        var again=request().put("status","DRAFT").put("applicationId",created.path("id").asText());
        again.withArray("loanDocuments").addObject().put("documentType","Proof").put("fileIndex",0);
        var error=assertThrows(IllegalArgumentException.class,()->service.update(created.path("id").asText(),again,List.of(new MockMultipartFile("loanDocuments","renamed.pdf","application/pdf",content)),"admin"));
        assertTrue(error.getMessage().contains("already been added"),error.getMessage());
        assertEquals(1,savedFiles.size());
    }
    @Test void corruptPdfIsRejectedBeforeLoanFileStorage() throws Exception {
        var input=request().put("status","DRAFT");
        input.withArray("loanDocuments").addObject().put("documentType","Proof").put("fileIndex",0);
        var corrupt=new MockMultipartFile("loanDocuments","broken.pdf","application/pdf","%PDF-1.7 broken".getBytes());
        assertThrows(IllegalArgumentException.class,()->service.create(input,List.of(corrupt),"admin"));
        verify(storage,never()).upload(anyString(),any(),anyString());
    }
    @Test void corruptPdfIsRejectedWhenEditingALoan() throws Exception {
        var created=service.create(request().put("status","DRAFT"),List.of(),"admin");
        var input=request().put("status","DRAFT");
        input.withArray("loanDocuments").addObject().put("documentType","Proof").put("fileIndex",0);
        var corrupt=new MockMultipartFile("loanDocuments","broken.pdf","application/pdf","%PDF-1.7 broken".getBytes());
        assertThrows(IllegalArgumentException.class,()->service.update(created.path("id").asText(),input,List.of(corrupt),"admin"));
        verify(storage,never()).upload(anyString(),any(),anyString());
    }
    @Test void metadataOnlyUploadsAndFakePdfRejected() throws Exception {
        var n=request();n.withArray("loanDocuments").addObject().put("documentType","Proof").put("fileIndex",0);
        assertThrows(IllegalArgumentException.class,()->service.create(n,List.of(),"admin"));assertThrows(IllegalArgumentException.class,()->service.create(n,List.of(new MockMultipartFile("loanDocuments","fake.pdf","application/pdf","<html>".getBytes())),"admin"));verifyNoInteractions(storage);
    }
    @Test void rollbackCleansUpUploadedObjects() throws Exception {
        var n=request();n.withArray("loanDocuments").addObject().put("documentType","Proof").put("fileIndex",0);TransactionSynchronizationManager.initSynchronization();
        try {service.create(n,List.of(new MockMultipartFile("loanDocuments","proof.pdf","application/pdf",com.los.documentStorage.DocumentTestFiles.pdf())),"admin");TransactionSynchronizationManager.getSynchronizations().forEach(s->s.afterCompletion(TransactionSynchronization.STATUS_ROLLED_BACK));verify(storage).delete(anyString(),eq("v1"));}
        finally{TransactionSynchronizationManager.clearSynchronization();}
    }
    @Test void downloadRequiresMatchingApplicationAndFile() throws Exception {
        String id=service.create(request(),List.of(),"admin").path("id").asText();assertThrows(com.los.origination.OriginationException.class,()->service.download(id,"FOREIGN-FILE"));verify(storage,never()).download(anyString(),anyString());
    }
    @Test void deleteLoanDocumentChecksOwnershipAndStatusAndUpdatesApplication() throws Exception {
        var n=request();n.withArray("loanDocuments").addObject().put("documentType","Proof").put("fileIndex",0);
        var created=service.create(n,List.of(new MockMultipartFile("loanDocuments","proof.pdf","application/pdf",com.los.documentStorage.DocumentTestFiles.pdf())),"admin");
        var id=created.path("id").asText();var file=savedFiles.get(0);
        assertThrows(com.los.origination.OriginationException.class,()->service.deleteDocument(id,"FOREIGN", "admin"));
        saved.get(id).setStatus("APPROVED");
        assertThrows(IllegalArgumentException.class,()->service.deleteDocument(id,file.getId(),"admin"));
        verify(storage,never()).delete(anyString(),any());
        saved.get(id).setStatus("PENDING");
        var updated=service.deleteDocument(id,file.getId(),"editor");
        assertEquals(0,updated.path("loanDocuments").size());
        assertEquals("editor",saved.get(id).getUpdatedBy());
        verify(storage).delete(file.getStorageObjectName(),file.getStorageVersion());
    }
    @Test void failedStorageDeletionDoesNotRemoveLoanDocument() throws Exception {
        var n=request();n.withArray("loanDocuments").addObject().put("documentType","Proof").put("fileIndex",0);
        var created=service.create(n,List.of(new MockMultipartFile("loanDocuments","proof.pdf","application/pdf",com.los.documentStorage.DocumentTestFiles.pdf())),"admin");
        var file=savedFiles.get(0);
        doThrow(new IllegalStateException("Storage unavailable")).when(storage).delete(anyString(),any());
        assertThrows(IllegalStateException.class,()->service.deleteDocument(created.path("id").asText(),file.getId(),"admin"));
        assertEquals(1,savedFiles.size());verify(files,never()).delete(any(LoanApplicationFile.class));
    }
    @Test void multipartTextPayloadBindsThroughController() throws Exception {
        var n=request();n.withArray("loanDocuments").addObject().put("documentType","Proof").put("fileIndex",0);
        var mvc=MockMvcBuilders.standaloneSetup(new LoanApplicationController(service,mapper)).build();
        mvc.perform(multipart("/api/loan-applications").file(new MockMultipartFile("loanDocuments","proof.pdf","application/pdf",com.los.documentStorage.DocumentTestFiles.pdf())).param("payload",n.toString()).principal(()->"admin"))
            .andExpect(status().isCreated()).andExpect(jsonPath("$.loanDocuments[0].status").value("Pending"));
    }
    @Test void multipartDraftUpdateAppendsFilesViaPutRoute() throws Exception {
        var created=service.create(request().put("status","DRAFT"),List.of(),"creator");
        String id=created.path("id").asText();
        var changed=request().put("status","DRAFT").put("applicationId",id);
        changed.withArray("loanDocuments").addObject().put("documentType","Proof").put("fileIndex",0);
        var mvc=MockMvcBuilders.standaloneSetup(new LoanApplicationController(service,mapper)).build();
        mvc.perform(multipart("/api/loan-applications/"+id)
            .file(new MockMultipartFile("loanDocuments","proof.pdf","application/pdf",com.los.documentStorage.DocumentTestFiles.pdf()))
            .param("payload",changed.toString()).principal(()->"editor")
            .with(request->{request.setMethod("PUT");return request;}))
            .andExpect(status().isOk()).andExpect(jsonPath("$.loanDocuments[0].status").value("Pending"));
        assertEquals(1,saved.size());
    }
    ObjectNode simplifiedDocumentRequest() throws Exception {
        return (ObjectNode)mapper.readTree("""
            {"documentCode":"BANK","documentName":"Bank Statement","documentType":"Bank Statement","description":"Recent statement",
             "customerType":"Organisation","loanProducts":["BUSINESS_LOAN"],"workflowStages":["Loan Application"],"mandatory":true,"status":"ACTIVE"}
            """);
    }
    void persistMasterInMemory() {
        when(masters.saveAndFlush(any())).thenAnswer(call->{DocumentMaster r=call.getArgument(0);r.setVersion(1L);when(masters.findById(r.getId())).thenReturn(Optional.of(r));return r;});
    }
    @Test void simplifiedDeveloperPayloadCreatesWithSafeUploadDefaults() throws Exception {
        persistMasterInMemory();
        var response=assertDoesNotThrow(()->documents.save(null,simplifiedDocumentRequest(),"admin"));
        assertEquals("Organisation",response.path("customerType").asText());
        assertEquals("BUSINESS_LOAN",response.path("loanProducts").get(0).asText());
        assertTrue(response.path("allowedFileTypes").isArray());
        assertTrue(response.path("verificationRequired").asBoolean());
        assertFalse(response.path("multipleFilesAllowed").asBoolean());
        assertEquals(10,response.path("maxFileSizeMb").asInt());
    }
    @Test void simplifiedUpdatePreservesExistingHiddenPolicies() throws Exception {
        persistMasterInMemory();
        var input=simplifiedDocumentRequest();input.put("maxFileSizeMb",2).put("validityMonths",6).put("multipleFilesAllowed",true);
        input.putArray("allowedFileTypes").add("PDF");
        var first=documents.save(null,input,"admin");
        var edited=documents.save(first.path("id").asText(),simplifiedDocumentRequest().put("documentName","Updated statement"),"admin");
        assertEquals(2,edited.path("maxFileSizeMb").asInt());assertEquals(6,edited.path("validityMonths").asInt());
        assertTrue(edited.path("multipleFilesAllowed").asBoolean());assertEquals(1,edited.path("allowedFileTypes").size());
        assertEquals("Updated statement",edited.path("documentName").asText());
    }
    @Test void codedProductTypeMatchesLoanAndStillEnforcesMandatoryUpload() throws Exception {
        var master=requirement();var config=(ObjectNode)mapper.readTree(master.getConfigJson());config.putArray("loanProducts").add("BUSINESS_LOAN");master.setConfigJson(config.toString());
        when(masters.findAllByOrderByDocumentNameAsc()).thenReturn(List.of(master));
        assertEquals(1,documents.requirements("Organisation","LP-TEST","Business Loan").size());
        assertThrows(IllegalArgumentException.class,()->service.create(request(),List.of(),"admin"));
        assertEquals(0,documents.requirements("Organisation","LP-TEST","Personal Loan").size());
    }
    @Test void searchByCustomerTypeFindsDocumentMaster() {
        var master=requirement();master.setConfigJson(master.getConfigJson().replace("Both","Organisation"));when(masters.findAllByOrderByDocumentNameAsc()).thenReturn(List.of(master));
        assertEquals(1,documents.list("organisation","ACTIVE",1,500).size());
        assertEquals(0,documents.list("individual","ACTIVE",1,500).size());
    }
    ObjectNode groupedDocumentRequest() throws Exception {
        return (ObjectNode)mapper.readTree("""
            {"documentCode":"BUSINESS-DOCS","documentName":"Browser summary","documentTypes":["Income Proof"],
             "documentTypeAssignments":[{"documentType":"Income Proof","documentNames":["Salary Slip","Tax Return"]}],
             "loanProduct":"Business Loan","customerType":"Organisation","workflowStages":["Loan Application"],
             "mandatory":true,"status":"ACTIVE"}
            """);
    }
    @Test void groupedDocumentMasterRoundTripAndApplicability() throws Exception {
        persistMasterInMemory();
        var created=documents.save(null,groupedDocumentRequest(),"admin");
        assertEquals("Salary Slip, Tax Return",created.path("documentName").asText());
        assertEquals(2,created.path("documentTypeAssignments").get(0).path("documentNames").size());
        var row=masters.findById(created.path("id").asText()).orElseThrow();
        when(masters.findAllByOrderByDocumentNameAsc()).thenReturn(List.of(row));
        assertEquals(1,documents.requirements("Organisation","LP-TEST","BUSINESS_LOAN").size());
        assertEquals(0,documents.requirements("Organisation","LP-TEST","HOME_LOAN").size());
        assertEquals(1,documents.list("Tax Return","ACTIVE",1,500).size());
        var noProduct=groupedDocumentRequest();noProduct.remove("loanProduct");
        assertThrows(IllegalArgumentException.class,()->documents.save(null,noProduct,"admin"));
        var duplicate=groupedDocumentRequest();
        ((ObjectNode)duplicate.path("documentTypeAssignments").get(0)).putArray("documentNames").add("Salary Slip").add("salary slip");
        assertThrows(IllegalArgumentException.class,()->documents.save(null,duplicate,"admin"));
    }
    @Test void groupedDocumentMasterKeepsEveryTypeAndName() throws Exception {
        persistMasterInMemory();
        var input=groupedDocumentRequest();
        input.withArray("documentTypeAssignments").addObject().put("documentType","Address Proof")
            .putArray("documentNames").add("Utility Bill");
        var saved=documents.save(null,input,"admin");
        var reread=documents.get(saved.path("id").asText());
        assertEquals(2,reread.path("documentTypes").size());
        assertEquals(2,reread.path("documentTypeAssignments").size());
        assertEquals("Utility Bill",reread.path("documentTypeAssignments").get(1).path("documentNames").get(0).asText());
        assertEquals("Salary Slip, Tax Return, Utility Bill",reread.path("documentName").asText());
    }
    @Test void documentMasterSupportsMultipleLoanTypesAndKeepsLegacyAssignments() throws Exception {
        persistMasterInMemory();
        var input=groupedDocumentRequest();
        input.put("loanProduct","");
        input.putArray("loanProducts").add("BUSINESS_LOAN").add("HOME_LOAN");
        var saved=documents.save(null,input,"admin");
        var reread=documents.get(saved.path("id").asText());
        assertEquals(2,reread.path("loanProducts").size());
        var row=masters.findById(saved.path("id").asText()).orElseThrow();
        when(masters.findAllByOrderByDocumentNameAsc()).thenReturn(List.of(row));
        assertEquals(1,documents.requirements("Organisation","LP-TEST","BUSINESS_LOAN").size());
        assertEquals(1,documents.requirements("Organisation","LP-TEST","HOME_LOAN").size());
        assertEquals(0,documents.requirements("Organisation","LP-TEST","GOLD_LOAN").size());
        assertEquals(2,documents.status(saved.path("id").asText(),"INACTIVE","admin").path("loanProducts").size());
        var duplicate=groupedDocumentRequest();
        duplicate.putArray("loanProducts").add("HOME_LOAN").add("home loan");
        assertThrows(IllegalArgumentException.class,()->documents.save(null,duplicate,"admin"));
    }
    @Test void namedDocumentAppearsForSelectedLoanTypesAndAcceptsUpload() throws Exception {
        persistMasterInMemory();
        var input=groupedDocumentRequest();
        input.put("loanProduct","");
        input.putArray("loanProducts").add("BUSINESS_LOAN").add("HOME_LOAN");
        input.putArray("documentTypeAssignments").addObject().put("documentType","Other")
            .putArray("documentNames").add("PAN Card");
        var created=documents.save(null,input,"admin");
        var row=masters.findById(created.path("id").asText()).orElseThrow();
        when(masters.findAllByOrderByDocumentNameAsc()).thenReturn(List.of(row));
        assertEquals("PAN Card",documents.requirements("Organisation","LP-TEST","BUSINESS_LOAN").get(0).path("documentName").asText());
        assertEquals(1,documents.requirements("Organisation","LP-TEST","HOME_LOAN").size());
        assertEquals(0,documents.requirements("Organisation","LP-TEST","GOLD_LOAN").size());
        var application=request();
        application.withArray("loanDocuments").addObject().put("documentMasterId",created.path("id").asText())
            .put("documentType","Other").put("documentName","PAN Card").put("fileIndex",0);
        var pdf=new MockMultipartFile("loanDocuments","pan.pdf","application/pdf",com.los.documentStorage.DocumentTestFiles.pdf());
        var result=service.create(application,List.of(pdf),"admin");
        assertEquals("PAN Card",result.path("loanDocuments").get(0).path("documentName").asText());
    }
    @Test void groupedUploadsRequireEachNameAndRejectUnassignedNames() throws Exception {
        persistMasterInMemory();
        var created=documents.save(null,groupedDocumentRequest(),"admin");
        var row=masters.findById(created.path("id").asText()).orElseThrow();
        when(masters.findAllByOrderByDocumentNameAsc()).thenReturn(List.of(row));
        String id=created.path("id").asText();
        var one=request();
        one.withArray("loanDocuments").addObject().put("documentMasterId",id).put("documentType","Income Proof").put("documentName","Salary Slip").put("fileIndex",0);
        var pdf=new MockMultipartFile("loanDocuments","salary.pdf","application/pdf",com.los.documentStorage.DocumentTestFiles.pdf());
        assertTrue(assertThrows(IllegalArgumentException.class,()->service.create(one,List.of(pdf),"admin")).getMessage().contains("Tax Return"));
        var invalid=request();
        invalid.withArray("loanDocuments").addObject().put("documentMasterId",id).put("documentType","Income Proof").put("documentName","Passport").put("fileIndex",0);
        assertThrows(IllegalArgumentException.class,()->service.create(invalid,List.of(pdf),"admin"));
        var both=request();
        both.withArray("loanDocuments").addObject().put("documentMasterId",id).put("documentType","Income Proof").put("documentName","Salary Slip").put("fileIndex",0);
        both.withArray("loanDocuments").addObject().put("documentMasterId",id).put("documentType","Income Proof").put("documentName","Tax Return").put("fileIndex",1);
        var result=service.create(both,List.of(pdf,new MockMultipartFile("loanDocuments","tax.pdf","application/pdf",com.los.documentStorage.DocumentTestFiles.pdf())),"admin");
        assertEquals(2,result.path("loanDocuments").size());
        assertEquals("Salary Slip",result.path("loanDocuments").get(0).path("documentType").asText());
        assertEquals("Salary Slip",result.path("loanDocuments").get(0).path("documentName").asText());
        assertEquals("Income Proof",result.path("loanDocuments").get(0).path("documentCategory").asText());
        assertEquals("Tax Return",result.path("loanDocuments").get(1).path("documentType").asText());
    }
    @Test void documentMasterRoundTripAndDeletionGuard() throws Exception {
        when(masters.saveAndFlush(any())).thenAnswer(call->{DocumentMaster r=call.getArgument(0);r.setVersion(1L);when(masters.findById(r.getId())).thenReturn(Optional.of(r));return r;});
        var n=mapper.readTree("""
            {"documentCode":"PROOF","documentName":"Proof","documentType":"Income Proof","customerType":"Both","personRoles":["Primary Applicant"],
            "loanProducts":["Personal Loan"],"workflowStages":["Loan Application"],"mandatory":true,"multipleFilesAllowed":false,"allowedFileTypes":["PDF"],
            "maxFileSizeMb":5,"verificationRequired":true,"validityMonths":12,"renewalRequired":false,"displayOrder":1,"status":"ACTIVE"}
            """);
        var r=documents.save(null,n,"admin");String id=r.path("id").asText();assertEquals(12,documents.get(id).path("validityMonths").asInt());
        assertEquals("INACTIVE",documents.status(id,"INACTIVE","admin").path("status").asText());when(files.existsByDocumentMasterId(id)).thenReturn(true);assertThrows(com.los.origination.OriginationException.class,()->documents.delete(id));
    }
}
