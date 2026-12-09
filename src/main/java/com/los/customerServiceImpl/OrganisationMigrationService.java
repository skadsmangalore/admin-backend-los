package com.los.customerServiceImpl;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.los.customerEntity.Customer;
import com.los.customerEntity.CustomerActivity;
import com.los.customerEntity.CustomerBeneficialOwner;
import com.los.customerEntity.CustomerDocument;
import com.los.customerEntity.CustomerKeyPerson;
import com.los.customerRepository.CustomerActivityRepository;
import com.los.customerRepository.CustomerDocumentRepository;
import com.los.customerRepository.CustomerRepository;
import com.los.documentStorage.DocumentStorageService;
import com.los.kycEntity.CustomerAuthSignatory;
import com.los.kycEntity.KycAadhaarTransaction;
import com.los.kycEntity.KycAudit;
import com.los.kycEntity.KycCase;
import com.los.kycEntity.KycCaseStatus;
import com.los.kycEntity.KycCkycRecord;
import com.los.kycEntity.KycConsent;
import com.los.kycEntity.KycFaceTransaction;
import com.los.kycEntity.KycSubject;
import com.los.kycRepository.CustomerAuthSignatoryRepository;
import com.los.kycRepository.KycAadhaarTransactionRepository;
import com.los.kycRepository.KycAuditRepository;
import com.los.kycRepository.KycCaseRepository;
import com.los.kycRepository.KycCkycRepository;
import com.los.kycRepository.KycConsentRepository;
import com.los.kycRepository.KycFaceTransactionRepository;
import com.los.kycRepository.KycSubjectRepository;
import com.los.kycService.KycService;
import jakarta.persistence.Id;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.lang.reflect.Field;
import java.math.BigDecimal;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

@Service
public class OrganisationMigrationService {
    private static final int FORMAT_VERSION = 1;
    private static final int MAX_PACKAGE_BYTES = 100 * 1024 * 1024;
    private static final ObjectMapper JSON = new ObjectMapper().findAndRegisterModules()
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);

    private final CustomerRepository customers;
    private final CustomerActivityRepository activities;
    private final CustomerDocumentRepository documents;
    private final CustomerAuthSignatoryRepository signatories;
    private final KycCaseRepository cases;
    private final KycSubjectRepository subjects;
    private final KycConsentRepository consents;
    private final KycAadhaarTransactionRepository aadhaarTransactions;
    private final KycFaceTransactionRepository faceTransactions;
    private final KycCkycRepository ckycRecords;
    private final KycAuditRepository audits;
    private final DocumentStorageService storage;
    private final KycService kycService;
    private final String storagePrefix;
    private final String migrationSecret;

    public OrganisationMigrationService(CustomerRepository customers, CustomerActivityRepository activities,
            CustomerDocumentRepository documents, CustomerAuthSignatoryRepository signatories,
            KycCaseRepository cases, KycSubjectRepository subjects, KycConsentRepository consents,
            KycAadhaarTransactionRepository aadhaarTransactions, KycFaceTransactionRepository faceTransactions,
            KycCkycRepository ckycRecords, KycAuditRepository audits, DocumentStorageService storage,
            KycService kycService, @Value("${gcp.storage.prefix:customers}") String storagePrefix,
            @Value("${kyc.migration.secret:}") String migrationSecret) {
        this.customers = customers;
        this.activities = activities;
        this.documents = documents;
        this.signatories = signatories;
        this.cases = cases;
        this.subjects = subjects;
        this.consents = consents;
        this.aadhaarTransactions = aadhaarTransactions;
        this.faceTransactions = faceTransactions;
        this.ckycRecords = ckycRecords;
        this.audits = audits;
        this.storage = storage;
        this.kycService = kycService;
        this.storagePrefix = storagePrefix;
        this.migrationSecret = migrationSecret;
    }

    @Transactional(readOnly = true)
    public byte[] exportPackage(String customerId) {
        requireMigrationSecret();
        Customer customer = customers.findById(customerId)
                .orElseThrow(() -> new IllegalArgumentException("Organisation customer not found"));
        requireOrganisation(customer);

        List<KycCase> sourceCases = cases.findByCustomer_IdOrderByCreatedAtAsc(customerId);
        if ("Verified".equals(customer.getKycStatus()) && sourceCases.stream()
                .noneMatch(value -> Boolean.TRUE.equals(value.getActive())
                        && value.getStatus() == KycCaseStatus.VERIFIED)) {
            throw new IllegalStateException("Verified customer has no active verified KYC case to migrate");
        }
        for (KycCase sourceCase : sourceCases) {
            if (sourceCase.getStatus() == KycCaseStatus.VERIFIED
                    && !kycService.getCase(sourceCase.getId()).missingRequirements().isEmpty()) {
                throw new IllegalStateException("Verified KYC case is missing required evidence");
            }
        }

        List<Row> caseRows = new ArrayList<>();
        List<Row> subjectRows = new ArrayList<>();
        List<Row> consentRows = new ArrayList<>();
        List<Row> aadhaarRows = new ArrayList<>();
        List<Row> faceRows = new ArrayList<>();
        List<Row> ckycRows = new ArrayList<>();
        List<Row> auditRows = new ArrayList<>();
        for (KycCase sourceCase : sourceCases) {
            String caseId = sourceCase.getId();
            caseRows.add(row(sourceCase, caseId, null, null, null));
            for (KycSubject subject : subjects.findByKycCase_IdOrderByCreatedAtAsc(caseId)) {
                String subjectId = subject.getId();
                subjectRows.add(row(subject, caseId, subjectId, null, null));
                for (KycConsent consent : consents.findByKycCase_IdAndSubject_Id(caseId, subjectId)) {
                    consentRows.add(row(consent, caseId, subjectId, consent.getId(), null));
                }
                for (KycAadhaarTransaction txn : aadhaarTransactions.findByKycCase_IdAndSubject_Id(caseId, subjectId)) {
                    if ("OTP_VERIFIED".equals(txn.getStatus())) {
                        aadhaarRows.add(row(txn, caseId, subjectId, txn.getConsent().getId(), null));
                    }
                }
                for (KycFaceTransaction txn : faceTransactions.findByKycCase_IdAndSubject_Id(caseId, subjectId)) {
                    if ("MATCHED".equals(txn.getStatus()) || "LIVENESS_PASSED".equals(txn.getStatus())) {
                        faceRows.add(row(txn, caseId, subjectId, txn.getConsent().getId(), null));
                    }
                }
                for (KycCkycRecord record : ckycRecords.findByKycCase_IdAndSubject_Id(caseId, subjectId)) {
                    ckycRows.add(row(record, caseId, subjectId,
                            record.getConsent() == null ? null : record.getConsent().getId(), null));
                }
            }
            for (KycAudit audit : audits.findByKycCase_IdOrderByEventAtAsc(caseId)) {
                auditRows.add(row(audit, caseId,
                        audit.getSubject() == null ? null : audit.getSubject().getId(), null, null));
            }
        }

        List<DocumentRow> documentRows = new ArrayList<>();
        Map<String, byte[]> files = new LinkedHashMap<>();
        for (CustomerDocument document : documents.findByCustomer_IdOrderByUploadedAtDesc(customerId)) {
            byte[] content = storage.download(document.getStorageObjectName(), document.getStorageVersion()).content();
            String entry = "documents/" + document.getId();
            files.put(entry, content);
            documentRows.add(new DocumentRow(row(document,
                    document.getKycCase() == null ? null : document.getKycCase().getId(),
                    document.getKycSubject() == null ? null : document.getKycSubject().getId(), null,
                    document.getSupersededBy() == null ? null : document.getSupersededBy().getId()),
                    entry, sha256(content)));
        }

        PackageData manifest = new PackageData(FORMAT_VERSION, customerId,
                row(customer, null, null, null, null),
                customer.getKeyPersons().stream().map(value -> row(value, null, null, null, null)).toList(),
                customer.getBeneficialOwners().stream().map(value -> row(value, null, null, null, null)).toList(),
                signatories.findByCustomer_IdOrderByFullNameAsc(customerId).stream()
                        .map(value -> row(value, null, null, null, null)).toList(),
                customer.getActivity().stream().map(value -> row(value, null, null, null, null)).toList(),
                caseRows, subjectRows, consentRows, aadhaarRows, faceRows, ckycRows, auditRows, documentRows);
        try {
            byte[] manifestBytes = JSON.writeValueAsBytes(manifest);
            Map<String, byte[]> signedEntries = new LinkedHashMap<>(files);
            signedEntries.put("manifest.json", manifestBytes);
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            try (ZipOutputStream zip = new ZipOutputStream(output, StandardCharsets.UTF_8)) {
                writeEntry(zip, "manifest.json", manifestBytes);
                for (Map.Entry<String, byte[]> file : files.entrySet()) writeEntry(zip, file.getKey(), file.getValue());
                writeEntry(zip, "signature.sha256", hmac(signedEntries).getBytes(StandardCharsets.US_ASCII));
            }
            if (output.size() > MAX_PACKAGE_BYTES) throw new IllegalArgumentException("Migration package exceeds 100 MB");
            return output.toByteArray();
        } catch (IOException ex) {
            throw new IllegalStateException("Could not export organisation migration package", ex);
        }
    }

    @Transactional
    public ImportResult importPackage(byte[] packageBytes) {
        requireMigrationSecret();
        Map<String, byte[]> entries = readEntries(packageBytes);
        byte[] signature = entries.remove("signature.sha256");
        if (signature == null || !MessageDigest.isEqual(signature,
                hmac(entries).getBytes(StandardCharsets.US_ASCII))) {
            throw new IllegalArgumentException("Migration package signature is invalid");
        }
        byte[] manifestBytes = entries.remove("manifest.json");
        if (manifestBytes == null) throw new IllegalArgumentException("Migration package has no manifest");
        PackageData manifest;
        try {
            manifest = JSON.readValue(manifestBytes, PackageData.class);
        } catch (IOException ex) {
            throw new IllegalArgumentException("Migration manifest is invalid", ex);
        }
        if (manifest.version() != FORMAT_VERSION || manifest.customer() == null
                || manifest.sourceCustomerId() == null
                || !manifest.sourceCustomerId().equals(manifest.customer().id())
                || manifest.keyPersons() == null || manifest.beneficialOwners() == null
                || manifest.signatories() == null || manifest.activities() == null
                || manifest.cases() == null || manifest.subjects() == null
                || manifest.consents() == null || manifest.aadhaarTransactions() == null
                || manifest.faceTransactions() == null || manifest.ckycRecords() == null
                || manifest.audits() == null || manifest.documents() == null) {
            throw new IllegalArgumentException("Unsupported or inconsistent migration package");
        }
        validateManifest(manifest);
        Customer customer = new Customer();
        apply(manifest.customer(), customer);
        requireOrganisation(customer);
        if (customer.getPan() == null) throw new IllegalArgumentException("Organisation PAN is required");
        Customer existing = customers.findByPanIgnoreCase(customer.getPan()).orElse(null);
        if (existing != null) {
            if (!existing.getId().equals(manifest.sourceCustomerId())) {
                throw new IllegalArgumentException("A different customer already has this PAN");
            }
            return new ImportResult(existing.getId(), existing.getKycStatus(), true);
        }
        customer.setId("C" + String.format("%06d", customers.nextCustomerNumber()));
        String sourceStatus = customer.getKycStatus();
        if (sourceStatus == null || !List.of("Pending", "In Review", "Rejected", "Verified").contains(sourceStatus)) {
            throw new IllegalArgumentException("Migration package has an invalid KYC status");
        }
        customer.setKycStatus("Pending");
        customer.setKycVerificationDate(null);
        customer.setKycVerificationSource(null);
        customer.setKycReferenceNumber(null);
        customers.saveAndFlush(customer);

        Map<String, String> ids = new HashMap<>();
        ids.put(manifest.sourceCustomerId(), customer.getId());
        for (Row row : manifest.keyPersons()) {
            CustomerKeyPerson person = new CustomerKeyPerson();
            apply(row, person);
            validateAadhaar(person.getAadhaar(), "key person");
            person.setPersonId(newId("KP-"));
            person.setCustomer(customer);
            person.setExistingCustomerId(null);
            customer.getKeyPersons().add(person);
            ids.put(row.id(), person.getPersonId());
        }
        for (Row row : manifest.beneficialOwners()) {
            CustomerBeneficialOwner owner = new CustomerBeneficialOwner();
            apply(row, owner);
            validateAadhaar(owner.getAadhaar(), "beneficial owner");
            owner.setId(newId("BEN-"));
            owner.setCustomer(customer);
            owner.setExistingCustomerId(null);
            customer.getBeneficialOwners().add(owner);
            ids.put(row.id(), owner.getId());
        }
        customers.saveAndFlush(customer);
        for (Row row : manifest.signatories()) {
            CustomerAuthSignatory signatory = new CustomerAuthSignatory();
            apply(row, signatory);
            validateAadhaar(signatory.getAadhaar(), "authorised signatory");
            signatory.setId(newId("SIG-"));
            signatory.setCustomer(customer);
            signatory.setExistingCustomerId(null);
            signatories.save(signatory);
            ids.put(row.id(), signatory.getId());
        }
        for (Row row : manifest.activities()) {
            CustomerActivity activity = new CustomerActivity();
            apply(row, activity);
            activity.setId(newId("ACT-"));
            activity.setCustomer(customer);
            activities.save(activity);
        }

        Map<String, KycCase> importedCases = new HashMap<>();
        for (Row row : manifest.cases()) {
            KycCase kycCase = new KycCase();
            apply(row, kycCase);
            kycCase.setId(newId("KYC-"));
            kycCase.setCustomer(customer);
            cases.save(kycCase);
            importedCases.put(row.id(), kycCase);
        }
        Map<String, KycSubject> importedSubjects = new HashMap<>();
        for (Row row : manifest.subjects()) {
            KycSubject subject = new KycSubject();
            apply(row, subject);
            subject.setId(newId("SUB-"));
            subject.setKycCase(required(importedCases, row.caseId(), "KYC case"));
            subject.setSourceEntityId(required(ids, subject.getSourceEntityId(), "KYC source entity"));
            subjects.save(subject);
            importedSubjects.put(row.id(), subject);
        }
        Map<String, KycConsent> importedConsents = new HashMap<>();
        for (Row row : manifest.consents()) {
            KycConsent consent = new KycConsent();
            apply(row, consent);
            consent.setId(newId("CON-"));
            consent.setKycCase(required(importedCases, row.caseId(), "KYC case"));
            consent.setSubject(required(importedSubjects, row.subjectId(), "KYC subject"));
            consents.save(consent);
            importedConsents.put(row.id(), consent);
        }

        Map<String, CustomerDocument> importedDocuments = new HashMap<>();
        for (DocumentRow doc : manifest.documents()) {
            byte[] content = entries.remove(doc.entry());
            if (content == null || !sha256(content).equals(doc.sha256())) {
                throw new IllegalArgumentException("A document is missing or failed its checksum");
            }
            CustomerDocument document = new CustomerDocument();
            apply(doc.row(), document);
            document.setId(newId("DOC-"));
            document.setCustomer(customer);
            document.setKycCase(optional(importedCases, doc.row().caseId(), "KYC case"));
            document.setKycSubject(optional(importedSubjects, doc.row().subjectId(), "KYC subject"));
            document.setFileSize((long) content.length);
            String objectName = storagePrefix + "/" + customer.getId() + "/" + document.getId();
            DocumentStorageService.StoredObject stored = storage.upload(objectName, content, document.getContentType());
            cleanupOnRollback(stored);
            document.setStorageObjectName(stored.objectName());
            document.setStorageVersion(stored.version());
            documents.save(document);
            importedDocuments.put(doc.row().id(), document);
        }
        if (!entries.isEmpty()) throw new IllegalArgumentException("Migration package contains unexpected files");
        for (DocumentRow doc : manifest.documents()) {
            if (doc.row().supersededId() != null) {
                CustomerDocument document = required(importedDocuments, doc.row().id(), "document");
                document.setSupersededBy(required(importedDocuments, doc.row().supersededId(), "document"));
                documents.save(document);
            }
        }

        for (Row row : manifest.aadhaarTransactions()) {
            KycAadhaarTransaction txn = new KycAadhaarTransaction();
            apply(row, txn);
            txn.setId(newId("ADH-"));
            txn.setKycCase(required(importedCases, row.caseId(), "KYC case"));
            txn.setSubject(required(importedSubjects, row.subjectId(), "KYC subject"));
            txn.setConsent(required(importedConsents, row.consentId(), "KYC consent"));
            aadhaarTransactions.save(txn);
        }
        for (Row row : manifest.faceTransactions()) {
            KycFaceTransaction txn = new KycFaceTransaction();
            apply(row, txn);
            txn.setId(newId("FAC-"));
            txn.setKycCase(required(importedCases, row.caseId(), "KYC case"));
            txn.setSubject(required(importedSubjects, row.subjectId(), "KYC subject"));
            txn.setConsent(required(importedConsents, row.consentId(), "KYC consent"));
            faceTransactions.save(txn);
        }
        for (Row row : manifest.ckycRecords()) {
            KycCkycRecord record = new KycCkycRecord();
            apply(row, record);
            record.setId(newId("CK-"));
            record.setKycCase(required(importedCases, row.caseId(), "KYC case"));
            record.setSubject(required(importedSubjects, row.subjectId(), "KYC subject"));
            record.setConsent(optional(importedConsents, row.consentId(), "KYC consent"));
            ckycRecords.save(record);
        }
        for (Row row : manifest.audits()) {
            KycAudit audit = new KycAudit();
            apply(row, audit);
            audit.setId(newId("AUD-"));
            audit.setKycCase(required(importedCases, row.caseId(), "KYC case"));
            audit.setSubject(optional(importedSubjects, row.subjectId(), "KYC subject"));
            audits.save(audit);
        }

        cases.flush();
        subjects.flush();
        documents.flush();
        aadhaarTransactions.flush();
        faceTransactions.flush();
        ckycRecords.flush();
        for (KycCase kycCase : importedCases.values()) {
            if (kycCase.getStatus() == KycCaseStatus.VERIFIED
                    && !kycService.getCase(kycCase.getId()).missingRequirements().isEmpty()) {
                throw new IllegalArgumentException("Verified KYC case is missing migrated verification evidence");
            }
        }
        if ("Verified".equals(sourceStatus) && importedCases.values().stream()
                .noneMatch(value -> Boolean.TRUE.equals(value.getActive())
                        && value.getStatus() == KycCaseStatus.VERIFIED)) {
            throw new IllegalArgumentException("Verified customer has no active verified KYC case in the package");
        }
        customer.setKycStatus(sourceStatus == null ? "Pending" : sourceStatus);
        Object sourceDate = manifest.customer().values().get("kycVerificationDate");
        Object sourceMethod = manifest.customer().values().get("kycVerificationSource");
        Object sourceReference = manifest.customer().values().get("kycReferenceNumber");
        customer.setKycVerificationDate(sourceDate == null ? null : JSON.convertValue(sourceDate, LocalDate.class));
        customer.setKycVerificationSource(sourceMethod == null ? null : sourceMethod.toString());
        customer.setKycReferenceNumber(sourceReference == null ? null : sourceReference.toString());
        customers.save(customer);
        return new ImportResult(customer.getId(), customer.getKycStatus(), false);
    }

    private void requireOrganisation(Customer customer) {
        if (!"Organisation".equals(customer.getType())) {
            throw new IllegalArgumentException("Only organisation customers can use this migration package");
        }
    }

    private void validateManifest(PackageData manifest) {
        Set<String> ids = new java.util.HashSet<>();
        List<Row> rows = new ArrayList<>();
        rows.add(manifest.customer());
        rows.addAll(manifest.keyPersons());
        rows.addAll(manifest.beneficialOwners());
        rows.addAll(manifest.signatories());
        rows.addAll(manifest.activities());
        rows.addAll(manifest.cases());
        rows.addAll(manifest.subjects());
        rows.addAll(manifest.consents());
        rows.addAll(manifest.aadhaarTransactions());
        rows.addAll(manifest.faceTransactions());
        rows.addAll(manifest.ckycRecords());
        rows.addAll(manifest.audits());
        for (DocumentRow document : manifest.documents()) {
            if (document == null || document.row() == null || document.entry() == null
                    || document.sha256() == null || !document.entry().equals("documents/" + document.row().id())) {
                throw new IllegalArgumentException("Migration package has an invalid document entry");
            }
            rows.add(document.row());
        }
        for (Row row : rows) {
            if (row == null || row.id() == null || row.id().isBlank() || !ids.add(row.id())) {
                throw new IllegalArgumentException("Migration package has a missing or repeated record ID");
            }
        }
    }

    private void validateAadhaar(String aadhaar, String personType) {
        if (aadhaar != null && !aadhaar.isBlank() && !aadhaar.matches("[0-9]{12}")) {
            throw new IllegalArgumentException("Invalid Aadhaar for " + personType);
        }
    }

    private void cleanupOnRollback(DocumentStorageService.StoredObject stored) {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                if (status == STATUS_ROLLED_BACK) {
                    try { storage.delete(stored.objectName(), stored.version()); }
                    catch (RuntimeException ignored) { }
                }
            }
        });
    }

    private static <T> T required(Map<String, T> items, String id, String type) {
        T item = items.get(id);
        if (item == null) throw new IllegalArgumentException("Missing " + type + " reference in migration package");
        return item;
    }

    private static <T> T optional(Map<String, T> items, String id, String type) {
        return id == null ? null : required(items, id, type);
    }

    private static String newId(String prefix) {
        return prefix + UUID.randomUUID();
    }

    private void requireMigrationSecret() {
        if (migrationSecret == null || migrationSecret.length() < 32) {
            throw new IllegalStateException("KYC migration secret must be configured on both systems");
        }
    }

    private String hmac(Map<String, byte[]> entries) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(migrationSecret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            for (String name : entries.keySet().stream().sorted().toList()) {
                byte[] nameBytes = name.getBytes(StandardCharsets.UTF_8);
                byte[] content = entries.get(name);
                mac.update(ByteBuffer.allocate(4).putInt(nameBytes.length).array());
                mac.update(nameBytes);
                mac.update(ByteBuffer.allocate(8).putLong(content.length).array());
                mac.update(content);
            }
            return java.util.HexFormat.of().formatHex(mac.doFinal());
        } catch (Exception ex) {
            throw new IllegalStateException("Could not sign migration package", ex);
        }
    }

    private Row row(Object entity, String caseId, String subjectId, String consentId, String supersededId) {
        Map<String, Object> values = new LinkedHashMap<>();
        String id = null;
        try {
            for (Field field : entity.getClass().getDeclaredFields()) {
                if (!scalar(field.getType())) continue;
                field.setAccessible(true);
                Object value = field.get(entity);
                values.put(field.getName(), value);
                if (field.isAnnotationPresent(Id.class)) id = value == null ? null : value.toString();
            }
        } catch (IllegalAccessException ex) {
            throw new IllegalStateException("Could not export migration data", ex);
        }
        if (id == null) throw new IllegalStateException("Migration record has no ID");
        return new Row(id, caseId, subjectId, consentId, supersededId, values);
    }

    private void apply(Row row, Object target) {
        if (row == null || row.values() == null) throw new IllegalArgumentException("Migration record is incomplete");
        try {
            for (Field field : target.getClass().getDeclaredFields()) {
                if (!scalar(field.getType()) || field.isAnnotationPresent(Id.class)
                        || field.getName().equals("version") || field.getName().equals("reviewVersion")) continue;
                if (!row.values().containsKey(field.getName())) continue;
                field.setAccessible(true);
                Object value = row.values().get(field.getName());
                field.set(target, value == null ? null : JSON.convertValue(value, field.getType()));
            }
        } catch (IllegalAccessException ex) {
            throw new IllegalStateException("Could not import migration data", ex);
        }
    }

    private static boolean scalar(Class<?> type) {
        return type == String.class || type == Boolean.class || type == Integer.class || type == Long.class
                || type == BigDecimal.class || type == LocalDate.class || type == LocalDateTime.class || type.isEnum();
    }

    private static void writeEntry(ZipOutputStream zip, String name, byte[] content) throws IOException {
        zip.putNextEntry(new ZipEntry(name));
        zip.write(content);
        zip.closeEntry();
    }

    private static Map<String, byte[]> readEntries(byte[] archive) {
        if (archive == null || archive.length == 0 || archive.length > MAX_PACKAGE_BYTES) {
            throw new IllegalArgumentException("Migration package must be at most 100 MB");
        }
        Map<String, byte[]> entries = new HashMap<>();
        long total = 0;
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(archive), StandardCharsets.UTF_8)) {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                String name = entry.getName();
                if (entry.isDirectory() || !(name.equals("manifest.json") || name.equals("signature.sha256")
                        || name.matches("documents/DOC-[0-9a-fA-F-]{36}")) || entries.containsKey(name)) {
                    throw new IllegalArgumentException("Migration package contains an invalid entry");
                }
                ByteArrayOutputStream content = new ByteArrayOutputStream();
                byte[] buffer = new byte[8192];
                int count;
                while ((count = zip.read(buffer)) != -1) {
                    total += count;
                    if (total > MAX_PACKAGE_BYTES) throw new IllegalArgumentException("Migration package exceeds 100 MB");
                    content.write(buffer, 0, count);
                }
                entries.put(name, content.toByteArray());
                zip.closeEntry();
            }
        } catch (IOException ex) {
            throw new IllegalArgumentException("Migration package is not a valid ZIP file", ex);
        }
        return entries;
    }

    private static String sha256(byte[] bytes) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(bytes);
            return java.util.HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 is unavailable", ex);
        }
    }

    public record Row(String id, String caseId, String subjectId, String consentId,
            String supersededId, Map<String, Object> values) { }

    public record DocumentRow(Row row, String entry, String sha256) { }

    public record PackageData(int version, String sourceCustomerId, Row customer,
            List<Row> keyPersons, List<Row> beneficialOwners, List<Row> signatories, List<Row> activities,
            List<Row> cases, List<Row> subjects, List<Row> consents, List<Row> aadhaarTransactions,
            List<Row> faceTransactions, List<Row> ckycRecords, List<Row> audits, List<DocumentRow> documents) { }

    public record ImportResult(String customerId, String kycStatus, boolean alreadyPresent) { }
}
