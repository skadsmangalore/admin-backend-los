package com.los.documentMaster;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.los.origination.JsonFields;
import com.los.origination.OriginationException;
import com.los.loanApplication.LoanApplicationFileRepository;
import com.los.customerRepository.CustomerDocumentRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;
import static com.los.origination.JsonFields.*;

@Service @Transactional
public class DocumentMasterService {
    static boolean appliesToCustomer(JsonNode record,String customerType,String constitution,LocalDate today) {
        LocalDate from=date(record,"effectiveFrom"),to=date(record,"effectiveTo");
        return "ACTIVE".equals(record.path("status").asText()) && contains(record.path("workflowStages"),"Customer Onboarding")
            && (from==null || !today.isBefore(from)) && (to==null || !today.isAfter(to))
            && ("Both".equals(record.path("customerType").asText()) || customerType.equalsIgnoreCase(record.path("customerType").asText()))
            && (record.path("policyVersion").asInt()!=2 || contains(record.path("applicantRoles"),"Primary Applicant"))
            && DocumentProductMapping.matchesOrganisation(record,customerType,constitution);
    }
    private static final Set<String> DOCUMENT_TYPES=Set.of("Identity Proof","Address Proof","Income Proof","Employment Proof","Bank Statement","Property Document","Business Proof","Other");
    private final DocumentMasterRepository repository;
    private final LoanApplicationFileRepository files;
    private final CustomerDocumentRepository customerFiles;
    private final ObjectMapper mapper;
    public DocumentMasterService(DocumentMasterRepository repository, LoanApplicationFileRepository files, CustomerDocumentRepository customerFiles, ObjectMapper mapper) {
        this.repository=repository; this.files=files; this.customerFiles=customerFiles; this.mapper=mapper;
    }
    @Transactional(readOnly=true)
    public List<ObjectNode> list(String search, String status, int page, int size) {
        if (page<1 || size<1 || size>500) throw new IllegalArgumentException("Invalid page or pageSize (maximum 500)");
        String query=search.toLowerCase(Locale.ROOT).trim();
        Set<String> pending=new HashSet<>(repository.pendingApprovalDocumentIds());
        return repository.findAllByOrderByDocumentNameAsc().stream().map(this::response)
            .peek(n->n.put("approvalPending",pending.contains(n.path("id").asText())))
            .filter(n->status.isBlank() || status.equals("ALL") || n.path("status").asText().equals(status))
            .filter(n->query.isEmpty() || (n.path("documentName").asText()+" "+n.path("documentCode").asText()+" "+n.path("documentType").asText()+" "+n.path("documentTypeAssignments")+" "+n.path("customerType").asText()+" "+n.path("loanProduct").asText()+" "+n.path("loanProducts")).toLowerCase(Locale.ROOT).contains(query))
            .sorted(Comparator.comparingInt(n->n.path("displayOrder").asInt()))
            .skip((long)(page-1)*size).limit(size).toList();
    }
    @Transactional(readOnly=true)
    public ObjectNode get(String id) { return response(find(id)); }
    @Transactional(readOnly=true)
    public String previewDocumentCode(String category) {
        String prefix=documentCodePrefix(category);
        Long previous=repository.readDocumentCodeCounter(prefix);
        if(previous==null)throw new IllegalStateException("Document code counter is not initialized; check database migrations.");
        return formatDocumentCode(prefix,nextAvailableDocumentCode(prefix,previous));
    }
    public ObjectNode save(String id, JsonNode input, String actor) {
        repository.lockForNameValidation();
        DocumentMaster row=id==null?new DocumentMaster():find(id);
        if(id!=null && read(mapper,row.getConfigJson()).path("policyVersion").asInt()==2 && input.path("policyVersion").asInt()!=2)
            throw new IllegalArgumentException("The document policy cannot be downgraded; submit its complete current settings.");
        ObjectNode stored=id==null?null:read(mapper,row.getConfigJson());
        ObjectNode incoming=withUploadDefaults(object(input),stored);
        incoming.remove("approvalPending");
        JsonNode generateFlag=incoming.path("generateDocumentCode");
        if(!generateFlag.isMissingNode() && !generateFlag.isBoolean())throw new IllegalArgumentException("Invalid document code request.");
        boolean generateCode=id==null && generateFlag.asBoolean(false);
        if(generateFlag.asBoolean(false) && (id!=null || incoming.path("policyVersion").asInt()!=2))
            throw new IllegalArgumentException("A new category code can only be requested when creating a document.");
        incoming.remove("generateDocumentCode");
        if(generateCode)incoming.put("documentCode","PENDING");
        if(id!=null && incoming.path("policyVersion").asInt()==2)incoming.put("documentCode",row.getDocumentCode());
        normalizeProductCodes(incoming,stored);
        ObjectNode config=validated(incoming);
        validateTextLengths(config,stored);
        if (id!=null && input.has("version") && !Objects.equals(row.getVersion(),input.path("version").longValue()))
            throw new ObjectOptimisticLockingFailureException(DocumentMaster.class,id);
        if (id==null) { row.setId((config.path("policyVersion").asInt()==2?"":"DM-")+UUID.randomUUID()); row.setCreatedAt(LocalDateTime.now()); row.setCreatedBy(actor); }
        validateUniqueNames(config, id==null?null:row);
        boolean categoryChanged=id!=null && stored.path("policyVersion").asInt()==2
            && !stored.path("documentCategory").asText("").trim().equalsIgnoreCase(config.path("documentCategory").asText("").trim());
        String code=generateCode || categoryChanged ? nextDocumentCode(config.path("documentCategory").asText())
            : text(config,"documentCode",60).toUpperCase(Locale.ROOT);
        if(repository.existsByDocumentCodeIgnoreCaseAndIdNot(code,row.getId())) {
            if(id!=null || config.path("policyVersion").asInt()==2)throw new OriginationException(HttpStatus.CONFLICT,"Document code already exists");
            code=code.substring(0,Math.min(50,code.length()))+"-"+row.getId().substring(3,11).toUpperCase(Locale.ROOT);
        }
        config.put("documentCode",code);
        String name=config.path("documentName").asText();
        row.setDocumentCode(code); row.setDocumentName(name.length()>200?name.substring(0,197)+"...":name); row.setStatus(config.path("status").asText());
        row.setConfigJson(config.toString()); row.setUpdatedAt(LocalDateTime.now()); row.setUpdatedBy(actor);
        return response(repository.saveAndFlush(row));
    }
    /** Validate a proposed change without making it effective or consuming a code. */
    public void validateProposal(String id, JsonNode input) {
        repository.lockForNameValidation();
        DocumentMaster row=id==null?null:find(id);
        ObjectNode stored=row==null?null:read(mapper,row.getConfigJson());
        if(row!=null && stored.path("policyVersion").asInt()==2 && input.path("policyVersion").asInt()!=2)
            throw new IllegalArgumentException("The document policy cannot be downgraded; submit its complete current settings.");
        ObjectNode incoming=withUploadDefaults(object(input),stored);
        incoming.remove("approvalPending");
        JsonNode flag=incoming.path("generateDocumentCode");
        if(!flag.isMissingNode() && !flag.isBoolean())throw new IllegalArgumentException("Invalid document code request.");
        boolean generate=id==null && flag.asBoolean(false);
        if(flag.asBoolean(false) && (id!=null || incoming.path("policyVersion").asInt()!=2))
            throw new IllegalArgumentException("A new category code can only be requested when creating a document.");
        incoming.remove("generateDocumentCode");
        if(generate) { documentCodePrefix(incoming.path("documentCategory").asText()); incoming.put("documentCode","PENDING"); }
        if(row!=null && incoming.path("policyVersion").asInt()==2)incoming.put("documentCode",row.getDocumentCode());
        normalizeProductCodes(incoming,stored);
        ObjectNode config=validated(incoming);
        validateTextLengths(config,stored);
        if(row!=null && input.has("version") && !Objects.equals(row.getVersion(),input.path("version").longValue()))
            throw new ObjectOptimisticLockingFailureException(DocumentMaster.class,id);
        validateUniqueNames(config,row);
        if(!generate && row==null && repository.existsByDocumentCodeIgnoreCase(config.path("documentCode").asText()))
            throw new OriginationException(HttpStatus.CONFLICT,"Document code already exists");
    }
    private String documentCodePrefix(String category) {
        if(category==null)throw new IllegalArgumentException("Select a valid document category.");
        return switch(category.trim().toUpperCase(Locale.ROOT)) {
            case "KYC" -> "KYC";
            case "FINANCIAL" -> "FIN";
            case "LEGAL" -> "LEG";
            case "SECURITY" -> "SEC";
            case "OTHER" -> "OTH";
            default -> throw new IllegalArgumentException("Select a valid document category.");
        };
    }
    private String nextDocumentCode(String category) {
        String prefix=documentCodePrefix(category);
        Long previous=repository.lockDocumentCodeCounter(prefix);
        if(previous==null)throw new IllegalStateException("Document code counter is not initialized; check database migrations.");
        long number=nextAvailableDocumentCode(prefix,previous);
        if(repository.updateDocumentCodeCounter(prefix,number)!=1)
            throw new IllegalStateException("Document code counter could not be updated.");
        return formatDocumentCode(prefix,number);
    }
    private long nextAvailableDocumentCode(String prefix,long previous) {
        long number=previous;
        do {
            if(number>=99999)throw new IllegalStateException("Document code numbers are exhausted for category "+prefix+".");
            number++;
        } while(repository.existsByDocumentCodeIgnoreCase(formatDocumentCode(prefix,number)));
        return number;
    }
    private String formatDocumentCode(String prefix,long number) { return prefix+String.format(Locale.ROOT,"%05d",number); }
    private void normalizeProductCodes(ObjectNode incoming, ObjectNode stored) {
        JsonNode codes=incoming.path("productCodes");
        if(codes.isMissingNode()) {
            if(stored!=null && stored.path("productCodes").isArray() && stored.path("productCodes").size()>1)
                throw new IllegalArgumentException("Refresh the page before editing this document's multiple product selections.");
            return;
        }
        if(incoming.path("policyVersion").asInt()!=2 || !codes.isArray() || codes.size()>200)
            throw new IllegalArgumentException("Select valid loan product codes (maximum 200).");
        Set<String> seen=new HashSet<>();
        var normalized=mapper.createArrayNode();
        for(JsonNode code:codes) {
            if(!code.isTextual())throw new IllegalArgumentException("Select valid loan product codes.");
            String value=code.asText().trim().toUpperCase(Locale.ROOT);
            if(value.isEmpty() || value.length()>50 || !seen.add(value))
                throw new IllegalArgumentException("Select valid, unique loan product codes.");
            normalized.add(value);
        }
        String expected=normalized.size()==1?normalized.get(0).asText():"";
        if(incoming.has("productCode")) {
            JsonNode single=incoming.path("productCode");
            if(!single.isTextual() || !single.asText().trim().equalsIgnoreCase(expected))
                throw new IllegalArgumentException("Product selections are inconsistent. Refresh and try again.");
        }
        incoming.set("productCodes",normalized);
        incoming.put("productCode",expected);
    }
    private void validateTextLengths(ObjectNode config, ObjectNode stored) {
        int maximumNameLength=config.path("policyVersion").asInt()==2?20:30;
        Set<String> previousNames=documentNames(stored);
        for(String name:documentNames(config)) {
            if(name.length()>maximumNameLength && !previousNames.contains(name))
                throw new IllegalArgumentException("Document name must not exceed "+maximumNameLength+" characters");
        }
        JsonNode description=config.path("description");
        if(!description.isMissingNode() && !description.isNull()) {
            if(!description.isTextual())throw new IllegalArgumentException("Description must be text");
            String value=description.asText().trim();
            String previous=stored==null?"":stored.path("description").asText("").trim();
            if(value.length()>50 && !value.equals(previous))
                throw new IllegalArgumentException("Description must not exceed 50 characters");
        }
    }
    private Set<String> documentNames(JsonNode config) {
        Set<String> names=new HashSet<>();
        if(config==null)return names;
        JsonNode assignments=config.path("documentTypeAssignments");
        if(assignments.isArray() && !assignments.isEmpty()) {
            for(JsonNode assignment:assignments)for(JsonNode name:assignment.path("documentNames"))
                if(name.isTextual() && !name.asText().isBlank())names.add(name.asText().trim());
        } else {
            String name=config.path("documentName").asText("").trim();
            if(!name.isEmpty())names.add(name);
        }
        return names;
    }
    private void validateUniqueNames(ObjectNode config, DocumentMaster existing) {
        Set<String> previous=existing==null?Set.of():storedNames(existing);
        boolean activating=existing!=null && !"ACTIVE".equals(existing.getStatus()) && "ACTIVE".equals(config.path("status").asText());
        Set<String> check=new HashSet<>(assignedNames(config));
        if(existing!=null && !activating) check.removeAll(previous);
        if(check.isEmpty()) return;
        for(DocumentMaster other:repository.findAllByOrderByDocumentNameAsc()) {
            if(existing!=null && Objects.equals(existing.getId(),other.getId())) continue;
            for(String name:storedNames(other)) {
                if(check.contains(name)) throw new OriginationException(HttpStatus.CONFLICT,
                    "An assigned document with this name already exists, including inactive records. Use the existing document or choose a different name.");
            }
        }
    }
    private Set<String> storedNames(DocumentMaster record) {
        Set<String> names=assignedNames(read(mapper,record.getConfigJson()));
        if(names.isEmpty() && record.getDocumentName()!=null && !record.getDocumentName().isBlank())
            names.add(record.getDocumentName().trim().toLowerCase(Locale.ROOT));
        return names;
    }
    private static Set<String> assignedNames(JsonNode config) {
        Set<String> names=new HashSet<>();
        JsonNode assignments=config.path("documentTypeAssignments");
        if(assignments.isArray() && !assignments.isEmpty()) {
            for(JsonNode assignment:assignments) for(JsonNode name:assignment.path("documentNames"))
                if(name.isTextual() && !name.asText().isBlank()) names.add(name.asText().trim().toLowerCase(Locale.ROOT));
        } else {
            String name=config.path("documentName").asText("").trim();
            if(!name.isEmpty())names.add(name.toLowerCase(Locale.ROOT));
        }
        return names;
    }
    public ObjectNode status(String id, String status, String actor) {
        ObjectNode config=read(mapper,find(id).getConfigJson()); config.put("status",status); return save(id,config,actor);
    }
    public void delete(String id) {
        repository.lockForNameValidation();
        DocumentMaster row=find(id);
        if(files.existsByDocumentMasterId(id) || customerFiles.existsByReference("DOCUMENT_MASTER:"+id)) throw new OriginationException(HttpStatus.CONFLICT,"Document is referenced by a customer or loan application; deactivate it instead");
        repository.delete(row); repository.flush();
    }
    @Transactional(readOnly=true)
    public List<ObjectNode> requirements(String customerType,String productId,String productType) {
        return requirements(customerType,productId,"",productType);
    }
    @Transactional(readOnly=true)
    public List<ObjectNode> requirements(String customerType,String productId,String productCode,String productType) {
        Set<String> pending=new HashSet<>(repository.pendingApprovalDocumentIds());
        return repository.findAllByOrderByDocumentNameAsc().stream().map(this::response)
            .filter(n->!pending.contains(n.path("id").asText()))
            .filter(n->applies(n,customerType,productId,productCode,productType,LocalDate.now())).toList();
    }
    @Transactional(readOnly=true)
    public List<ObjectNode> customerRequirements(String customerType,String constitution) {
        if(!Set.of("Individual","Organisation").contains(customerType))throw new IllegalArgumentException("Invalid customer type");
        Set<String> pending=new HashSet<>(repository.pendingApprovalDocumentIds());
        var records=repository.findAllByOrderByDocumentNameAsc().stream().map(this::response)
            .filter(n->!pending.contains(n.path("id").asText())).toList();
        if("Organisation".equals(customerType) && (constitution==null || constitution.isBlank()) && records.stream().anyMatch(n->
            n.path("policyVersion").asInt()==2 && n.path("organisationTypes").isArray() && !n.path("organisationTypes").isEmpty()
                && appliesToCustomer(n,customerType,n.path("organisationTypes").get(0).asText(),LocalDate.now())))
            throw new IllegalArgumentException("Set the organisation constitution to load its document requirements.");
        return records.stream().filter(n->appliesToCustomer(n,customerType,constitution,LocalDate.now())).toList();
    }
    public ObjectNode customerRequirementForUpload(String id,String customerType,String constitution) {
        repository.lockForNameValidation();
        if(repository.pendingApprovalDocumentIds().contains(id))
            throw new IllegalArgumentException("This document is awaiting approval and cannot be uploaded yet.");
        ObjectNode record=response(find(id));
        if(!appliesToCustomer(record,customerType,constitution,LocalDate.now()))
            throw new IllegalArgumentException("This document is not configured for this customer.");
        return record;
    }
    @Transactional(readOnly=true)
    public List<ObjectNode> requirements(String customerType,String productId,String productCode,String productType,JsonNode product,String constitution) {
        var applicable=requirements(customerType,productId,productCode,productType).stream().filter(n->DocumentProductMapping.matches(n,product)).toList();
        if("Organisation".equalsIgnoreCase(customerType) && (constitution==null || constitution.isBlank()) && applicable.stream().anyMatch(n->n.path("policyVersion").asInt()==2 && n.path("organisationTypes").isArray() && !n.path("organisationTypes").isEmpty()))
            throw new IllegalArgumentException("Organisation constitution is required to determine document requirements. Update Customer Details.");
        return applicable.stream().filter(n->DocumentProductMapping.matchesOrganisation(n,customerType,constitution)).toList();
    }
    /** Serialize loan checks with Document Master submissions and approvals. */
    public void lockForLoanRequirementCheck() { repository.lockForLoanRequirements(); }
    @Transactional(readOnly=true)
    public List<ObjectNode> loanRequirementsWithApproval(String customerType,String productId,String productCode,String productType,JsonNode product,String constitution) {
        Set<String> pending=new HashSet<>(repository.pendingApprovalDocumentIds());
        var applicable=repository.findAllByOrderByDocumentNameAsc().stream().map(this::response)
            .filter(n->applies(n,customerType,productId,productCode,productType,LocalDate.now()))
            .filter(n->DocumentProductMapping.matches(n,product)).toList();
        if("Organisation".equalsIgnoreCase(customerType) && (constitution==null || constitution.isBlank()) && applicable.stream().anyMatch(n->n.path("policyVersion").asInt()==2 && n.path("organisationTypes").isArray() && !n.path("organisationTypes").isEmpty()))
            throw new IllegalArgumentException("Organisation constitution is required to determine document requirements. Update Customer Details.");
        return applicable.stream().filter(n->DocumentProductMapping.matchesOrganisation(n,customerType,constitution))
            .peek(n->n.put("approvalPending",pending.contains(n.path("id").asText()))).toList();
    }
    public static boolean applies(JsonNode n,String customerType,String productId,String productType,LocalDate today) {
        return applies(n,customerType,productId,"",productType,today);
    }
    public static boolean applies(JsonNode n,String customerType,String productId,String productCode,String productType,LocalDate today) {
        LocalDate from=date(n,"effectiveFrom"),to=date(n,"effectiveTo");
        return n.path("status").asText().equals("ACTIVE") && contains(n.path("workflowStages"),"Loan Application")
            && (from==null || !today.isBefore(from)) && (to==null || !today.isAfter(to))
            && (n.path("customerType").asText().equals("Both") || n.path("customerType").asText().equals(customerType))
            && (n.path("loanProducts").isArray() && !n.path("loanProducts").isEmpty()
                ? matchesProduct(n.path("loanProducts"),productId,productCode,productType)
                : n.path("loanProduct").asText("").isBlank() || categoryKey(n.path("loanProduct").asText()).equals(categoryKey(productType))
                    || n.path("loanProduct").asText().equalsIgnoreCase(productId)
                    || (!productCode.isBlank() && n.path("loanProduct").asText().equalsIgnoreCase(productCode)));
    }
    private static boolean matchesProduct(JsonNode values,String productId,String productCode,String productType) {
        for(JsonNode value:values) {
            if(value.asText().equalsIgnoreCase(productId)
                || (!productCode.isBlank() && value.asText().equalsIgnoreCase(productCode))
                || categoryKey(value.asText()).equals(categoryKey(productType)))return true;
        }
        return false;
    }
    private static String categoryKey(String value) {
        return value.trim().replaceAll("[\\s_]+","_").toUpperCase(Locale.ROOT);
    }
    /** The simplified editor omits policy fields. Preserve old policies on edit; default only new ones. */
    private ObjectNode withUploadDefaults(ObjectNode input,ObjectNode stored) {
        ObjectNode defaults=mapper.createObjectNode();
        defaults.putArray("personRoles").add("Primary Applicant");
        defaults.putArray("allowedFileTypes").add("PDF").add("JPG").add("JPEG").add("PNG").add("WEBP");
        defaults.put("maxFileSizeMb",contains(input.path("workflowStages"),"Loan Application")?10:5).put("multipleFilesAllowed",false).put("verificationRequired",true)
            .put("renewalRequired",false).put("displayOrder",1);
        defaults.putNull("validityMonths").putNull("effectiveFrom").putNull("effectiveTo");
        defaults.fields().forEachRemaining(entry->{
            if(!input.has(entry.getKey()))input.set(entry.getKey(),stored!=null && stored.has(entry.getKey())
                ?stored.get(entry.getKey()).deepCopy():entry.getValue());
        });
        return input;
    }
    private ObjectNode validated(JsonNode input) {
        ObjectNode n=object(input);
        for(String field:List.of("id","createdAt","createdBy","updatedAt","updatedBy","version"))n.remove(field);
        if(n.hasNonNull("policyVersion") && (!n.path("policyVersion").isIntegralNumber() || n.path("policyVersion").asInt()!=2))throw new IllegalArgumentException("Unsupported document policy version");
        if(n.path("policyVersion").asInt(0)==2) validatePersonPolicy(n);
        text(n,"documentCode",60);
        if(n.has("loanProduct") || n.has("documentTypeAssignments")) validateAssignments(n);
        else { text(n,"documentName",200); text(n,"documentType",100); }
        if(!Set.of("ACTIVE","INACTIVE").contains(n.path("status").asText()))throw new IllegalArgumentException("Invalid document status");
        if(!Set.of("Individual","Organisation","Both").contains(n.path("customerType").asText()))throw new IllegalArgumentException("Invalid customerType");
        for(String key:List.of("personRoles","workflowStages","allowedFileTypes")) {
            if(!n.path(key).isArray())throw new IllegalArgumentException(key+" must be an array");
            for(JsonNode value:n.path(key))if(!value.isTextual() || value.asText().isBlank() || value.asText().length()>200)throw new IllegalArgumentException("Invalid "+key);
        }
        if(n.has("loanProducts") && !n.path("loanProducts").isArray())throw new IllegalArgumentException("loanProducts must be an array");
        if(n.path("workflowStages").isEmpty() || n.path("allowedFileTypes").isEmpty())throw new IllegalArgumentException("Workflow stages and file types are required");
        for(JsonNode type:n.path("allowedFileTypes"))if(!Set.of("PDF","JPG","JPEG","PNG","WEBP").contains(type.asText()))throw new IllegalArgumentException("Supported upload formats: PDF, JPG, JPEG, PNG, WEBP");
        for(String key:List.of("mandatory","multipleFilesAllowed","verificationRequired","renewalRequired"))if(!n.path(key).isBoolean())throw new IllegalArgumentException(key+" must be true or false");
        var size=number(n,"maxFileSizeMb",true);
        if(size.signum()==0 || size.doubleValue()>10)throw new IllegalArgumentException("Maximum file size must be between 0 and 10 MB (server limit)");
        number(n,"displayOrder",true); number(n,"validityMonths",false);
        LocalDate from=date(n,"effectiveFrom"),to=date(n,"effectiveTo");
        if(from!=null && to!=null && to.isBefore(from))throw new IllegalArgumentException("effectiveTo cannot precede effectiveFrom");
        return n;
    }
    private static void validatePersonPolicy(ObjectNode n) {
        if(!Set.of("KYC","Financial","Legal","Security","Other").contains(text(n,"documentCategory",100)))
            throw new IllegalArgumentException("Select a valid document category");
        JsonNode loanCategory=n.path("loanCategory");
        if(!loanCategory.isMissingNode() && !loanCategory.isNull() && (!loanCategory.isTextual() || loanCategory.asText().length()>100))
            throw new IllegalArgumentException("loanCategory has an invalid value or length");
        text(n,"documentCode",30);
        for(JsonNode assignment:n.path("documentTypeAssignments"))for(JsonNode name:assignment.path("documentNames"))
            if(!name.isTextual() || name.asText().trim().length()>150)throw new IllegalArgumentException("Document names must not exceed 150 characters");
        for(var entry:Map.of("documentShortName",50,"documentSubcategory",100,"documentGroup",100,"description",500).entrySet()) {
            JsonNode value=n.path(entry.getKey());
            if(!value.isMissingNode() && !value.isNull() && (!value.isTextual() || value.asText().length()>entry.getValue()))
                throw new IllegalArgumentException(entry.getKey()+" has an invalid value or length");
        }
        if(!Set.of("Original","Copy","Certified Copy","Digital").contains(n.path("documentFormat").asText()))
            throw new IllegalArgumentException("Select a valid document format");
        String security=n.path("security").asText("");
        if(!security.isBlank() && !Set.of("Secured","Unsecured").contains(security))throw new IllegalArgumentException("Select a valid security type");
        JsonNode orgTypes=n.path("organisationTypes");
        if(!orgTypes.isMissingNode() && !orgTypes.isArray())throw new IllegalArgumentException("Organisation types must be an array");
        Set<String> organisationTypes=new HashSet<>();
        for(JsonNode type:orgTypes)if(!type.isTextual() || !Set.of("Proprietorship","Partnership","Private Limited","Public Limited").contains(type.asText()) || !organisationTypes.add(type.asText()))
            throw new IllegalArgumentException("Select valid, unique organisation types");
        JsonNode roles=n.path("applicantRoles");
        if(!roles.isArray() || roles.isEmpty()) throw new IllegalArgumentException("Select at least one applicant role");
        Set<String> selected=new HashSet<>();
        for(JsonNode role:roles) if(!role.isTextual() || !Set.of("Primary Applicant","Co-applicant","Guarantor").contains(role.asText()) || !selected.add(role.asText()))
            throw new IllegalArgumentException("Select valid, unique applicant roles");
        if(contains(n.path("workflowStages"),"Customer Onboarding")) {
            int count=0; for(JsonNode assignment:n.path("documentTypeAssignments"))count+=assignment.path("documentNames").size();
            if(count!=1 || !contains(roles,"Primary Applicant"))throw new IllegalArgumentException("Customer onboarding requires one document name and the Primary Applicant role");
        }
        JsonNode min=n.path("minimumDocuments"),max=n.path("maximumDocuments");
        boolean minMissing=min.isMissingNode() || min.isNull(),maxMissing=max.isMissingNode() || max.isNull();
        int minimum=minMissing?(n.path("mandatory").asBoolean()?1:0):min.asInt(),maximum=maxMissing?1:max.asInt();
        if((!minMissing && (!min.isIntegralNumber() || !min.canConvertToInt())) || (!maxMissing && (!max.isIntegralNumber() || !max.canConvertToInt()))
            || minimum<0 || maximum<1 || minimum>maximum || maximum>20
            || (n.path("mandatory").asBoolean() && minimum<1))
            throw new IllegalArgumentException("Enter valid per-person document counts (maximum 20)");
    }
    private void validateAssignments(ObjectNode n) {
        JsonNode selectedProducts=n.path("loanProducts");
        if(selectedProducts.isArray() && !selectedProducts.isEmpty()) {
            Set<String> distinct=new HashSet<>();
            for(JsonNode item:selectedProducts) {
                if(!item.isTextual() || item.asText().isBlank() || item.asText().trim().length()>100 || !distinct.add(categoryKey(item.asText())))
                    throw new IllegalArgumentException("Select valid, unique loan types");
            }
            n.put("loanProduct", "");
        } else if(contains(n.path("workflowStages"),"Loan Application")) text(n,"loanProduct",100);
        else n.put("loanProduct","");
        JsonNode assignments=n.path("documentTypeAssignments");
        if(!assignments.isArray() || assignments.isEmpty() || assignments.size()>DOCUMENT_TYPES.size())
            throw new IllegalArgumentException("Select at least one document type with assigned names");
        Set<String> types=new HashSet<>(),names=new HashSet<>();
        List<String> summary=new ArrayList<>();
        var canonical=mapper.createArrayNode();
        for(JsonNode assignment:assignments) {
            String type=text(assignment,"documentType",100);
            if(!DOCUMENT_TYPES.contains(type) || !types.add(type))throw new IllegalArgumentException("Duplicate or unsupported document type: "+type);
            JsonNode assignedNames=assignment.path("documentNames");
            if(!assignedNames.isArray() || assignedNames.isEmpty())throw new IllegalArgumentException("Add a document name for "+type);
            var entry=canonical.addObject(); entry.put("documentType",type);var cleanNames=entry.putArray("documentNames");
            for(JsonNode name:assignedNames) {
                if(!name.isTextual() || name.asText().isBlank() || name.asText().trim().length()>200)
                    throw new IllegalArgumentException("Document names must be between 1 and 200 characters");
                String clean=name.asText().trim();
                if(!names.add(clean.toLowerCase(Locale.ROOT)))throw new IllegalArgumentException("Document names must be unique across selected types");
                cleanNames.add(clean);summary.add(clean);
            }
        }
        if(summary.size()>20)throw new IllegalArgumentException("At most 20 assigned documents are supported per master record");
        String combined=String.join(", ",summary);
        n.put("documentName",combined);
        n.set("documentTypeAssignments",canonical);
        var selected=n.putArray("documentTypes");types.stream().sorted().forEach(selected::add);
        n.remove("documentType");
    }
    private DocumentMaster find(String id) { return repository.findById(id).orElseThrow(()->new OriginationException(HttpStatus.NOT_FOUND,"Document requirement not found")); }
    private ObjectNode response(DocumentMaster row) {
        ObjectNode n=withUploadDefaults(JsonFields.read(mapper,row.getConfigJson()),null);
        if(!n.path("documentTypeAssignments").isArray()) {
            String legacyType=n.path("documentType").asText("");
            if(!legacyType.isBlank()) {
                String type=DOCUMENT_TYPES.contains(legacyType)?legacyType:"Other";
                n.putArray("documentTypes").add(type);
                n.putArray("documentTypeAssignments").addObject().put("documentType",type).putArray("documentNames").add(n.path("documentName").asText());
            }
            if(!n.has("loanProduct"))n.put("loanProduct",n.path("loanProducts").size()==1?n.path("loanProducts").get(0).asText():"");
        }
        n.put("id",row.getId()).put("documentCode",row.getDocumentCode()).put("documentName",n.path("documentName").asText(row.getDocumentName())).put("status",row.getStatus());
        n.put("createdAt",row.getCreatedAt().toString()).put("updatedAt",row.getUpdatedAt().toString()).put("createdBy",row.getCreatedBy()).put("updatedBy",row.getUpdatedBy());
        if(row.getVersion()!=null)n.put("version",row.getVersion());
        return n;
    }
}
