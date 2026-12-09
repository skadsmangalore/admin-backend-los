package com.los.customerServiceImpl;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.los.branchEntity.Branch;
import com.los.branchRepository.BranchRepository;
import com.los.customerEntity.*;
import com.los.customerException.*;
import com.los.customerRepository.*;
import com.los.customerRequest.*;
import com.los.customerResponse.*;
import com.los.customerService.CustomerService;
import com.los.kycServiceImpl.KycIdentityResetService;
import com.los.kycService.KycService;
import com.los.kycRequest.KycRequests;
import com.los.kycResponse.KycCaseResponse;
import com.los.kycException.KycCaseNotFoundException;
import com.los.kycEntity.CustomerAuthSignatory;
import com.los.kycRepository.CustomerAuthSignatoryRepository;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.annotation.Transactional;
import java.time.*;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.io.IOException;
import org.springframework.web.multipart.MultipartFile;
import java.util.*;

@Service
@Transactional
public class CustomerServiceImpl implements CustomerService {
	private static final ObjectMapper CSV_JSON_MAPPER = new ObjectMapper().findAndRegisterModules();

	private final CustomerRepository customerRepository;
	private final BranchRepository branchRepository;
	private final CustomerAuthSignatoryRepository signatoryRepository;
	private final KycIdentityResetService identityResetService;
	private final KycService kycService;
	@Autowired
	public CustomerServiceImpl(CustomerRepository customerRepository, BranchRepository branchRepository,
			CustomerAuthSignatoryRepository signatoryRepository, KycIdentityResetService identityResetService,
			KycService kycService) {
		this.customerRepository = customerRepository;
		this.branchRepository = branchRepository;
		this.signatoryRepository = signatoryRepository;
		this.identityResetService = identityResetService;
		this.kycService = kycService;
	}

	public CustomerServiceImpl(CustomerRepository customerRepository, BranchRepository branchRepository,
			CustomerAuthSignatoryRepository signatoryRepository, KycIdentityResetService identityResetService) {
		this(customerRepository, branchRepository, signatoryRepository, identityResetService, null);
	}

	public CustomerServiceImpl(CustomerRepository customerRepository, BranchRepository branchRepository,
			CustomerAuthSignatoryRepository signatoryRepository) {
		this(customerRepository, branchRepository, signatoryRepository, null);
	}

	public CustomerServiceImpl(CustomerRepository customerRepository, BranchRepository branchRepository) {
		this(customerRepository, branchRepository, null);
	}

	public CustomerServiceImpl(CustomerRepository customerRepository) {
		this(customerRepository, null);
	}

	@Override
	@Transactional(readOnly = true)
	public CustomerPageResponse search(int page, int pageSize, String search, String searchField, String type, String source,
			String kycStatus, String activeStatus, LocalDate from, LocalDate to, String sortBy, String sortDirection) {
		int safePage = Math.max(1, page);
		int safeSize = Math.min(Math.max(1, pageSize), 100);
		validateSearchCriteria(search, from, to);

		Specification<Customer> spec = buildCustomerSpecification(
				search, searchField, type, source, kycStatus, activeStatus, from, to
		);
		String sortColumn = "customerId".equals(sortBy) ? "id" : "createdAt";
		Sort sort = "asc".equalsIgnoreCase(sortDirection)
				? Sort.by(sortColumn).ascending()
				: Sort.by(sortColumn).descending();
		Page<Customer> result = customerRepository.findAll(
				spec,
				PageRequest.of(safePage - 1, safeSize, sort)
		);
		return new CustomerPageResponse(result.getContent().stream().map(c -> toResponse(c, false)).toList(), safePage, safeSize,
				result.getTotalElements(), result.getTotalPages());
	}

	private Specification<Customer> buildCustomerSpecification(
			String search, String searchField, String type, String source, String kycStatus,
			String activeStatus, LocalDate from, LocalDate to) {
		return (root, query, cb) -> {
			List<Predicate> predicates = new ArrayList<>();

			if (has(search)) {
				predicates.add(buildSearchPredicate(root, cb, search, searchField));
			}
			if (hasFilter(type)) {
				predicates.add(equalsIgnoreCase(root, cb, "type", type));
			}
			if (hasFilter(source)) {
				predicates.add(equalsIgnoreCase(root, cb, "source", source));
			}
			if (hasFilter(kycStatus)) {
				predicates.add(equalsIgnoreCase(root, cb, "kycStatus", kycStatus));
			}
			if (hasFilter(activeStatus)) {
				predicates.add(equalsIgnoreCase(root, cb, "status", activeStatus));
			}
			if (from != null) {
				predicates.add(cb.greaterThanOrEqualTo(
						root.<LocalDateTime>get("createdAt"), from.atStartOfDay()
				));
			}
			if (to != null) {
				predicates.add(cb.lessThan(
						root.<LocalDateTime>get("createdAt"), to.plusDays(1).atStartOfDay()
				));
			}

			return cb.and(predicates.toArray(Predicate[]::new));
		};
	}

	private Predicate buildSearchPredicate(
			Root<Customer> root, CriteriaBuilder cb, String search, String searchField) {
		String pattern = createLikePattern(search);

		if (!has(searchField) || "all".equalsIgnoreCase(searchField.trim())) {
			return cb.or(
					containsIgnoreCase(root, cb, "id", pattern),
					containsIgnoreCase(root, cb, "displayName", pattern),
					containsIgnoreCase(root, cb, "firstName", pattern),
					containsIgnoreCase(root, cb, "middleName", pattern),
					containsIgnoreCase(root, cb, "lastName", pattern),
					containsIgnoreCase(root, cb, "memberId", pattern),
					containsIgnoreCase(root, cb, "membershipNumber", pattern),
					containsIgnoreCase(root, cb, "pan", pattern),
					containsIgnoreCase(root, cb, "mobile", pattern),
					containsIgnoreCase(root, cb, "email", pattern),
					containsIgnoreCase(root, cb, "aadhaar", pattern),
					containsIgnoreCase(root, cb, "consumerAppCustomerId", pattern)
			);
		}

		return switch (searchField.trim().toLowerCase(Locale.ROOT)) {
			case "customerid" -> containsIgnoreCase(root, cb, "id", pattern);
			case "name" -> cb.or(
					containsIgnoreCase(root, cb, "displayName", pattern),
					containsIgnoreCase(root, cb, "firstName", pattern),
					containsIgnoreCase(root, cb, "middleName", pattern),
					containsIgnoreCase(root, cb, "lastName", pattern)
			);
			case "pan" -> containsIgnoreCase(root, cb, "pan", pattern);
			case "mobile" -> containsIgnoreCase(root, cb, "mobile", pattern);
			case "email" -> containsIgnoreCase(root, cb, "email", pattern);
			case "aadhaar" -> containsIgnoreCase(root, cb, "aadhaar", pattern);
			case "consumerappcustomerid" -> containsIgnoreCase(root, cb, "consumerAppCustomerId", pattern);
			case "memberid" -> containsIgnoreCase(root, cb, "memberId", pattern);
			case "membershipnumber" -> containsIgnoreCase(root, cb, "membershipNumber", pattern);
			default -> throw new IllegalArgumentException(
					"Unsupported searchField. Supported values are customerId, name, pan, mobile, email, "
							+ "aadhaar, consumerAppCustomerId, memberId and membershipNumber"
			);
		};
	}

	private Predicate containsIgnoreCase(
			Root<Customer> root, CriteriaBuilder cb, String property, String pattern) {
		return cb.like(cb.lower(root.<String>get(property)), pattern, '\\');
	}

	private Predicate equalsIgnoreCase(
			Root<Customer> root, CriteriaBuilder cb, String property, String value) {
		return cb.equal(
				cb.lower(root.<String>get(property)),
				value.trim().toLowerCase(Locale.ROOT)
		);
	}

	private String createLikePattern(String search) {
		String escaped = search.trim().toLowerCase(Locale.ROOT)
				.replace("\\", "\\\\")
				.replace("%", "\\%")
				.replace("_", "\\_");
		return "%" + escaped + "%";
	}

	private boolean hasFilter(String value) {
		return has(value) && !"All".equalsIgnoreCase(value.trim());
	}

	private void validateSearchCriteria(String search, LocalDate from, LocalDate to) {
		if (has(search) && search.trim().length() > 200) {
			throw new IllegalArgumentException("search must not contain more than 200 characters");
		}
		if (from != null && to != null && from.isAfter(to)) {
			throw new IllegalArgumentException("registeredFrom cannot be after registeredTo");
		}
	}

	@Override
	@Transactional(readOnly = true)
	public CustomerResponse getById(String id) {
		return toResponse(find(id), true);
	}

	@Override
	@Transactional(readOnly = true)
	public CustomerIdentityAvailabilityResponse checkIdentityAvailability(CustomerIdentityAvailabilityRequest request) {
		String pan = trimToNull(request.pan());
		String aadhaar = trimToNull(request.aadhaar());
		if (pan == null && aadhaar == null) {
			throw new IllegalArgumentException("PAN or Aadhaar is required");
		}
		return new CustomerIdentityAvailabilityResponse(
				pan != null && customerRepository.existsByPanIgnoreCase(pan.toUpperCase(Locale.ROOT)),
				aadhaar != null && customerRepository.existsByAadhaar(aadhaar));
	}

	@Override
	public CustomerResponse create(CustomerCreateRequest r, String actor) {
		validateCreateRequest(r);
		String registeredBranch = resolveRegisteredBranch(r);
		String pan = r.pan().trim().toUpperCase();
		if (customerRepository.existsByPanIgnoreCase(pan))
			throw new DuplicatePanException(pan);
		if ("Individual".equals(r.type()) && customerRepository.existsByAadhaar(r.aadhaar().trim()))
			throw new DuplicateAadhaarException();
		if (customerRepository.existsByMobile(r.mobile().trim()))
			throw new DuplicateMobileException();
		if ("Individual".equals(r.type()))
			validateMemberIdentifiers(r.memberId(), r.membershipNumber(), null, true, true);
		Customer c = new Customer();
		c.setId("C" + String.format("%06d", nextSequence()));
		c.setType(r.type().trim());
		c.setStatus(r.status().trim());
		c.setStatusReason(r.statusReason());
		c.setSource(r.source().trim());
		c.setFirstName(trimToNull(r.firstName()));
		c.setMiddleName(trimToNull(r.middleName()));
		c.setLastName(trimToNull(r.lastName()));
		c.setDisplayName(resolveDisplayName(r));
		c.setDob(r.dob());
		c.setGender(r.gender());
		c.setPan(pan);
		c.setAadhaar(r.aadhaar().trim());
		c.setMobile(r.mobile().trim());
		c.setEmail(r.email().trim().toLowerCase(Locale.ROOT));
		c.setAlternateMobile(trimToNull(r.alternateMobile()));
		c.setAlternateEmail(lowerOrNull(r.alternateEmail()));
		c.setMemberId("Individual".equals(r.type()) ? trimToNull(r.memberId()) : null);
		c.setMembershipNumber("Individual".equals(r.type()) ? trimToNull(r.membershipNumber()) : null);
		c.setMaritalStatus(trimToNull(r.maritalStatus()));
		c.setFatherOrSpouseName(trimToNull(r.fatherOrSpouseName()));
		c.setNationality(trimToNull(r.nationality()));
		c.setResidentialStatus(trimToNull(r.residentialStatus()));
		c.setNumberOfDependents(r.numberOfDependents());
		c.setConsumerAppCustomerId(r.consumerAppCustomerId());
		c.setRegisteredBranch(registeredBranch);
		c.setKycStatus("Pending");
		c.setCreatedAt(LocalDateTime.now());
		c.setCreatedBy(actor);
		copyCreateFields(c, r);
		addActivityInternal(c, "Customer registered via " + r.source(), actor);
		Customer saved = customerRepository.save(c);
		if ("Organisation".equals(saved.getType()) && r.organisation().authorizedSignatories() != null) {
			syncAuthorisedSignatories(saved, r.organisation().authorizedSignatories(), actor);
		}
		return toResponse(saved, true);
	}

	@Override
	public CustomerResponse update(String id, CustomerUpdateRequest r, String actor) {
		Customer c = find(id);
		rejectBranchChangeInProfilePatch(c, r);
		Map<String, List<String>> originalIdentities = organisationIdentities(c);
		String previousType = c.getType();
		String previousMemberId = c.getMemberId();
		String previousMembershipNumber = c.getMembershipNumber();
		validatePatchRequest(c, r);
		validatePanUpdate(c, r.pan());
		validateAadhaarUpdate(c, r);
		if (r.mobile() != null && !r.mobile().trim().equals(c.getMobile())
				&& customerRepository.existsByMobileAndIdNot(r.mobile().trim(), c.getId()))
			throw new DuplicateMobileException();
		copyPatch(c, r, actor);
		if ("Individual".equals(c.getType())) {
			validateMemberIdentifiers(c.getMemberId(), c.getMembershipNumber(), c.getId(),
					!"Individual".equals(previousType) || !Objects.equals(canonicalMemberValue(previousMemberId), canonicalMemberValue(c.getMemberId())),
					!"Individual".equals(previousType) || !Objects.equals(canonicalMemberValue(previousMembershipNumber), canonicalMemberValue(c.getMembershipNumber())));
		}
		c.setUpdatedAt(LocalDateTime.now());
		c.setUpdatedBy(actor);
		addActivityInternal(c, "Customer profile updated", actor);
		Customer saved = customerRepository.save(c);
		if ("Organisation".equals(saved.getType()) && r.organisation() != null
				&& r.organisation().authorizedSignatories() != null) {
			syncAuthorisedSignatories(saved, r.organisation().authorizedSignatories(), actor);
		} else if ("Organisation".equals(previousType) && !"Organisation".equals(saved.getType())
				&& signatoryRepository != null) {
			syncAuthorisedSignatories(saved, List.of(), actor);
		}
		resetChangedIdentities(saved, originalIdentities, actor);
		return toResponse(saved, true);
	}

	@Override
	public CustomerResponse transferBranch(String id, String branchId, String actor) {
		Customer customer = find(id);
		if (!has(branchId)) throw new IllegalArgumentException("Branch ID is required");
		Branch branch = branchRepository.findByBranchIdIgnoreCase(branchId.trim())
				.orElseThrow(() -> new IllegalArgumentException("Branch ID does not exist"));
		if (!"Active".equalsIgnoreCase(branch.getStatus()))
			throw new IllegalArgumentException("Selected branch is inactive");
		String branchName = has(branch.getBranchName()) ? branch.getBranchName().trim()
				: "Head Office".equalsIgnoreCase(branch.getType()) ? "Head Office" : branch.getBankName();
		if (!has(branchName) || branchName.length() > 100 || !has(branch.getBankName()) || !has(branch.getIfscCode()))
			throw new IllegalArgumentException("Selected branch is missing its name, bank name or IFSC code");
		String previousBranch = customer.getAccountBranchId();
		customer.setAccountBranchId(branch.getBranchId());
		customer.setAccountBranchName(branchName.trim());
		customer.setAccountIfscCode(branch.getIfscCode().trim().toUpperCase(Locale.ROOT));
		customer.setRegisteredBranch(branch.getBranchId());
		customer.setUpdatedAt(LocalDateTime.now());
		customer.setUpdatedBy(actor);
		addActivityInternal(customer, "Customer branch changed from "
				+ (has(previousBranch) ? previousBranch : "unassigned") + " to " + branch.getBranchId(), actor);
		return toResponse(customerRepository.save(customer), true);
	}

	private void rejectBranchChangeInProfilePatch(Customer customer, CustomerUpdateRequest request) {
		if (request.registeredBranch() != null
				&& !Objects.equals(trimToNull(request.registeredBranch()), customer.getRegisteredBranch()))
			throw new IllegalArgumentException("Use branch transfer to change the customer branch");
		AccountDetailsUpdateRequest account = request.accountDetails();
		if (account == null) return;
		if ((account.branchId() != null && !account.branchId().trim().equalsIgnoreCase(Objects.toString(customer.getAccountBranchId(), "")))
				|| (account.branchName() != null && !account.branchName().trim().equalsIgnoreCase(Objects.toString(customer.getAccountBranchName(), "")))
				|| (account.ifscCode() != null && !account.ifscCode().trim().equalsIgnoreCase(Objects.toString(customer.getAccountIfscCode(), ""))))
			throw new IllegalArgumentException("Use branch transfer to change the customer branch");
	}

	private Map<String, List<String>> organisationIdentities(Customer c) {
		Map<String, List<String>> identities = new HashMap<>();
		if (!"Organisation".equals(c.getType())) return identities;
		identities.put(c.getId(), Arrays.asList(canonicalIdentity(c.getPan()), canonicalIdentity(c.getAadhaar())));
		c.getKeyPersons().forEach(p -> identities.put(p.getPersonId(),
				Arrays.asList(canonicalIdentity(p.getPan()), canonicalIdentity(p.getAadhaar()),
						canonicalIdentity(p.getExistingCustomerId()))));
		c.getBeneficialOwners().forEach(p -> identities.put(p.getId(),
				Arrays.asList(canonicalIdentity(p.getPanOrId()), canonicalIdentity(p.getAadhaar()),
						canonicalIdentity(p.getExistingCustomerId()))));
		return identities;
	}

	private String canonicalIdentity(String value) {
		return value == null ? null : value.trim().toUpperCase(Locale.ROOT);
	}

	private void resetChangedIdentities(Customer c, Map<String, List<String>> original, String actor) {
		Set<String> changed = new HashSet<>();
		organisationIdentities(c).forEach((id, identity) -> {
			if (original.containsKey(id) && !Objects.equals(original.get(id), identity)) changed.add(id);
		});
		if (changed.isEmpty()) return;
		c.getKeyPersons().stream().filter(p -> changed.contains(p.getPersonId()))
				.forEach(p -> p.setKycStatus("PENDING"));
		c.getBeneficialOwners().stream().filter(p -> changed.contains(p.getId()))
				.forEach(p -> p.setKycStatus("PENDING"));
		c.setKycStatus("Pending");
		c.setKycVerificationDate(null);
		c.setKycReferenceNumber(null);
		c.setKycVerificationSource(null);
		c.setKycRemarks("Identity details changed; fresh verification is required.");
		if (identityResetService != null) identityResetService.reset(c, changed, actor);
		addActivityInternal(c, "Identity details changed; KYC reset to Pending", actor);
	}

	private void validatePanUpdate(Customer customer, String requestedPan) {
		if (requestedPan == null) {
			return;
		}
		String normalizedPan = requestedPan.trim().toUpperCase(Locale.ROOT);
		customerRepository.findByPanIgnoreCase(normalizedPan)
				.filter(existing -> !Objects.equals(existing.getId(), customer.getId()))
				.ifPresent(existing -> {
					throw new DuplicatePanException(normalizedPan);
				});
	}

	private void validateAadhaarUpdate(Customer customer, CustomerUpdateRequest request) {
		String targetAadhaar = request.aadhaar() == null ? customer.getAadhaar() : request.aadhaar().trim();
		if (targetAadhaar == null || targetAadhaar.equals(customer.getAadhaar())) return;
		if ("Individual".equals(customer.getType()) && "Verified".equalsIgnoreCase(customer.getKycStatus()))
			throw new IllegalArgumentException("Aadhaar cannot be changed after KYC verification");
		String targetType = has(request.type()) ? request.type().trim() : customer.getType();
		if (!"Individual".equals(targetType)) return;
		if (customerRepository.existsByAadhaarAndIdNot(targetAadhaar, customer.getId()))
			throw new DuplicateAadhaarException();
	}

	private String canonicalMemberValue(String value) {
		String trimmed = trimToNull(value);
		return trimmed == null ? null : trimmed.toUpperCase(Locale.ROOT);
	}

	private void validateMemberIdentifiers(String memberId, String membershipNumber, String customerId,
			boolean checkMemberId, boolean checkMembershipNumber) {
		String normalizedMemberId = trimToNull(memberId);
		String normalizedMembershipNumber = trimToNull(membershipNumber);
		if (checkMemberId && normalizedMemberId != null
				&& (customerId == null ? customerRepository.countByNormalizedMemberId(normalizedMemberId)
						: customerRepository.countByNormalizedMemberIdExcluding(normalizedMemberId, customerId)) > 0)
			throw new DuplicateMemberIdException();
		if (checkMembershipNumber && normalizedMembershipNumber != null
				&& (customerId == null ? customerRepository.countByNormalizedMembershipNumber(normalizedMembershipNumber)
						: customerRepository.countByNormalizedMembershipNumberExcluding(normalizedMembershipNumber, customerId)) > 0)
			throw new DuplicateMembershipNumberException();
	}

	@Override
	public CustomerResponse advanceKycStatus(String id, String actor) {
		Customer c = find(id);
		boolean pendingCustomer = "Pending".equals(c.getKycStatus());
		boolean reviewCustomer = "In Review".equals(c.getKycStatus());
		if (!pendingCustomer && !reviewCustomer) {
			throw new InvalidKycTransitionException(c.getKycStatus());
		}
		if (kycService == null) throw new IllegalStateException("KYC workflow service is unavailable");

		KycCaseResponse current;
		try {
			current = kycService.currentCase(id);
		} catch (KycCaseNotFoundException missingCase) {
			current = kycService.createCase(id, new KycRequests.CreateCase("HYBRID"), actor);
		}
		if (!Boolean.TRUE.equals(current.active())) {
			current = kycService.createCase(id, new KycRequests.CreateCase("HYBRID"), actor);
		}
		if ("PENDING".equals(current.status())) {
			kycService.syncUnassignedDocuments(current.caseId());
			current = kycService.submit(current.caseId(), current.version(), actor);
		}
		if (!"IN_REVIEW".equals(current.status())) {
			throw new InvalidKycTransitionException(c.getKycStatus());
		}
		// A KYC case may already have been submitted from the KYC page. Repair a
		// stale customer summary from that authoritative case without creating a
		// second review transition.
		if (!"In Review".equals(c.getKycStatus())) {
			c.setKycStatus("In Review");
			c.setUpdatedAt(LocalDateTime.now());
			c.setUpdatedBy(actor);
			addActivityInternal(c, "KYC status synchronized to In Review", actor);
			customerRepository.save(c);
		}
		return getById(id);
	}

	@Override
	public CustomerResponse addActivity(String id, AddActivityRequest r, String actor) {
		Customer c = find(id);
		addActivityInternal(c, r.description(), actor);
		c.setUpdatedAt(LocalDateTime.now());
		c.setUpdatedBy(actor);
		return toResponse(customerRepository.save(c));
	}

	@Override
	public CustomerImportResponse importCsv(MultipartFile file, String actor) {
		if (file == null || file.isEmpty()) {
			throw new IllegalArgumentException("CSV file is required");
		}
		if (file.getSize() > 5L * 1024 * 1024) {
			throw new CustomerImportFileTooLargeException();
		}
		if (file.getOriginalFilename() == null
				|| !file.getOriginalFilename().trim().toLowerCase(Locale.ROOT).endsWith(".csv")) {
			throw new IllegalArgumentException("Only CSV files are supported");
		}

		try {
			String content = new String(file.getBytes(), StandardCharsets.UTF_8);
			String header = content.split("\\R", 2)[0];
			char separator = header.indexOf('\t') >= 0 && header.indexOf(',') < 0 ? '\t' : ',';
			List<CsvRecord> records = parseCsv(content, separator);
			if (records.isEmpty()) {
				throw new IllegalArgumentException("CSV header row is required");
			}

			List<String> headers = validateAndNormalizeHeaders(records.getFirst());
			if (records.size() == 1) {
				return new CustomerImportResponse(0, List.of(), List.of());
			}
			if (records.size() - 1 > 2000) {
				throw new IllegalArgumentException("CSV file cannot contain more than 2000 data rows");
			}

			List<CustomerResponse> imported = new ArrayList<>();
			List<CustomerImportResponse.SkippedRow> skipped = new ArrayList<>();
			Set<String> pans = new HashSet<>();
			Set<String> aadhaars = new HashSet<>();
			Set<String> mobiles = new HashSet<>();
			Set<String> memberIds = new HashSet<>();
			Set<String> membershipNumbers = new HashSet<>();

			for (int i = 1; i < records.size(); i++) {
				CsvRecord csvRecord = records.get(i);
				boolean persisting = false;
				try {
					Map<String, String> row = toRow(headers, csvRecord);
					String pan = validateBasicImportFields(row);
					if (pans.contains(pan) || customerRepository.existsByPanIgnoreCase(pan)) {
						skipped.add(new CustomerImportResponse.SkippedRow(
								csvRecord.rowNumber(), "Duplicate PAN " + pan));
						continue;
					}

					Customer c = customer(row, pan, actor);
					if (mobiles.contains(c.getMobile()) || customerRepository.existsByMobile(c.getMobile())) {
						skipped.add(new CustomerImportResponse.SkippedRow(csvRecord.rowNumber(), "Duplicate mobile number"));
						continue;
					}
					if ("Individual".equals(c.getType())
							&& (aadhaars.contains(c.getAadhaar()) || customerRepository.existsByAadhaar(c.getAadhaar()))) {
						skipped.add(new CustomerImportResponse.SkippedRow(csvRecord.rowNumber(), "Duplicate Aadhaar"));
						continue;
					}
					if ("Individual".equals(c.getType())) {
						String memberId = canonicalMemberValue(c.getMemberId());
						String membershipNumber = canonicalMemberValue(c.getMembershipNumber());
						if (memberId != null && memberIds.contains(memberId)) {
							skipped.add(new CustomerImportResponse.SkippedRow(csvRecord.rowNumber(), "Duplicate Member ID"));
							continue;
						}
						if (membershipNumber != null && membershipNumbers.contains(membershipNumber)) {
							skipped.add(new CustomerImportResponse.SkippedRow(csvRecord.rowNumber(), "Duplicate Membership Number"));
							continue;
						}
						try {
							validateMemberIdentifiers(c.getMemberId(), c.getMembershipNumber(), null, true, true);
						} catch (DuplicateMemberIdException ex) {
							skipped.add(new CustomerImportResponse.SkippedRow(csvRecord.rowNumber(), "Duplicate Member ID"));
							continue;
						} catch (DuplicateMembershipNumberException ex) {
							skipped.add(new CustomerImportResponse.SkippedRow(csvRecord.rowNumber(), "Duplicate Membership Number"));
							continue;
						}
					}
					List<AuthorizedSignatoryRequest> signatories = importSignatories(
							v(row, "organisation.authorizedSignatories"), c.getType());
					c.setId("C" + String.format("%06d", nextSequence()));
					persisting = true;
					Customer saved = customerRepository.save(c);
					if (!signatories.isEmpty()) syncAuthorisedSignatories(saved, signatories, actor);
					imported.add(toResponse(saved));
					pans.add(pan);
					mobiles.add(c.getMobile());
					if ("Individual".equals(c.getType())) {
						aadhaars.add(c.getAadhaar());
						if (canonicalMemberValue(c.getMemberId()) != null) memberIds.add(canonicalMemberValue(c.getMemberId()));
						if (canonicalMemberValue(c.getMembershipNumber()) != null) membershipNumbers.add(canonicalMemberValue(c.getMembershipNumber()));
					}
				} catch (IllegalArgumentException ex) {
					if (persisting) throw new IllegalStateException("Could not finish importing row "
							+ csvRecord.rowNumber() + "; the import has been rolled back", ex);
					skipped.add(new CustomerImportResponse.SkippedRow(
							csvRecord.rowNumber(), safeImportReason(ex)));
				}
			}
			return new CustomerImportResponse(imported.size(), imported, skipped);
		} catch (IOException e) {
			throw new IllegalArgumentException("Could not read CSV file");
		}
	}

	@Override
	@Transactional(readOnly = true)
	public byte[] exportCsv(String search, String searchField, String type, String source, String kycStatus, String activeStatus,
			LocalDate from, LocalDate to) {
		validateSearchCriteria(search, from, to);
		Specification<Customer> spec = buildCustomerSpecification(
				search, searchField, type, source, kycStatus, activeStatus, from, to
		);
		List<Customer> cs = customerRepository.findAll(spec, Sort.by("createdAt").descending());
		List<String> out = new ArrayList<>();
		out.add(String.join(",", COLS));
		for (Customer c : cs)
			out.add(line(c));
		return String.join("\n", out).getBytes(StandardCharsets.UTF_8);
	}

	private static final List<String> COLS = List.of(
			"id", "type", "status", "statusReason", "statusChangedDate", "statusChangedBy", "source",
			"consumerAppCustomerId", "registeredBranch", "firstName", "middleName", "lastName",
			"organisation.entityName", "dob", "gender", "pan", "aadhaar", "mobile", "email",
			"alternateMobile", "memberId", "membershipNumber", "maritalStatus", "fatherSpouseName",
			"nationality", "residentialStatus", "numberOfDependents",
			"address.type", "address.line1", "address.line2", "address.city", "address.district",
			"address.state", "address.country", "address.pincode",
			"permanentAddress.line1", "permanentAddress.line2", "permanentAddress.city",
			"permanentAddress.district", "permanentAddress.state", "permanentAddress.country",
			"permanentAddress.pincode",
			"employment.type", "employment.employerOrBusinessName", "employment.designationOrBusinessType",
			"employment.startDate", "employment.employeeId", "employment.department",
			"employment.existingEmployerLoans", "employment.hasExistingLoans",
			"financial.monthlyNetIncome", "financial.otherMonthlyIncome", "financial.existingMonthlyObligations",
			"occupationType", "occupationDetails.practiceName", "occupationDetails.natureOfWork",
			"occupationDetails.selfEmployedStartDate", "occupationDetails.profession",
			"occupationDetails.practiceOrgName", "occupationDetails.yearsInProfession",
			"occupationDetails.agricultureType", "occupationDetails.landOwnershipType",
			"occupationDetails.landArea", "occupationDetails.landAreaUnit",
			"occupationDetails.yearsInAgriculture", "occupationDetails.institutionName",
			"occupationDetails.courseProgram", "occupationDetails.expectedGraduationYear",
			"occupationDetails.previousOccupation", "occupationDetails.previousEmployer",
			"occupationDetails.pensionType", "occupationDetails.occupationDescription",
			"sourceOfIncome", "annualIncome",
			"organisation.operationType", "organisation.constitution", "organisation.mcaRegistrationNo",
			"organisation.industryType", "organisation.annualTurnover", "organisation.gstin",
			"organisation.keyPersons", "organisation.authorisedSignatory",
			"organisation.authorizedSignatories",
			"organisation.tradeName",
			"organisation.countryOfIncorporation", "organisation.stateOfRegistration",
			"organisation.yearsInBusiness", "organisation.numberOfEmployees", "organisation.cin",
			"organisation.llpin", "organisation.tanNumber", "organisation.udyamRegistrationNo",
			"organisation.subIndustry", "organisation.productsServices", "organisation.operatingLocations",
			"organisation.businessDescription", "organisation.annualRevenue", "organisation.annualProfit",
			"organisation.netWorth", "organisation.existingDebt", "organisation.primaryContactName",
			"organisation.primaryContactDesignation",
			"accountDetails.branchName", "accountDetails.branchId", "accountDetails.ifscCode",
			"accountDetails.accountType", "accountDetails.holdingType",
			"nominee.name", "nominee.relationship", "eSignStatus",
			"locationVerification.verified", "locationVerification.latitude", "locationVerification.longitude",
			"locationVerification.checkedAt", "locationVerification.note",
			"kycStatus", "kycDetails.verificationDate", "kycDetails.verificationSource",
			"kycDetails.referenceNumber", "kycDetails.remarks",
			"createdAt", "createdBy", "updatedAt", "updatedBy"
	);

	private String line(Customer c) {
		return COLS.stream().map(column -> esc(exportValue(c, column)))
				.collect(java.util.stream.Collectors.joining(","));
	}

	private Object exportValue(Customer c, String column) {
		return switch (column) {
			case "id" -> c.getId();
			case "type" -> c.getType();
			case "status" -> c.getStatus();
			case "statusReason" -> c.getStatusReason();
			case "statusChangedDate" -> c.getStatusChangedAt();
			case "statusChangedBy" -> c.getStatusChangedBy();
			case "source" -> c.getSource();
			case "consumerAppCustomerId" -> c.getConsumerAppCustomerId();
			case "registeredBranch" -> c.getRegisteredBranch();
			case "firstName" -> c.getFirstName();
			case "middleName" -> c.getMiddleName();
			case "lastName" -> c.getLastName();
			case "organisation.entityName" -> "Organisation".equals(c.getType()) ? c.getDisplayName() : null;
			case "dob" -> c.getDob();
			case "gender" -> c.getGender();
			case "pan" -> c.getPan();
			case "aadhaar" -> c.getAadhaar();
			case "mobile" -> c.getMobile();
			case "email" -> c.getEmail();
			case "alternateMobile" -> c.getAlternateMobile();
			case "memberId" -> c.getMemberId();
			case "membershipNumber" -> c.getMembershipNumber();
			case "maritalStatus" -> c.getMaritalStatus();
			case "fatherSpouseName" -> c.getFatherOrSpouseName();
			case "nationality" -> c.getNationality();
			case "residentialStatus" -> c.getResidentialStatus();
			case "numberOfDependents" -> c.getNumberOfDependents();
			case "address.type" -> c.getAddressType();
			case "address.line1" -> c.getAddressLine1();
			case "address.line2" -> c.getAddressLine2();
			case "address.city" -> c.getCity();
			case "address.district" -> c.getDistrict();
			case "address.state" -> c.getState();
			case "address.country" -> c.getCountry();
			case "address.pincode" -> c.getPincode();
			case "permanentAddress.line1" -> c.getPermanentAddressLine1();
			case "permanentAddress.line2" -> c.getPermanentAddressLine2();
			case "permanentAddress.city" -> c.getPermanentCity();
			case "permanentAddress.district" -> c.getPermanentDistrict();
			case "permanentAddress.state" -> c.getPermanentState();
			case "permanentAddress.country" -> c.getPermanentCountry();
			case "permanentAddress.pincode" -> c.getPermanentPincode();
			case "employment.type" -> c.getEmploymentType();
			case "employment.employerOrBusinessName" -> c.getEmployerName();
			case "employment.designationOrBusinessType" -> c.getDesignation();
			case "employment.startDate" -> c.getEmploymentStartDate();
			case "employment.employeeId" -> c.getEmployeeId();
			case "employment.department" -> c.getDepartment();
			case "employment.existingEmployerLoans" -> c.getExistingEmployerLoans();
			case "employment.hasExistingLoans" -> c.getHasExistingLoans();
			case "financial.monthlyNetIncome" -> c.getMonthlyNetIncome();
			case "financial.otherMonthlyIncome" -> c.getOtherMonthlyIncome();
			case "financial.existingMonthlyObligations" -> c.getExistingMonthlyObligations();
			case "occupationType" -> c.getOccupationType();
			case "occupationDetails.practiceName" -> c.getPracticeName();
			case "occupationDetails.natureOfWork" -> c.getNatureOfWork();
			case "occupationDetails.selfEmployedStartDate" -> c.getSelfEmployedStartDate();
			case "occupationDetails.profession" -> c.getProfession();
			case "occupationDetails.practiceOrgName" -> c.getPracticeOrgName();
			case "occupationDetails.yearsInProfession" -> c.getYearsInProfession();
			case "occupationDetails.agricultureType" -> c.getAgricultureType();
			case "occupationDetails.landOwnershipType" -> c.getLandOwnershipType();
			case "occupationDetails.landArea" -> c.getLandArea();
			case "occupationDetails.landAreaUnit" -> c.getLandAreaUnit();
			case "occupationDetails.yearsInAgriculture" -> c.getYearsInAgriculture();
			case "occupationDetails.institutionName" -> c.getInstitutionName();
			case "occupationDetails.courseProgram" -> c.getCourseProgram();
			case "occupationDetails.expectedGraduationYear" -> c.getExpectedGraduationYear();
			case "occupationDetails.previousOccupation" -> c.getPreviousOccupation();
			case "occupationDetails.previousEmployer" -> c.getPreviousEmployer();
			case "occupationDetails.pensionType" -> c.getPensionType();
			case "occupationDetails.occupationDescription" -> c.getOccupationDescription();
			case "sourceOfIncome" -> c.getSourceOfIncome();
			case "annualIncome" -> c.getAnnualIncome();
			case "organisation.operationType" -> c.getOrganisationOperationType();
			case "organisation.constitution" -> c.getOrganisationConstitution();
			case "organisation.mcaRegistrationNo" -> c.getMcaRegistrationNumber();
			case "organisation.industryType" -> c.getIndustryType();
			case "organisation.annualTurnover" -> c.getAnnualTurnover();
			case "organisation.gstin" -> c.getGstin();
			case "organisation.beneficialOwners" -> beneficialOwnersJson(c);
			case "organisation.keyPersons" -> keyPersonsJson(c);
			case "organisation.authorisedSignatory" -> c.getOrganisationAuthorisedSignatory();
			case "organisation.authorizedSignatories" -> signatoriesJson(c);
			case "organisation.tradeName" -> c.getOrganisationTradeName();
			case "organisation.countryOfIncorporation" -> c.getOrganisationCountryOfIncorporation();
			case "organisation.stateOfRegistration" -> c.getOrganisationStateOfRegistration();
			case "organisation.yearsInBusiness" -> c.getOrganisationYearsInBusiness();
			case "organisation.numberOfEmployees" -> c.getOrganisationNumberOfEmployees();
			case "organisation.cin" -> c.getOrganisationCin();
			case "organisation.llpin" -> c.getOrganisationLlpin();
			case "organisation.tanNumber" -> c.getOrganisationTanNumber();
			case "organisation.udyamRegistrationNo" -> c.getOrganisationUdyamRegistrationNo();
			case "organisation.subIndustry" -> c.getOrganisationSubIndustry();
			case "organisation.productsServices" -> c.getOrganisationProductsServices();
			case "organisation.operatingLocations" -> c.getOrganisationOperatingLocations();
			case "organisation.businessDescription" -> c.getOrganisationBusinessDescription();
			case "organisation.annualRevenue" -> c.getOrganisationAnnualRevenue();
			case "organisation.annualProfit" -> c.getOrganisationAnnualProfit();
			case "organisation.netWorth" -> c.getOrganisationNetWorth();
			case "organisation.existingDebt" -> c.getOrganisationExistingDebt();
			case "organisation.primaryContactName" -> c.getOrganisationPrimaryContactName();
			case "organisation.primaryContactDesignation" -> c.getOrganisationPrimaryContactDesignation();
			case "accountDetails.branchName" -> c.getAccountBranchName();
			case "accountDetails.branchId" -> c.getAccountBranchId();
			case "accountDetails.ifscCode" -> c.getAccountIfscCode();
			case "accountDetails.accountType" -> c.getAccountType();
			case "accountDetails.holdingType" -> c.getAccountHoldingType();
			case "nominee.name" -> c.getNomineeName();
			case "nominee.relationship" -> c.getNomineeRelationship();
			case "eSignStatus" -> c.getESignStatus();
			case "locationVerification.verified" -> c.getLocationVerified();
			case "locationVerification.latitude" -> c.getLocationLatitude();
			case "locationVerification.longitude" -> c.getLocationLongitude();
			case "locationVerification.checkedAt" -> c.getLocationCheckedAt();
			case "locationVerification.note" -> c.getLocationNote();
			case "kycStatus" -> c.getKycStatus();
			case "kycDetails.verificationDate" -> c.getKycVerificationDate();
			case "kycDetails.verificationSource" -> c.getKycVerificationSource();
			case "kycDetails.referenceNumber" -> c.getKycReferenceNumber();
			case "kycDetails.remarks" -> c.getKycRemarks();
			case "createdAt" -> c.getCreatedAt();
			case "createdBy" -> c.getCreatedBy();
			case "updatedAt" -> c.getUpdatedAt();
			case "updatedBy" -> c.getUpdatedBy();
			default -> throw new IllegalStateException("Unsupported customer CSV column " + column);
		};
	}

	private String esc(Object x) {
		String s = x == null ? "" : String.valueOf(x);
		return s.contains(",") || s.contains("\"") || s.contains("\r") || s.contains("\n")
				? "\"" + s.replace("\"", "\"\"") + "\""
				: s;
	}

	private String beneficialOwnersJson(Customer customer) {
		if (!"Organisation".equals(customer.getType())) {
			return null;
		}
		List<BeneficialOwnerRequest> owners = customer.getBeneficialOwners().stream()
				.map(owner -> new BeneficialOwnerRequest(
						owner.getName(), owner.getPanOrId(), owner.getSharePercentage(),
						fullOrMaskedAadhaar(owner.getAadhaar(), owner.getAadhaarLast4()), owner.getDob(), owner.getGender(),
						owner.getNationality(), owner.getAddress(), owner.getMobile(), owner.getEmail(),
						owner.getControlPercentage(), owner.getNatureOfControl(),
						owner.getCersaiRegistrationNo(), owner.getExistingCustomerId(), owner.getIsPep()))
				.toList();
		try {
			return CSV_JSON_MAPPER.writeValueAsString(owners);
		} catch (JsonProcessingException ex) {
			throw new IllegalStateException("Could not serialize organisation beneficial owners", ex);
		}
	}

	private String keyPersonsJson(Customer customer) {
		if (!"Organisation".equals(customer.getType())) return null;
		List<KeyPersonRequest> persons = customer.getKeyPersons().stream()
				.map(person -> new KeyPersonRequest(
						person.getPersonId(), person.getExistingCustomerId(), person.getName(),
						person.getRole(), person.getDesignation(), person.getPan(),
						fullOrMaskedAadhaar(person.getAadhaar(), person.getAadhaarLast4()), person.getDob(), person.getGender(),
						person.getNationality(), person.getAddress(), person.getMobile(), person.getEmail(),
						person.getDin(), person.getOwnershipPercentage(), person.getDateOfAppointment()))
				.toList();
		try {
			return CSV_JSON_MAPPER.writeValueAsString(persons);
		} catch (JsonProcessingException ex) {
			throw new IllegalStateException("Could not serialize organisation key persons", ex);
		}
	}

	private String signatoriesJson(Customer customer) {
		if (!"Organisation".equals(customer.getType())) return null;
		List<AuthorizedSignatoryRequest> signatories = signatoryRepository == null ? List.of()
				: signatoryRepository.findByCustomer_IdAndActiveTrueOrderByFullNameAsc(customer.getId()).stream()
						.map(signatory -> new AuthorizedSignatoryRequest(
								signatory.getId(), signatory.getExistingCustomerId(), signatory.getFullName(),
								signatory.getDesignation(), signatory.getPan(),
								fullOrMaskedAadhaar(signatory.getAadhaar(), signatory.getAadhaarLast4()),
								signatory.getMobile(), signatory.getEmail(), signatory.getAuthorityType(),
								signatory.getSigningAuthority(), signatory.getScopeOfAuthority(),
								signatory.getBoardResolutionRef(), signatory.getEffectiveDate(), signatory.getExpiryDate()))
						.toList();
		try {
			return CSV_JSON_MAPPER.writeValueAsString(signatories);
		} catch (JsonProcessingException ex) {
			throw new IllegalStateException("Could not serialize authorised signatories", ex);
		}
	}

	private String fullOrMaskedAadhaar(String fullAadhaar, String last4) {
		return has(fullAadhaar) ? fullAadhaar : maskedAadhaar(last4);
	}

	private List<AuthorizedSignatoryRequest> importSignatories(String json, String customerType) {
		if (!has(json) || !"Organisation".equals(customerType)) return List.of();
		try {
			List<AuthorizedSignatoryRequest> signatories = CSV_JSON_MAPPER.readValue(
					json, new TypeReference<List<AuthorizedSignatoryRequest>>() { });
			if (signatories == null) throw new IllegalArgumentException("organisation.authorizedSignatories must be a JSON array");
			validateAuthorisedSignatories(signatories);
			return signatories.stream().map(signatory -> new AuthorizedSignatoryRequest(
					null, null, signatory.name(), signatory.designation(), signatory.pan(),
					signatory.aadhaar(), signatory.mobile(), signatory.email(), signatory.authorityType(),
					signatory.signingAuthority(), signatory.scopeOfAuthority(), signatory.boardResolutionRef(),
					signatory.effectiveDate(), signatory.expiryDate())).toList();
		} catch (JsonProcessingException ex) {
			throw new IllegalArgumentException("organisation.authorizedSignatories must be a valid JSON array", ex);
		}
	}

	private void importBeneficialOwners(Customer customer, String json) {
		if (!has(json)) {
			return;
		}
		try {
			List<BeneficialOwnerRequest> owners = CSV_JSON_MAPPER.readValue(
					json, new TypeReference<List<BeneficialOwnerRequest>>() { });
			if (owners == null) {
				throw new IllegalArgumentException("organisation.beneficialOwners must be a JSON array");
			}
			BigDecimal totalShare = BigDecimal.ZERO;
			int order = 0;
			for (BeneficialOwnerRequest imported : owners) {
				if (imported == null || !has(imported.name())) {
					throw new IllegalArgumentException("Each beneficial owner requires a name");
				}
				if (imported.name().trim().length() > 200) {
					throw new IllegalArgumentException("Beneficial owner name must not exceed 200 characters");
				}
				String panOrId = trimToNull(imported.panOrId());
				if (panOrId != null && panOrId.length() > 50) {
					throw new IllegalArgumentException("Beneficial owner panOrId must not exceed 50 characters");
				}
				BigDecimal share = imported.sharePercentage();
				if (share != null && (share.signum() < 0 || share.compareTo(new BigDecimal("100.00")) > 0
						|| share.scale() > 2)) {
					throw new IllegalArgumentException("Beneficial owner sharePercentage must be between 0 and 100");
				}
				if (share != null) {
					totalShare = totalShare.add(share);
				}
				BeneficialOwnerRequest portable = new BeneficialOwnerRequest(imported.name(), imported.panOrId(),
						imported.sharePercentage(), imported.aadhaar(), imported.dob(), imported.gender(),
						imported.nationality(), imported.address(), imported.mobile(), imported.email(),
						imported.controlPercentage(), imported.natureOfControl(), imported.cersaiRegistrationNo(),
						null, imported.isPEP());
				CustomerBeneficialOwner owner = newBeneficialOwner(customer, portable, order++);
				requireFullAadhaarForNewPerson(owner.getAadhaarLast4(), owner.getAadhaar());
				customer.getBeneficialOwners().add(owner);
			}
			if (totalShare.compareTo(new BigDecimal("100.00")) > 0) {
				throw new IllegalArgumentException("Total beneficial-owner sharePercentage cannot exceed 100");
			}
		} catch (JsonProcessingException ex) {
			throw new IllegalArgumentException(
					"organisation.beneficialOwners must be a valid JSON array", ex);
		}
	}

	private void importKeyPersons(Customer customer, String json) {
		if (!"Organisation".equals(customer.getType())) return;
		if (!has(json)) throw new IllegalArgumentException("organisation.keyPersons is required");
		try {
			List<KeyPersonRequest> persons = CSV_JSON_MAPPER.readValue(
					json, new TypeReference<List<KeyPersonRequest>>() { });
			if (persons == null || persons.isEmpty()) {
				throw new IllegalArgumentException("at least one key person is required");
			}
			validateKeyPersons(persons);
			if (persons.stream().noneMatch(person -> person.ownershipPercentage() != null
					&& person.ownershipPercentage().compareTo(BigDecimal.ZERO) > 0)) {
				throw new IllegalArgumentException("at least one key person must have a positive ownership percentage");
			}
			int order = 0;
			for (KeyPersonRequest person : persons) {
				KeyPersonRequest portable = new KeyPersonRequest(null, null, person.name(), person.role(),
						person.designation(), person.pan(), person.aadhaar(), person.dob(), person.gender(),
						person.nationality(), person.address(), person.mobile(), person.email(), person.din(),
						person.ownershipPercentage(), person.dateOfAppointment());
				CustomerKeyPerson imported = newKeyPerson(customer, portable, order++);
				requireFullAadhaarForNewPerson(imported.getAadhaarLast4(), imported.getAadhaar());
				customer.getKeyPersons().add(imported);
			}
		} catch (JsonProcessingException ex) {
			throw new IllegalArgumentException("organisation.keyPersons must be a valid JSON array", ex);
		}
	}

	private List<CsvRecord> parseCsv(String content, char separator) {
		List<CsvRecord> records = new ArrayList<>();
		List<String> fields = new ArrayList<>();
		StringBuilder field = new StringBuilder();
		boolean inQuotes = false;
		boolean closedQuote = false;
		int currentLine = 1;
		int recordStartLine = 1;

		int start = !content.isEmpty() && content.charAt(0) == '\uFEFF' ? 1 : 0;
		for (int i = start; i < content.length(); i++) {
			char ch = content.charAt(i);
			if (inQuotes) {
				if (ch == '"') {
					if (i + 1 < content.length() && content.charAt(i + 1) == '"') {
						field.append('"');
						i++;
					} else {
						inQuotes = false;
						closedQuote = true;
					}
				} else if (ch == '\r' || ch == '\n') {
					field.append('\n');
					if (ch == '\r' && i + 1 < content.length() && content.charAt(i + 1) == '\n') {
						i++;
					}
					currentLine++;
				} else {
					field.append(ch);
				}
				continue;
			}

			if (closedQuote && ch != separator && ch != '\r' && ch != '\n' && ch != ' ' && ch != '\t') {
				throw new IllegalArgumentException("Malformed CSV near row " + recordStartLine);
			}
			if (ch == '"') {
				if (field.length() != 0) {
					throw new IllegalArgumentException("Malformed CSV near row " + recordStartLine);
				}
				inQuotes = true;
				closedQuote = false;
			} else if (ch == separator) {
				fields.add(field.toString());
				field.setLength(0);
				closedQuote = false;
			} else if (ch == '\r' || ch == '\n') {
				fields.add(field.toString());
				addCsvRecord(records, fields, recordStartLine);
				fields = new ArrayList<>();
				field.setLength(0);
				closedQuote = false;
				if (ch == '\r' && i + 1 < content.length() && content.charAt(i + 1) == '\n') {
					i++;
				}
				currentLine++;
				recordStartLine = currentLine;
			} else if (!closedQuote) {
				field.append(ch);
			}
		}

		if (inQuotes) {
			throw new IllegalArgumentException("Malformed CSV: unclosed quoted field near row " + recordStartLine);
		}
		if (field.length() > 0 || !fields.isEmpty()) {
			fields.add(field.toString());
			addCsvRecord(records, fields, recordStartLine);
		}
		return records;
	}

	private void addCsvRecord(List<CsvRecord> records, List<String> fields, int rowNumber) {
		if (fields.stream().anyMatch(value -> !value.isBlank())) {
			records.add(new CsvRecord(rowNumber, List.copyOf(fields)));
		}
	}

	private List<String> validateAndNormalizeHeaders(CsvRecord headerRecord) {
		List<String> headers = headerRecord.fields().stream()
				.map(value -> value.replace("\uFEFF", "").trim().toLowerCase(Locale.ROOT))
				.toList();
		if (headers.stream().anyMatch(String::isBlank)) {
			throw new IllegalArgumentException("CSV contains an empty header name");
		}
		if (new HashSet<>(headers).size() != headers.size()) {
			throw new IllegalArgumentException("CSV contains duplicate header names");
		}
		for (String required : List.of("pan", "mobile", "email")) {
			if (!headers.contains(required)) {
				throw new IllegalArgumentException("CSV is missing required header " + required);
			}
		}
		return headers;
	}

	private Map<String, String> toRow(List<String> headers, CsvRecord record) {
		if (record.fields().size() != headers.size()) {
			throw new IllegalArgumentException(
					"Expected " + headers.size() + " columns but found " + record.fields().size());
		}
		Map<String, String> row = new HashMap<>();
		for (int i = 0; i < headers.size(); i++) {
			row.put(headers.get(i), record.fields().get(i).trim());
		}
		return row;
	}

	private String validateBasicImportFields(Map<String, String> row) {
		String pan = v(row, "pan").toUpperCase(Locale.ROOT);
		if (pan.isBlank() || v(row, "mobile").isBlank() || v(row, "email").isBlank()) {
			throw new IllegalArgumentException("Missing required field (pan, mobile, or email)");
		}
		if (!pan.matches("[A-Z]{5}[0-9]{4}[A-Z]")) {
			throw new IllegalArgumentException("Invalid PAN format");
		}
		if (!v(row, "mobile").matches("[0-9]{10}")) {
			throw new IllegalArgumentException("Invalid mobile; expected exactly 10 digits");
		}
		if (v(row, "email").length() > 254
				|| !v(row, "email").matches("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$")) {
			throw new IllegalArgumentException("Invalid email format");
		}
		return pan;
	}

	private String v(Map<String, String> r, String k) {
		return r.getOrDefault(k.toLowerCase(Locale.ROOT), "").trim();
	}

	private String req(Map<String, String> r, String k) {
		String x = v(r, k);
		if (x.isBlank())
			throw new IllegalArgumentException("Missing required field " + k);
		return x;
	}

	private String d(Map<String, String> r, String k, String f) {
		String x = v(r, k);
		return x.isBlank() ? f : x;
	}

	private LocalDate parseCsvDate(String value, String fieldName) {
		try {
			return LocalDate.parse(value);
		} catch (DateTimeException ignored) {
		}
		try {
			return LocalDate.parse(value, java.time.format.DateTimeFormatter.ofPattern("d/M/uuuu"));
		} catch (DateTimeException ex) {
			throw new IllegalArgumentException(
					"Invalid date for " + fieldName + "; use YYYY-MM-DD or D/M/YYYY");
		}
	}

	private LocalDate optionalCsvDate(Map<String, String> row, String fieldName) {
		String value = v(row, fieldName);
		return value.isBlank() ? null : parseCsvDate(value, fieldName);
	}

	private BigDecimal csvAmount(Map<String, String> row, String fieldName) {
		String value = v(row, fieldName);
		if (value.isBlank()) {
			return BigDecimal.ZERO;
		}
		try {
			BigDecimal amount = new BigDecimal(value);
			if (amount.signum() < 0) {
				throw new IllegalArgumentException(fieldName + " cannot be negative");
			}
			if (amount.scale() > 2 || amount.precision() - amount.scale() > 17) {
				throw new IllegalArgumentException(fieldName + " must have at most 17 integer digits and 2 decimal places");
			}
			return amount;
		} catch (NumberFormatException ex) {
			throw new IllegalArgumentException("Invalid number for " + fieldName);
		}
	}

	private BigDecimal optionalCsvAmount(Map<String, String> row, String fieldName) {
		return optionalCsvAmount(row, fieldName, 2);
	}

	private BigDecimal requiredPositiveCsvAmount(Map<String, String> row, String fieldName) {
		BigDecimal amount = optionalCsvAmount(row, fieldName);
		requirePositiveAmount(amount, fieldName);
		return amount;
	}

	private void requirePositiveAmount(BigDecimal amount, String fieldName) {
		if (amount == null || amount.signum() <= 0) {
			throw new IllegalArgumentException(fieldName + " must be greater than 0");
		}
	}

	private BigDecimal optionalCsvAmount(Map<String, String> row, String fieldName, int maxFractionDigits) {
		String value = v(row, fieldName);
		if (value.isBlank()) {
			return null;
		}
		try {
			BigDecimal amount = new BigDecimal(value);
			if (amount.signum() < 0) {
				throw new IllegalArgumentException(fieldName + " cannot be negative");
			}
			if (amount.scale() > maxFractionDigits || amount.precision() - amount.scale() > 17) {
				throw new IllegalArgumentException(fieldName + " has too many digits");
			}
			return amount;
		} catch (NumberFormatException ex) {
			throw new IllegalArgumentException("Invalid number for " + fieldName);
		}
	}

	private BigDecimal optionalCsvDecimal(Map<String, String> row, String fieldName, int maxFractionDigits) {
		String value = v(row, fieldName);
		if (value.isBlank()) {
			return null;
		}
		try {
			BigDecimal decimal = new BigDecimal(value);
			if (decimal.scale() > maxFractionDigits) {
				throw new IllegalArgumentException(fieldName + " has too many decimal places");
			}
			return decimal;
		} catch (NumberFormatException ex) {
			throw new IllegalArgumentException("Invalid number for " + fieldName);
		}
	}

	private Integer optionalCsvInteger(Map<String, String> row, String fieldName, int min, int max) {
		String value = v(row, fieldName);
		if (value.isBlank()) {
			return null;
		}
		try {
			int parsed = Integer.parseInt(value);
			if (parsed < min || parsed > max) {
				throw new IllegalArgumentException(
						fieldName + " must be between " + min + " and " + max);
			}
			return parsed;
		} catch (NumberFormatException ex) {
			throw new IllegalArgumentException("Invalid whole number for " + fieldName);
		}
	}

	private Boolean optionalCsvBoolean(Map<String, String> row, String fieldName) {
		String value = v(row, fieldName);
		if (value.isBlank()) {
			return null;
		}
		if (!"true".equalsIgnoreCase(value) && !"false".equalsIgnoreCase(value)) {
			throw new IllegalArgumentException(fieldName + " must be true or false");
		}
		return Boolean.valueOf(value);
	}

	private LocalDateTime optionalCsvDateTime(Map<String, String> row, String fieldName) {
		String value = v(row, fieldName);
		if (value.isBlank()) {
			return null;
		}
		try {
			return LocalDateTime.parse(value);
		} catch (DateTimeException ignored) {
		}
		try {
			return OffsetDateTime.parse(value).toLocalDateTime();
		} catch (DateTimeException ex) {
			throw new IllegalArgumentException("Invalid date-time for " + fieldName + "; use ISO-8601 format");
		}
	}

	private String optionalCsvEnum(Map<String, String> row, String fieldName, Set<String> allowed) {
		String value = trimToNull(v(row, fieldName));
		if (value != null && !allowed.contains(value)) {
			throw new IllegalArgumentException(fieldName + " is invalid");
		}
		return value;
	}

	private String optionalCsvText(Map<String, String> row, String fieldName, int maxLength) {
		String value = trimToNull(v(row, fieldName));
		if (value != null && value.length() > maxLength) {
			throw new IllegalArgumentException(fieldName + " must not contain more than " + maxLength + " characters");
		}
		return value;
	}

	private String safeImportReason(RuntimeException ex) {
		String message = ex.getMessage();
		return message == null || message.isBlank() ? "Invalid customer data" : message;
	}

	private Customer customer(Map<String, String> r, String pan, String actor) {
		Customer c = new Customer();
		String type = d(r, "type", "Individual");
		if (!Set.of("Individual", "Organisation").contains(type)) {
			throw new IllegalArgumentException("type must be Individual or Organisation");
		}
		String firstName = optionalCsvText(r, "firstName", 100);
		String middleName = optionalCsvText(r, "middleName", 100);
		String lastName = optionalCsvText(r, "lastName", 100);
		String displayName;
		if ("Organisation".equals(type)) {
			displayName = req(r, "organisation.entityName");
		} else {
			if (!has(firstName)) {
				throw new IllegalArgumentException("firstName is required for an Individual customer");
			}
			displayName = joinName(firstName, middleName, lastName);
		}
		if (displayName.length() > 200) {
			throw new IllegalArgumentException("customer name must not contain more than 200 characters");
		}
		String status = d(r, "status", "Active");
		if (!Set.of("Active", "Inactive").contains(status)) {
			throw new IllegalArgumentException("status must be Active or Inactive");
		}
		String source = d(r, "source", "Branch");
		if (!Set.of("Consumer App", "Web Portal", "Branch", "Agent/DSA", "Employee").contains(source)) {
			throw new IllegalArgumentException("source is invalid");
		}

		LocalDate dob = parseCsvDate(req(r, "dob"), "dob");
		if (!dob.isBefore(LocalDate.now())) {
			throw new IllegalArgumentException("dob must be in the past");
		}
		if ("Individual".equals(type)) validateAdultDob(dob);
		String aadhaar = req(r, "aadhaar");
		if ("Individual".equals(type) && !aadhaar.matches("[0-9]{12}")) {
			throw new IllegalArgumentException("A 12-digit Aadhaar is required for an Individual customer");
		}
		if ("Organisation".equals(type) && !"N/A".equalsIgnoreCase(aadhaar)) {
			throw new IllegalArgumentException("aadhaar must be N/A for an Organisation customer");
		}

		String gender = optionalCsvEnum(r, "gender", Set.of("Male", "Female", "Other", "Prefer not to say"));
		String alternateMobile = optionalCsvText(r, "alternateMobile", 15);
		if (alternateMobile != null && !alternateMobile.matches("[0-9]{10}")) {
			throw new IllegalArgumentException("alternateMobile must contain exactly 10 digits");
		}
		String maritalStatus = optionalCsvEnum(r, "maritalStatus",
				Set.of("Single", "Married", "Divorced", "Widowed", "Separated", "Other"));
		Integer numberOfDependents = optionalCsvInteger(r, "numberOfDependents", 0, 99);
		String addressType = d(r, "address.type", "Permanent");
		if (!Set.of("Permanent", "Current", "Office").contains(addressType)) {
			throw new IllegalArgumentException("address type is invalid");
		}
		String pincode = v(r, "address.pincode");
		if (has(pincode) && !pincode.matches("[0-9]{6}")) {
			throw new IllegalArgumentException("pincode must contain exactly 6 digits");
		}
		String permanentPincode = v(r, "permanentAddress.pincode");
		if (has(permanentPincode) && !permanentPincode.matches("[0-9]{6}")) {
			throw new IllegalArgumentException("permanentAddress.pincode must contain exactly 6 digits");
		}
		String employmentType = d(r, "employment.type", "Organisation".equals(type) ? "Business" : "Salaried");
		if (!Set.of("Salaried", "Self-Employed", "Business", "Professional", "Pensioner", "Other")
				.contains(employmentType)) {
			throw new IllegalArgumentException("employment type is invalid");
		}
		LocalDate employmentStartDate = optionalCsvDate(r, "employment.startDate");
		if (employmentStartDate != null && employmentStartDate.isAfter(LocalDate.now())) {
			throw new IllegalArgumentException("employment.startDate cannot be in the future");
		}

		String occupationType = optionalCsvEnum(r, "occupationType", Set.of(
				"Salaried", "Salaried Employee", "Self-Employed", "Business Owner", "Professional",
				"Government Employee", "Farmer / Agriculturist", "Homemaker", "Retired",
				"Retired / Pensioner", "Student", "Other"));
		LocalDate selfEmployedStartDate = optionalCsvDate(r, "occupationDetails.selfEmployedStartDate");
		if (selfEmployedStartDate != null && selfEmployedStartDate.isAfter(LocalDate.now())) {
			throw new IllegalArgumentException("occupationDetails.selfEmployedStartDate cannot be in the future");
		}
		String practiceName = optionalCsvText(r, "occupationDetails.practiceName", 200);
		String natureOfWork = optionalCsvText(r, "occupationDetails.natureOfWork", 200);
		String profession = optionalCsvEnum(r, "occupationDetails.profession",
				Set.of("Doctor", "Lawyer", "Chartered Accountant", "Architect", "Consultant", "Engineer", "Other"));
		String practiceOrgName = optionalCsvText(r, "occupationDetails.practiceOrgName", 200);
		Integer yearsInProfession = optionalCsvInteger(r, "occupationDetails.yearsInProfession", 0, 100);
		String agricultureType = optionalCsvEnum(r, "occupationDetails.agricultureType",
				Set.of("Crop Farming", "Horticulture", "Dairy", "Poultry", "Fisheries", "Mixed Agriculture", "Other"));
		String landOwnershipType = optionalCsvEnum(r, "occupationDetails.landOwnershipType",
				Set.of("Owned", "Leased", "Family Owned", "Other"));
		BigDecimal landArea = optionalCsvAmount(r, "occupationDetails.landArea", 4);
		String landAreaUnit = optionalCsvEnum(r, "occupationDetails.landAreaUnit", Set.of("Acres", "Hectares"));
		Integer yearsInAgriculture = optionalCsvInteger(r, "occupationDetails.yearsInAgriculture", 0, 100);
		String institutionName = optionalCsvText(r, "occupationDetails.institutionName", 200);
		String courseProgram = optionalCsvText(r, "occupationDetails.courseProgram", 200);
		String expectedGraduationYear = optionalCsvText(r, "occupationDetails.expectedGraduationYear", 4);
		if (expectedGraduationYear != null && !expectedGraduationYear.matches("[0-9]{4}")) {
			throw new IllegalArgumentException("occupationDetails.expectedGraduationYear must contain 4 digits");
		}
		String previousOccupation = optionalCsvText(r, "occupationDetails.previousOccupation", 200);
		String previousEmployer = optionalCsvText(r, "occupationDetails.previousEmployer", 200);
		String pensionType = optionalCsvEnum(r, "occupationDetails.pensionType",
				Set.of("Government Pension", "Private Pension", "Family Pension", "Other"));
		String occupationDescription = optionalCsvText(r, "occupationDetails.occupationDescription", 500);
		if (occupationType != null) {
			validateOccupationDetails(occupationType, new OccupationDetailsRequest(
					practiceName, natureOfWork, selfEmployedStartDate, profession, practiceOrgName,
					yearsInProfession, agricultureType, landOwnershipType, landArea, landAreaUnit,
					yearsInAgriculture, institutionName, courseProgram, expectedGraduationYear,
					previousOccupation, previousEmployer, pensionType, occupationDescription));
		}

		String sourceOfIncome = optionalCsvEnum(r, "sourceOfIncome", Set.of(
				"Salary", "Business Income", "Rental Income", "Investment Income", "Pension", "Agriculture", "Other"));
		String operationType = optionalCsvEnum(r, "organisation.operationType",
				Set.of("Single", "Joint", "Either or Survivor", "Any One or Survivor", "All Jointly"));
		String constitution = optionalCsvEnum(r, "organisation.constitution", Set.of(
				"Proprietorship", "Partnership", "LLP", "Private Limited", "Public Limited",
				"Trust", "Society", "HUF", "Government", "Other"));
		String mcaRegistrationNo = optionalCsvText(r, "organisation.mcaRegistrationNo", 21);
		String gstin = optionalCsvText(r, "organisation.gstin", 15);
		if ("Organisation".equals(type) && gstin == null) {
			throw new IllegalArgumentException("organisation.gstin is required");
		}
		if (gstin != null) {
			gstin = gstin.toUpperCase(Locale.ROOT);
			if (!gstin.matches("[0-9]{2}[A-Z]{5}[0-9]{4}[A-Z][1-9A-Z]Z[0-9A-Z]")) {
				throw new IllegalArgumentException("organisation.gstin format is invalid");
			}
		}

		String accountIfscCode = optionalCsvText(r, "accountDetails.ifscCode", 11);
		if (accountIfscCode != null) {
			accountIfscCode = accountIfscCode.toUpperCase(Locale.ROOT);
			if (!accountIfscCode.matches("[A-Z]{4}0[A-Z0-9]{6}")) {
				throw new IllegalArgumentException("accountDetails.ifscCode format is invalid");
			}
		}
		String accountType = optionalCsvEnum(r, "accountDetails.accountType",
				Set.of("Savings", "Current", "Overdraft", "Cash Credit"));
		String holdingType = optionalCsvEnum(r, "accountDetails.holdingType", Set.of("Single", "Joint"));
		String nomineeRelationship = optionalCsvEnum(r, "nominee.relationship",
				Set.of("Spouse", "Father", "Mother", "Son", "Daughter", "Brother", "Sister", "Other"));
		String eSignStatus = optionalCsvEnum(r, "eSignStatus", Set.of("Not Started", "Signed"));

		Boolean locationVerified = optionalCsvBoolean(r, "locationVerification.verified");
		BigDecimal latitude = optionalCsvDecimal(r, "locationVerification.latitude", 7);
		BigDecimal longitude = optionalCsvDecimal(r, "locationVerification.longitude", 7);
		if (latitude != null && (latitude.compareTo(new BigDecimal("-90")) < 0
				|| latitude.compareTo(new BigDecimal("90")) > 0)) {
			throw new IllegalArgumentException("locationVerification.latitude must be between -90 and 90");
		}
		if (longitude != null && (longitude.compareTo(new BigDecimal("-180")) < 0
				|| longitude.compareTo(new BigDecimal("180")) > 0)) {
			throw new IllegalArgumentException("locationVerification.longitude must be between -180 and 180");
		}
		LocalDateTime locationCheckedAt = optionalCsvDateTime(r, "locationVerification.checkedAt");
		if (Boolean.TRUE.equals(locationVerified)
				&& (latitude == null || longitude == null || locationCheckedAt == null)) {
			throw new IllegalArgumentException(
					"locationVerification latitude, longitude and checkedAt are required when verified is true");
		}
		String importedKycStatus = d(r, "kycStatus", "Pending");
		if (!Set.of("Pending", "In Review", "Verified", "Rejected", "Expired").contains(importedKycStatus)) {
			throw new IllegalArgumentException("kycStatus is invalid");
		}

		c.setDisplayName(displayName);
		c.setFirstName(firstName);
		c.setMiddleName(middleName);
		c.setLastName(lastName);
		c.setPan(pan);
		c.setMobile(req(r, "mobile"));
		c.setEmail(req(r, "email").toLowerCase(Locale.ROOT));
		c.setAlternateMobile(alternateMobile);
		c.setMemberId("Individual".equals(type) ? optionalCsvText(r, "memberId", 100) : null);
		c.setMembershipNumber("Individual".equals(type) ? optionalCsvText(r, "membershipNumber", 100) : null);
		c.setMaritalStatus(maritalStatus);
		String fatherSpouseName = optionalCsvText(r, "fatherSpouseName", 200);
		c.setFatherOrSpouseName(fatherSpouseName != null ? fatherSpouseName
				: optionalCsvText(r, "fatherOrSpouseName", 200));
		c.setNationality(optionalCsvText(r, "nationality", 100));
		c.setResidentialStatus(optionalCsvText(r, "residentialStatus", 50));
		c.setNumberOfDependents(numberOfDependents);
		c.setType(type);
		c.setStatus(status);
		c.setStatusReason(optionalCsvText(r, "statusReason", 500));
		c.setSource(source);
		c.setConsumerAppCustomerId(trimToNull(v(r, "consumerAppCustomerId")));
		c.setRegisteredBranch(trimToNull(v(r, "registeredBranch")));
		c.setDob(dob);
		c.setGender(gender);
		c.setAadhaar(aadhaar);
		c.setAddressType(addressType);
		c.setAddressLine1(v(r, "address.line1"));
		c.setAddressLine2(trimToNull(v(r, "address.line2")));
		c.setCity(v(r, "address.city"));
		c.setDistrict(trimToNull(v(r, "address.district")));
		c.setState(v(r, "address.state"));
		c.setCountry(d(r, "address.country", "India"));
		c.setPincode(pincode);
		c.setPermanentAddressLine1(optionalCsvText(r, "permanentAddress.line1", 300));
		c.setPermanentAddressLine2(optionalCsvText(r, "permanentAddress.line2", 300));
		c.setPermanentCity(optionalCsvText(r, "permanentAddress.city", 100));
		c.setPermanentDistrict(optionalCsvText(r, "permanentAddress.district", 100));
		c.setPermanentState(optionalCsvText(r, "permanentAddress.state", 100));
		c.setPermanentCountry(optionalCsvText(r, "permanentAddress.country", 100));
		c.setPermanentPincode(trimToNull(permanentPincode));
		c.setEmploymentType(employmentType);
		String employerName = optionalCsvText(r, "employment.employerOrBusinessName", 200);
		c.setEmployerName(employerName == null && "Organisation".equals(type) ? displayName : employerName);
		c.setDesignation(optionalCsvText(r, "employment.designationOrBusinessType", 200));
		c.setEmploymentStartDate(employmentStartDate);
		c.setEmployeeId(optionalCsvText(r, "employment.employeeId", 100));
		c.setDepartment(optionalCsvText(r, "employment.department", 100));
		c.setExistingEmployerLoans(optionalCsvAmount(r, "employment.existingEmployerLoans"));
		String existingLoans = optionalCsvText(r, "employment.hasExistingLoans", 3);
		if (existingLoans != null && !existingLoans.equals("Yes") && !existingLoans.equals("No")) throw new IllegalArgumentException("employment.hasExistingLoans must be Yes or No");
		if ("Individual".equals(type) && "Yes".equals(existingLoans) && v(r, "financial.existingMonthlyObligations").isBlank())
			throw new IllegalArgumentException("financial.existingMonthlyObligations is required when existing loans are Yes");
		c.setHasExistingLoans(existingLoans);
		c.setMonthlyNetIncome(csvAmount(r, "financial.monthlyNetIncome"));
		c.setOtherMonthlyIncome(csvAmount(r, "financial.otherMonthlyIncome"));
		c.setExistingMonthlyObligations("No".equalsIgnoreCase(existingLoans) ? BigDecimal.ZERO : csvAmount(r, "financial.existingMonthlyObligations"));
		c.setOccupationType(occupationType);
		c.setPracticeName(practiceName);
		c.setNatureOfWork(natureOfWork);
		c.setSelfEmployedStartDate(selfEmployedStartDate);
		c.setProfession(profession);
		c.setPracticeOrgName(practiceOrgName);
		c.setYearsInProfession(yearsInProfession);
		c.setAgricultureType(agricultureType);
		c.setLandOwnershipType(landOwnershipType);
		c.setLandArea(landArea);
		c.setLandAreaUnit(landAreaUnit);
		c.setYearsInAgriculture(yearsInAgriculture);
		c.setInstitutionName(institutionName);
		c.setCourseProgram(courseProgram);
		c.setExpectedGraduationYear(expectedGraduationYear);
		c.setPreviousOccupation(previousOccupation);
		c.setPreviousEmployer(previousEmployer);
		c.setPensionType(pensionType);
		c.setOccupationDescription(occupationDescription);
		c.setSourceOfIncome(sourceOfIncome);
		c.setAnnualIncome(optionalCsvAmount(r, "annualIncome"));
		c.setOrganisationOperationType(operationType);
		c.setOrganisationConstitution(constitution);
		c.setMcaRegistrationNumber(mcaRegistrationNo);
		c.setIndustryType(optionalCsvText(r, "organisation.industryType", 100));
		c.setAnnualTurnover(optionalCsvAmount(r, "organisation.annualTurnover"));
		c.setGstin(gstin);
		c.setOrganisationTradeName(optionalCsvText(r, "organisation.tradeName", 200));
		c.setOrganisationCountryOfIncorporation(optionalCsvText(r, "organisation.countryOfIncorporation", 100));
		c.setOrganisationStateOfRegistration(optionalCsvText(r, "organisation.stateOfRegistration", 100));
		c.setOrganisationYearsInBusiness(optionalCsvInteger(r, "organisation.yearsInBusiness", 0, Integer.MAX_VALUE));
		c.setOrganisationNumberOfEmployees(optionalCsvInteger(r, "organisation.numberOfEmployees", 0, Integer.MAX_VALUE));
		c.setOrganisationCin(optionalCsvText(r, "organisation.cin", 21));
		c.setOrganisationLlpin(optionalCsvText(r, "organisation.llpin", 20));
		c.setOrganisationTanNumber(optionalCsvText(r, "organisation.tanNumber", 10));
		c.setOrganisationUdyamRegistrationNo(optionalCsvText(r, "organisation.udyamRegistrationNo", 30));
		c.setOrganisationSubIndustry(optionalCsvText(r, "organisation.subIndustry", 100));
		c.setOrganisationProductsServices(optionalCsvText(r, "organisation.productsServices", 500));
		c.setOrganisationOperatingLocations(optionalCsvText(r, "organisation.operatingLocations", 500));
		c.setOrganisationBusinessDescription(optionalCsvText(r, "organisation.businessDescription", 2000));
		c.setOrganisationAnnualRevenue("Organisation".equals(type)
				? requiredPositiveCsvAmount(r, "organisation.annualRevenue")
				: optionalCsvAmount(r, "organisation.annualRevenue"));
		c.setOrganisationAnnualProfit("Organisation".equals(type)
				? requiredPositiveCsvAmount(r, "organisation.annualProfit")
				: optionalCsvAmount(r, "organisation.annualProfit"));
		c.setOrganisationNetWorth("Organisation".equals(type)
				? requiredPositiveCsvAmount(r, "organisation.netWorth")
				: optionalCsvAmount(r, "organisation.netWorth"));
		c.setOrganisationExistingDebt(optionalCsvAmount(r, "organisation.existingDebt"));
		c.setOrganisationPrimaryContactName(optionalCsvText(r, "organisation.primaryContactName", 200));
		String primaryContactDesignation = optionalCsvText(r, "organisation.primaryContactDesignation", 100);
		if ("Organisation".equals(type) && primaryContactDesignation == null) {
			throw new IllegalArgumentException("organisation.primaryContactDesignation is required");
		}
		c.setOrganisationPrimaryContactDesignation(primaryContactDesignation);
		c.setOrganisationAuthorisedSignatory(optionalCsvEnum(r, "organisation.authorisedSignatory", Set.of("Yes", "No")));
		importKeyPersons(c, v(r, "organisation.keyPersons"));
		c.setAccountBranchName(optionalCsvText(r, "accountDetails.branchName", 100));
		c.setAccountBranchId(optionalCsvText(r, "accountDetails.branchId", 50));
		c.setAccountIfscCode(accountIfscCode);
		c.setAccountType(accountType);
		c.setAccountHoldingType(holdingType);
		c.setNomineeName(optionalCsvText(r, "nominee.name", 200));
		c.setNomineeRelationship(nomineeRelationship);
		c.setESignStatus(eSignStatus);
		c.setLocationVerified(Boolean.TRUE.equals(locationVerified));
		c.setLocationLatitude(latitude);
		c.setLocationLongitude(longitude);
		c.setLocationCheckedAt(locationCheckedAt);
		c.setLocationNote(optionalCsvText(r, "locationVerification.note", 1000));
		c.setKycStatus("Organisation".equals(type) ? "Pending" : importedKycStatus);
		c.setKycVerificationDate("Organisation".equals(type) ? null
				: optionalCsvDate(r, "kycDetails.verificationDate"));
		c.setKycVerificationSource("Organisation".equals(type) ? null
				: optionalCsvText(r, "kycDetails.verificationSource", 100));
		c.setKycReferenceNumber("Organisation".equals(type) ? null
				: optionalCsvText(r, "kycDetails.referenceNumber", 100));
		c.setKycRemarks("Organisation".equals(type) ? "Imported via CSV; KYC evidence must be verified."
				: r.containsKey("kycdetails.remarks")
						? optionalCsvText(r, "kycDetails.remarks", 1000)
						: "Imported via CSV.");
		c.setCreatedAt(LocalDateTime.now());
		c.setCreatedBy(actor);
		addActivityInternal(c, "Customer imported via CSV", actor);
		return c;
	}

	private record CsvRecord(int rowNumber, List<String> fields) {
	}

	private Customer find(String id) {
		return customerRepository.findById(id).orElseThrow(() -> new CustomerNotFoundException(id));
	}

	private long nextSequence() {
		return customerRepository.nextCustomerNumber();
	}

	private static boolean has(String x) {
		return x != null && !x.isBlank();
	}

	private static String trimToNull(String value) {
		return has(value) ? value.trim() : null;
	}

	private static String upperOrNull(String value) {
		String normalized = trimToNull(value);
		return normalized == null ? null : normalized.toUpperCase(Locale.ROOT);
	}

	private static String lowerOrNull(String value) {
		String normalized = trimToNull(value);
		return normalized == null ? null : normalized.toLowerCase(Locale.ROOT);
	}

	private static String joinName(String firstName, String middleName, String lastName) {
		return java.util.stream.Stream.of(firstName, middleName, lastName)
				.filter(CustomerServiceImpl::has)
				.map(String::trim)
				.collect(java.util.stream.Collectors.joining(" "));
	}

	private static String resolveDisplayName(CustomerCreateRequest request) {
		if ("Organisation".equals(request.type())) {
			return request.organisation().entityName().trim();
		}
		return joinName(request.firstName(), request.middleName(), request.lastName());
	}

	private static void refreshDisplayName(Customer customer) {
		if ("Individual".equals(customer.getType())) {
			customer.setDisplayName(joinName(
					customer.getFirstName(),
					customer.getMiddleName(),
					customer.getLastName()
			));
		}
	}

	// STEP 3: Enforces rules that depend on customer type or source.
	private void validateCreateRequest(CustomerCreateRequest r) {
		if (r.currentAddress() == null && r.address() == null) {
			throw new IllegalArgumentException("currentAddress is required");
		}

		if ("Consumer App".equals(r.source()) && !has(r.consumerAppCustomerId())) {
			throw new IllegalArgumentException("consumerAppCustomerId is required when source is Consumer App");
		}

		if ("Individual".equals(r.type())) {
			validateAdultDob(r.dob());
			if (!has(r.firstName())) {
				throw new IllegalArgumentException("firstName is required for an Individual customer");
			}
			if ("N/A".equalsIgnoreCase(r.aadhaar())) {
				throw new IllegalArgumentException("A 12-digit Aadhaar is required for an Individual customer");
			}
			if (!has(r.occupationType())) {
				throw new IllegalArgumentException("occupationType is required for an Individual customer");
			}
			validateOccupationDetails(r.occupationType(), r.occupationDetails());
			if (!has(r.sourceOfIncome())) {
				throw new IllegalArgumentException("sourceOfIncome is required for an Individual customer");
			}
			if (r.annualIncome() == null) {
				throw new IllegalArgumentException("annualIncome is required for an Individual customer");
			}
			if (r.nominee() == null) {
				throw new IllegalArgumentException("nominee is required for an Individual customer");
			}
		}

		if ("Organisation".equals(r.type())) {
			if (!"N/A".equalsIgnoreCase(r.aadhaar())) {
				throw new IllegalArgumentException("aadhaar must be N/A for an Organisation customer");
			}
			if (r.organisation() == null) {
				throw new IllegalArgumentException("organisation details are required for an Organisation customer");
			}
			if (!has(r.organisation().gstin())
					|| !r.organisation().gstin().matches("[0-9]{2}[A-Z]{5}[0-9]{4}[A-Z][1-9A-Z]Z[0-9A-Z]")) {
				throw new IllegalArgumentException("a valid organisation GSTIN is required");
			}
			if (!has(r.organisation().primaryContactDesignation())) {
				throw new IllegalArgumentException("organisation primary contact designation is required");
			}
			requirePositiveAmount(r.organisation().annualRevenue(), "organisation.annualRevenue");
			requirePositiveAmount(r.organisation().annualProfit(), "organisation.annualProfit");
			requirePositiveAmount(r.organisation().netWorth(), "organisation.netWorth");
			BigDecimal totalShare = (r.organisation().beneficialOwners() == null
					? List.<BeneficialOwnerRequest>of() : r.organisation().beneficialOwners()).stream()
					.map(BeneficialOwnerRequest::sharePercentage)
					.filter(Objects::nonNull)
					.reduce(BigDecimal.ZERO, BigDecimal::add);
			if (totalShare.compareTo(new BigDecimal("100.00")) > 0) {
				throw new IllegalArgumentException("total beneficial-owner sharePercentage cannot exceed 100");
			}
			if (r.organisation().keyPersons() == null || r.organisation().keyPersons().isEmpty()) {
				throw new IllegalArgumentException("at least one key person is required");
			}
			validateKeyPersons(r.organisation().keyPersons());
			if (r.organisation().keyPersons().stream().noneMatch(person ->
					person.ownershipPercentage() != null
							&& person.ownershipPercentage().compareTo(BigDecimal.ZERO) > 0)) {
				throw new IllegalArgumentException("at least one key person must have a positive ownership percentage");
			}
			validateAuthorisedSignatories(r.organisation().authorizedSignatories());
		}

		CustomerCreateRequest.LocationVerificationRequest location = r.locationVerification();
		if (Boolean.TRUE.equals(location.verified())
				&& (location.latitude() == null || location.longitude() == null || location.checkedAt() == null)) {
			throw new IllegalArgumentException(
					"latitude, longitude and checkedAt are required when location is verified"
			);
		}
	}

	private void validateAdultDob(LocalDate dob) {
		if (dob == null || dob.isAfter(LocalDate.now().minusYears(18)))
			throw new IllegalArgumentException("Customer must be at least 18 years old");
	}

	private String resolveRegisteredBranch(CustomerCreateRequest request) {
		String registeredBranch = trimToNull(request.registeredBranch());
		if (!"Branch".equals(request.source()) || registeredBranch != null) {
			return registeredBranch;
		}
		String branchId = request.accountDetails() == null
				? null : trimToNull(request.accountDetails().branchId());
		if (branchId != null && branchRepository != null) {
			Branch branch = branchRepository.findByBranchIdIgnoreCase(branchId).orElse(null);
			if (branch != null && "Head Office".equalsIgnoreCase(branch.getType())) {
				return "Head Office";
			}
		}
		throw new IllegalArgumentException("registeredBranch is required when source is Branch");
	}

	// STEP 4: Validates the final state produced by a partial PATCH request.
	private void validatePatchRequest(Customer c, CustomerUpdateRequest r) {
		String targetType = has(r.type()) ? r.type().trim() : c.getType();
		if ("Individual".equals(targetType)) {
			if (r.annualIncome() != null && r.annualIncome().signum() <= 0)
				throw new IllegalArgumentException("Annual income must be greater than zero.");
			if (r.financial() != null && r.financial().monthlyNetIncome() != null && r.financial().monthlyNetIncome().signum() <= 0)
				throw new IllegalArgumentException("Monthly net income must be greater than zero.");
		}
		boolean typeChanged = !Objects.equals(c.getType(), targetType);
		if ("Individual".equals(targetType) && (r.dob() != null || typeChanged))
			validateAdultDob(r.dob() == null ? c.getDob() : r.dob());
		if ("Individual".equals(targetType)
				&& (typeChanged || r.firstName() != null || r.middleName() != null || r.lastName() != null)) {
			String targetFirstName = r.firstName() != null ? trimToNull(r.firstName()) : c.getFirstName();
			if (!has(targetFirstName)) {
				throw new IllegalArgumentException("firstName is required for an Individual customer");
			}
		}

		if (r.organisation() != null && !"Organisation".equals(targetType)) {
			throw new IllegalArgumentException("organisation details can only be updated for an Organisation customer");
		}
		if ((r.occupationType() != null || r.occupationDetails() != null || r.sourceOfIncome() != null
				|| r.annualIncome() != null || r.nominee() != null)
				&& !"Individual".equals(targetType)) {
			throw new IllegalArgumentException("individual details can only be updated for an Individual customer");
		}

		if (r.aadhaar() != null || typeChanged) {
			String targetAadhaar = r.aadhaar() != null ? r.aadhaar().trim() : c.getAadhaar();
			if ("Individual".equals(targetType)
					&& (targetAadhaar == null || !targetAadhaar.matches("[0-9]{12}"))) {
				throw new IllegalArgumentException("A 12-digit Aadhaar is required for an Individual customer");
			}
			if ("Organisation".equals(targetType) && !"N/A".equalsIgnoreCase(targetAadhaar)) {
				throw new IllegalArgumentException("aadhaar must be N/A for an Organisation customer");
			}
		}

		if (typeChanged && "Organisation".equals(targetType)) {
			if (r.organisation() == null
					|| !has(r.organisation().entityName())
					|| !has(r.organisation().operationType())
					|| !has(r.organisation().constitution())
					|| !has(r.organisation().mcaRegistrationNo())
					|| !has(r.organisation().industryType())
					|| r.organisation().annualTurnover() == null
					|| r.organisation().annualRevenue() == null
					|| r.organisation().annualProfit() == null
					|| r.organisation().netWorth() == null
					|| !has(r.organisation().gstin())
					|| !has(r.organisation().primaryContactDesignation())
					|| r.organisation().keyPersons() == null
					|| r.organisation().keyPersons().isEmpty()) {
				throw new IllegalArgumentException(
						"complete organisation details and at least one key person are required when changing type to Organisation"
				);
			}
			requirePositiveAmount(r.organisation().annualRevenue(), "organisation.annualRevenue");
			requirePositiveAmount(r.organisation().annualProfit(), "organisation.annualProfit");
			requirePositiveAmount(r.organisation().netWorth(), "organisation.netWorth");
		}
		if (typeChanged && "Individual".equals(targetType)) {
			String targetOccupation = r.occupationType() != null ? r.occupationType() : c.getOccupationType();
			String targetIncomeSource = r.sourceOfIncome() != null ? r.sourceOfIncome() : c.getSourceOfIncome();
			BigDecimal targetAnnualIncome = r.annualIncome() != null ? r.annualIncome() : c.getAnnualIncome();
			String targetNomineeName = r.nominee() != null && r.nominee().name() != null
					? r.nominee().name()
					: c.getNomineeName();
			String targetNomineeRelationship = r.nominee() != null && r.nominee().relationship() != null
					? r.nominee().relationship()
					: c.getNomineeRelationship();
			if (!has(targetOccupation) || !has(targetIncomeSource)
					|| targetAnnualIncome == null || !has(targetNomineeName)
					|| !has(targetNomineeRelationship)) {
				throw new IllegalArgumentException(
						"occupationType, sourceOfIncome, annualIncome and nominee are required when changing type to Individual"
				);
			}
		}

		if ("Individual".equals(targetType)) {
			validatePatchOccupationDetails(c, r);
		}

		if (r.organisation() != null) {
			OrganisationUpdateRequest organisation = r.organisation();
			if (organisation.annualRevenue() != null)
				requirePositiveAmount(organisation.annualRevenue(), "organisation.annualRevenue");
			if (organisation.annualProfit() != null)
				requirePositiveAmount(organisation.annualProfit(), "organisation.annualProfit");
			if (organisation.netWorth() != null)
				requirePositiveAmount(organisation.netWorth(), "organisation.netWorth");
			validateKeyPersons(organisation.keyPersons());
			validateAuthorisedSignatories(organisation.authorizedSignatories());
			if (organisation.beneficialOwners() != null) {
				BigDecimal totalShare = organisation.beneficialOwners().stream()
						.map(BeneficialOwnerUpdateRequest::sharePercentage)
						.filter(Objects::nonNull)
						.reduce(BigDecimal.ZERO, BigDecimal::add);
				if (totalShare.compareTo(new BigDecimal("100.00")) > 0) {
					throw new IllegalArgumentException("total beneficial-owner sharePercentage cannot exceed 100");
				}
			}
		}

		if (r.source() != null || r.consumerAppCustomerId() != null || r.registeredBranch() != null) {
			String targetSource = has(r.source()) ? r.source().trim() : c.getSource();
			String targetConsumerId = r.consumerAppCustomerId() != null
					? trimToNull(r.consumerAppCustomerId())
					: c.getConsumerAppCustomerId();
			String targetBranch = r.registeredBranch() != null
					? trimToNull(r.registeredBranch())
					: c.getRegisteredBranch();
			if ("Consumer App".equals(targetSource) && !has(targetConsumerId)) {
				throw new IllegalArgumentException("consumerAppCustomerId is required when source is Consumer App");
			}
			if ("Branch".equals(targetSource) && !has(targetBranch)) {
				throw new IllegalArgumentException("registeredBranch is required when source is Branch");
			}
		}

		if (r.locationVerification() != null) {
			LocationVerificationUpdateRequest location = r.locationVerification();
			boolean targetVerified = location.verified() != null
					? location.verified()
					: Boolean.TRUE.equals(c.getLocationVerified());
			BigDecimal targetLatitude = location.latitude() != null
					? location.latitude()
					: c.getLocationLatitude();
			BigDecimal targetLongitude = location.longitude() != null
					? location.longitude()
					: c.getLocationLongitude();
			LocalDateTime targetCheckedAt = location.checkedAt() != null
					? location.checkedAt().toLocalDateTime()
					: c.getLocationCheckedAt();
			if (targetVerified
					&& (targetLatitude == null || targetLongitude == null || targetCheckedAt == null)) {
				throw new IllegalArgumentException(
						"latitude, longitude and checkedAt are required when location is verified"
				);
			}
		}
	}

	// Enforces the occupation-specific fields required for each occupationType.
	private void validateOccupationDetails(String occupationType, OccupationDetailsRequest d) {
		switch (occupationType) {
			case "Self-Employed" -> {
				if (d == null || !has(d.practiceName()) || !has(d.natureOfWork())) {
					throw new IllegalArgumentException(
							"occupationDetails.practiceName and occupationDetails.natureOfWork are required when occupationType is Self-Employed"
					);
				}
			}
			case "Professional" -> {
				if (d == null || !has(d.profession())) {
					throw new IllegalArgumentException(
							"occupationDetails.profession is required when occupationType is Professional"
					);
				}
			}
			case "Farmer / Agriculturist" -> {
				if (d == null || !has(d.agricultureType()) || !has(d.landOwnershipType())
						|| d.landArea() == null || !has(d.landAreaUnit())) {
					throw new IllegalArgumentException(
							"occupationDetails.agricultureType, landOwnershipType, landArea and landAreaUnit are required when occupationType is Farmer / Agriculturist"
					);
				}
			}
			case "Student" -> {
				if (d == null || !has(d.institutionName()) || !has(d.courseProgram())) {
					throw new IllegalArgumentException(
							"occupationDetails.institutionName and occupationDetails.courseProgram are required when occupationType is Student"
					);
				}
			}
			case "Retired", "Retired / Pensioner" -> {
				if (d == null || !has(d.previousOccupation())) {
					throw new IllegalArgumentException(
							"occupationDetails.previousOccupation is required when occupationType is Retired / Pensioner"
					);
				}
			}
			case "Other" -> {
				if (d == null || !has(d.occupationDescription())) {
					throw new IllegalArgumentException(
							"occupationDetails.occupationDescription is required when occupationType is Other"
					);
				}
			}
			default -> {
				// Salaried, Salaried Employee, Business Owner, Government Employee and
				// Homemaker have no occupationDetails requirements.
			}
		}
	}

	// Resolves the effective value of one occupationDetails field for a PATCH: the
	// patched value if supplied, otherwise the existing value unless the occupation
	// type is changing (in which case stale values from the previous type do not carry over).
	private static <T> T resolvePatchValue(T patchValue, boolean occupationTypeChanging, T existingValue) {
		if (patchValue != null) return patchValue;
		return occupationTypeChanging ? null : existingValue;
	}

	// Validates occupationDetails on a PATCH using the effective (patched-or-existing) values,
	// only when the caller is actually touching occupation information this request.
	private void validatePatchOccupationDetails(Customer c, CustomerUpdateRequest r) {
		if (r.occupationType() == null && r.occupationDetails() == null) {
			return;
		}
		String targetType = r.occupationType() != null ? r.occupationType() : c.getOccupationType();
		if (!has(targetType)) {
			return;
		}
		boolean occupationTypeChanging = r.occupationType() != null
				&& !Objects.equals(c.getOccupationType(), r.occupationType());
		OccupationDetailsRequest patch = r.occupationDetails();

		OccupationDetailsRequest effective = new OccupationDetailsRequest(
				resolvePatchValue(patch == null ? null : patch.practiceName(), occupationTypeChanging, c.getPracticeName()),
				resolvePatchValue(patch == null ? null : patch.natureOfWork(), occupationTypeChanging, c.getNatureOfWork()),
				resolvePatchValue(patch == null ? null : patch.selfEmployedStartDate(), occupationTypeChanging, c.getSelfEmployedStartDate()),
				resolvePatchValue(patch == null ? null : patch.profession(), occupationTypeChanging, c.getProfession()),
				resolvePatchValue(patch == null ? null : patch.practiceOrgName(), occupationTypeChanging, c.getPracticeOrgName()),
				resolvePatchValue(patch == null ? null : patch.yearsInProfession(), occupationTypeChanging, c.getYearsInProfession()),
				resolvePatchValue(patch == null ? null : patch.agricultureType(), occupationTypeChanging, c.getAgricultureType()),
				resolvePatchValue(patch == null ? null : patch.landOwnershipType(), occupationTypeChanging, c.getLandOwnershipType()),
				resolvePatchValue(patch == null ? null : patch.landArea(), occupationTypeChanging, c.getLandArea()),
				resolvePatchValue(patch == null ? null : patch.landAreaUnit(), occupationTypeChanging, c.getLandAreaUnit()),
				resolvePatchValue(patch == null ? null : patch.yearsInAgriculture(), occupationTypeChanging, c.getYearsInAgriculture()),
				resolvePatchValue(patch == null ? null : patch.institutionName(), occupationTypeChanging, c.getInstitutionName()),
				resolvePatchValue(patch == null ? null : patch.courseProgram(), occupationTypeChanging, c.getCourseProgram()),
				resolvePatchValue(patch == null ? null : patch.expectedGraduationYear(), occupationTypeChanging, c.getExpectedGraduationYear()),
				resolvePatchValue(patch == null ? null : patch.previousOccupation(), occupationTypeChanging, c.getPreviousOccupation()),
				resolvePatchValue(patch == null ? null : patch.previousEmployer(), occupationTypeChanging, c.getPreviousEmployer()),
				resolvePatchValue(patch == null ? null : patch.pensionType(), occupationTypeChanging, c.getPensionType()),
				resolvePatchValue(patch == null ? null : patch.occupationDescription(), occupationTypeChanging, c.getOccupationDescription())
		);
		validateOccupationDetails(targetType, effective);
	}

	// Sets all occupation-detail columns from a full create-time payload; d may be
	// null for occupation types (Salaried, Homemaker, ...) that have no such details.
	private void setOccupationDetails(Customer c, OccupationDetailsRequest d) {
		c.setPracticeName(d == null ? null : trimToNull(d.practiceName()));
		c.setNatureOfWork(d == null ? null : trimToNull(d.natureOfWork()));
		c.setSelfEmployedStartDate(d == null ? null : d.selfEmployedStartDate());
		c.setProfession(d == null ? null : d.profession());
		c.setPracticeOrgName(d == null ? null : trimToNull(d.practiceOrgName()));
		c.setYearsInProfession(d == null ? null : d.yearsInProfession());
		c.setAgricultureType(d == null ? null : d.agricultureType());
		c.setLandOwnershipType(d == null ? null : d.landOwnershipType());
		c.setLandArea(d == null ? null : d.landArea());
		c.setLandAreaUnit(d == null ? null : d.landAreaUnit());
		c.setYearsInAgriculture(d == null ? null : d.yearsInAgriculture());
		c.setInstitutionName(d == null ? null : trimToNull(d.institutionName()));
		c.setCourseProgram(d == null ? null : trimToNull(d.courseProgram()));
		c.setExpectedGraduationYear(d == null ? null : d.expectedGraduationYear());
		c.setPreviousOccupation(d == null ? null : trimToNull(d.previousOccupation()));
		c.setPreviousEmployer(d == null ? null : trimToNull(d.previousEmployer()));
		c.setPensionType(d == null ? null : d.pensionType());
		c.setOccupationDescription(d == null ? null : trimToNull(d.occupationDescription()));
	}

	// Applies only the non-null fields from a PATCH occupationDetails payload,
	// mirroring the partial-update style used for employment/address patches.
	private void patchOccupationDetails(Customer c, OccupationDetailsRequest d) {
		if (d.practiceName() != null) c.setPracticeName(trimToNull(d.practiceName()));
		if (d.natureOfWork() != null) c.setNatureOfWork(trimToNull(d.natureOfWork()));
		if (d.selfEmployedStartDate() != null) c.setSelfEmployedStartDate(d.selfEmployedStartDate());
		if (d.profession() != null) c.setProfession(d.profession());
		if (d.practiceOrgName() != null) c.setPracticeOrgName(trimToNull(d.practiceOrgName()));
		if (d.yearsInProfession() != null) c.setYearsInProfession(d.yearsInProfession());
		if (d.agricultureType() != null) c.setAgricultureType(d.agricultureType());
		if (d.landOwnershipType() != null) c.setLandOwnershipType(d.landOwnershipType());
		if (d.landArea() != null) c.setLandArea(d.landArea());
		if (d.landAreaUnit() != null) c.setLandAreaUnit(d.landAreaUnit());
		if (d.yearsInAgriculture() != null) c.setYearsInAgriculture(d.yearsInAgriculture());
		if (d.institutionName() != null) c.setInstitutionName(trimToNull(d.institutionName()));
		if (d.courseProgram() != null) c.setCourseProgram(trimToNull(d.courseProgram()));
		if (d.expectedGraduationYear() != null) c.setExpectedGraduationYear(d.expectedGraduationYear());
		if (d.previousOccupation() != null) c.setPreviousOccupation(trimToNull(d.previousOccupation()));
		if (d.previousEmployer() != null) c.setPreviousEmployer(trimToNull(d.previousEmployer()));
		if (d.pensionType() != null) c.setPensionType(d.pensionType());
		if (d.occupationDescription() != null) c.setOccupationDescription(trimToNull(d.occupationDescription()));
	}

	private void clearOccupationDetails(Customer c) {
		c.setPracticeName(null);
		c.setNatureOfWork(null);
		c.setSelfEmployedStartDate(null);
		c.setProfession(null);
		c.setPracticeOrgName(null);
		c.setYearsInProfession(null);
		c.setAgricultureType(null);
		c.setLandOwnershipType(null);
		c.setLandArea(null);
		c.setLandAreaUnit(null);
		c.setYearsInAgriculture(null);
		c.setInstitutionName(null);
		c.setCourseProgram(null);
		c.setExpectedGraduationYear(null);
		c.setPreviousOccupation(null);
		c.setPreviousEmployer(null);
		c.setPensionType(null);
		c.setOccupationDescription(null);
	}

	private void copyCreateFields(Customer c, CustomerCreateRequest r) {
		// Prefer the new currentAddress field, but continue accepting the legacy
		// address field so existing API clients are not broken.
		CustomerCreateRequest.AddressRequest currentAddress =
				r.currentAddress() != null ? r.currentAddress() : r.address();
		setAddress(c, currentAddress);
		setPermanentAddress(c, r.permanentAddress());
		setEmployment(c, r.employment());
		c.setMonthlyNetIncome(r.financial().monthlyNetIncome());
		c.setOtherMonthlyIncome(r.financial().otherMonthlyIncome());
		c.setExistingMonthlyObligations(
				("Individual".equalsIgnoreCase(r.type()) && "No".equalsIgnoreCase(c.getHasExistingLoans())) || r.financial().existingMonthlyObligations() == null
						? BigDecimal.ZERO
						: r.financial().existingMonthlyObligations());

		// STEP 3: Individual-specific fields.
		if ("Individual".equals(r.type())) {
			c.setOccupationType(r.occupationType());
			setOccupationDetails(c, r.occupationDetails());
			c.setSourceOfIncome(r.sourceOfIncome());
			c.setAnnualIncome(r.annualIncome());
			c.setNomineeName(r.nominee().name().trim());
			c.setNomineeRelationship(r.nominee().relationship());
		}

		// STEP 3: Organisation-specific fields and beneficial-owner rows.
		if ("Organisation".equals(r.type())) {
			CustomerCreateRequest.OrganisationRequest organisation = r.organisation();
			c.setOrganisationOperationType(organisation.operationType());
			c.setOrganisationConstitution(organisation.constitution());
			c.setMcaRegistrationNumber(organisation.mcaRegistrationNo().trim());
			c.setIndustryType(organisation.industryType().trim());
			c.setAnnualTurnover(organisation.annualTurnover());
			c.setGstin(trimToNull(organisation.gstin()));
			c.setOrganisationTradeName(trimToNull(organisation.tradeName()));
			c.setOrganisationCountryOfIncorporation(trimToNull(organisation.countryOfIncorporation()));
			c.setOrganisationStateOfRegistration(trimToNull(organisation.stateOfRegistration()));
			c.setOrganisationYearsInBusiness(organisation.yearsInBusiness());
			c.setOrganisationNumberOfEmployees(organisation.numberOfEmployees());
			c.setOrganisationCin(trimToNull(organisation.cin()));
			c.setOrganisationLlpin(trimToNull(organisation.llpin()));
			c.setOrganisationTanNumber(trimToNull(organisation.tanNumber()));
			c.setOrganisationUdyamRegistrationNo(trimToNull(organisation.udyamRegistrationNo()));
			c.setOrganisationSubIndustry(trimToNull(organisation.subIndustry()));
			c.setOrganisationProductsServices(trimToNull(organisation.productsServices()));
			c.setOrganisationOperatingLocations(trimToNull(organisation.operatingLocations()));
			c.setOrganisationBusinessDescription(trimToNull(organisation.businessDescription()));
			c.setOrganisationAnnualRevenue(organisation.annualRevenue());
			c.setOrganisationAnnualProfit(organisation.annualProfit());
			c.setOrganisationNetWorth(organisation.netWorth());
			c.setOrganisationExistingDebt(organisation.existingDebt());
			c.setOrganisationPrimaryContactName(trimToNull(organisation.primaryContactName()));
			c.setOrganisationPrimaryContactDesignation(trimToNull(organisation.primaryContactDesignation()));
			c.setOrganisationAuthorisedSignatory(authorisedSignatoryAnswer(
					organisation.authorisedSignatory(), organisation.authorizedSignatories()));

			int ownerOrder = 0;
			for (BeneficialOwnerRequest ownerRequest : organisation.beneficialOwners() == null
					? List.<BeneficialOwnerRequest>of() : organisation.beneficialOwners()) {
				CustomerBeneficialOwner owner = newBeneficialOwner(c, ownerRequest, ownerOrder++);
				requireFullAadhaarForNewPerson(owner.getAadhaarLast4(), owner.getAadhaar());
				c.getBeneficialOwners().add(owner);
			}
			if (organisation.keyPersons() != null) {
				int personOrder = 0;
				for (KeyPersonRequest personRequest : organisation.keyPersons()) {
					CustomerKeyPerson person = newKeyPerson(c, personRequest, personOrder++);
					requireFullAadhaarForNewPerson(person.getAadhaarLast4(), person.getAadhaar());
					c.getKeyPersons().add(person);
				}
			}
		}

		// STEP 3: Account details.
		CustomerCreateRequest.AccountDetailsRequest account = r.accountDetails();
		c.setAccountBranchName(trimToNull(account.branchName()));
		c.setAccountBranchId(account.branchId().trim());
		c.setAccountIfscCode(account.ifscCode().trim().toUpperCase(Locale.ROOT));
		c.setAccountType(account.accountType());
		c.setAccountHoldingType(account.holdingType());

		// STEP 3: eSign and location-verification details.
		c.setESignStatus(r.eSignStatus());
		CustomerCreateRequest.LocationVerificationRequest location = r.locationVerification();
		c.setLocationVerified(Boolean.TRUE.equals(location.verified()));
		c.setLocationLatitude(location.latitude());
		c.setLocationLongitude(location.longitude());
		c.setLocationCheckedAt(location.checkedAt() == null ? null : location.checkedAt().toLocalDateTime());
		c.setLocationNote(location.note());

		if (r.kycDetails() != null) {
			c.setKycVerificationSource(r.kycDetails().verificationSource());
			c.setKycRemarks(r.kycDetails().remarks());
		}
	}

	private void copyPatch(Customer c, CustomerUpdateRequest r, String actor) {
		String previousType = c.getType();
		if (has(r.type())) {
			c.setType(r.type().trim());
		}

		// STEP 4: Clear fields that belong to the previous customer type.
		if (!Objects.equals(previousType, c.getType())) {
			if ("Individual".equals(c.getType())) {
				clearOrganisationFields(c);
			} else if ("Organisation".equals(c.getType())) {
				clearIndividualFields(c);
			}
		}

		if (has(r.status())) {
			String newStatus = r.status().trim();
			if (!Objects.equals(c.getStatus(), newStatus)) {
				c.setStatus(newStatus);
				c.setStatusChangedAt(LocalDate.now());
				c.setStatusChangedBy(actor);
			}
		}
		if (r.statusReason() != null)
			c.setStatusReason(trimToNull(r.statusReason()));
		if (has(r.source()))
			c.setSource(r.source().trim());
		if (r.consumerAppCustomerId() != null)
			c.setConsumerAppCustomerId(trimToNull(r.consumerAppCustomerId()));
		if (r.registeredBranch() != null)
			c.setRegisteredBranch(trimToNull(r.registeredBranch()));
		if (r.firstName() != null)
			c.setFirstName(trimToNull(r.firstName()));
		if (r.middleName() != null)
			c.setMiddleName(trimToNull(r.middleName()));
		if (r.lastName() != null)
			c.setLastName(trimToNull(r.lastName()));
		if (r.dob() != null)
			c.setDob(r.dob());
		if (r.gender() != null)
			c.setGender(trimToNull(r.gender()));
		if (r.pan() != null)
			c.setPan(r.pan().trim().toUpperCase(Locale.ROOT));
		if (r.aadhaar() != null)
			c.setAadhaar(r.aadhaar().trim());
		if (has(r.mobile()))
			c.setMobile(r.mobile().trim());
		if (has(r.email()))
			c.setEmail(r.email().trim().toLowerCase(Locale.ROOT));
		if (r.alternateMobile() != null)
			c.setAlternateMobile(trimToNull(r.alternateMobile()));
		if (r.alternateEmail() != null)
			c.setAlternateEmail(lowerOrNull(r.alternateEmail()));
		if (r.memberId() != null)
			c.setMemberId(trimToNull(r.memberId()));
		if (r.membershipNumber() != null)
			c.setMembershipNumber(trimToNull(r.membershipNumber()));
		if (r.maritalStatus() != null)
			c.setMaritalStatus(trimToNull(r.maritalStatus()));
		if (r.fatherOrSpouseName() != null)
			c.setFatherOrSpouseName(trimToNull(r.fatherOrSpouseName()));
		if (r.nationality() != null)
			c.setNationality(trimToNull(r.nationality()));
		if (r.residentialStatus() != null)
			c.setResidentialStatus(trimToNull(r.residentialStatus()));
		if (r.numberOfDependents() != null)
			c.setNumberOfDependents(r.numberOfDependents());

		if (r.address() != null)
			patchAddress(c, r.address());
		if (r.currentAddress() != null)
			patchAddress(c, r.currentAddress());
		if (r.permanentAddress() != null)
			patchPermanentAddress(c, r.permanentAddress());
		if (r.employment() != null)
			patchEmployment(c, r.employment());

		if (r.financial() != null) {
			if (r.financial().monthlyNetIncome() != null)
				c.setMonthlyNetIncome(r.financial().monthlyNetIncome());
			if (r.financial().otherMonthlyIncome() != null)
				c.setOtherMonthlyIncome(r.financial().otherMonthlyIncome());
			if (r.financial().existingMonthlyObligations() != null)
				c.setExistingMonthlyObligations(r.financial().existingMonthlyObligations());
		}
		if ("Individual".equalsIgnoreCase(c.getType()) && r.employment() != null
				&& "No".equalsIgnoreCase(r.employment().hasExistingLoans())) {
			c.setExistingMonthlyObligations(BigDecimal.ZERO);
		}

		if (r.occupationType() != null && !Objects.equals(c.getOccupationType(), r.occupationType())) {
			clearOccupationDetails(c);
		}
		if (r.occupationType() != null)
			c.setOccupationType(r.occupationType());
		if (r.occupationDetails() != null)
			patchOccupationDetails(c, r.occupationDetails());
		if (r.sourceOfIncome() != null)
			c.setSourceOfIncome(r.sourceOfIncome());
		if (r.annualIncome() != null)
			c.setAnnualIncome(r.annualIncome());

		if (r.organisation() != null)
			patchOrganisation(c, r.organisation());
		if (r.accountDetails() != null)
			patchAccountDetails(c, r.accountDetails());
		if (r.nominee() != null)
			patchNominee(c, r.nominee());
		if (r.eSignStatus() != null)
			c.setESignStatus(r.eSignStatus());
		if (r.locationVerification() != null)
			patchLocationVerification(c, r.locationVerification());

		if (r.kycDetails() != null) {
			if (r.kycDetails().verificationSource() != null)
				c.setKycVerificationSource(trimToNull(r.kycDetails().verificationSource()));
			if (r.kycDetails().remarks() != null)
				c.setKycRemarks(trimToNull(r.kycDetails().remarks()));
		}
		if ("Individual".equals(c.getType())
				&& (!Objects.equals(previousType, c.getType())
				|| r.firstName() != null || r.middleName() != null || r.lastName() != null)) {
			refreshDisplayName(c);
		}
	}

	private void patchAddress(Customer c, AddressUpdateRequest a) {
		if (a.type() != null)
			c.setAddressType(a.type());
		if (a.line1() != null)
			c.setAddressLine1(a.line1().trim());
		if (a.line2() != null)
			c.setAddressLine2(trimToNull(a.line2()));
		if (a.city() != null)
			c.setCity(a.city().trim());
		if (a.district() != null)
			c.setDistrict(trimToNull(a.district()));
		if (a.state() != null)
			c.setState(a.state().trim());
		if (a.country() != null)
			c.setCountry(a.country().trim());
		if (a.pincode() != null)
			c.setPincode(a.pincode().trim());
	}

	// STEP 4 ADDED
	private void patchPermanentAddress(Customer c, AddressUpdateRequest a) {
		if (a.line1() != null)
			c.setPermanentAddressLine1(a.line1().trim());
		if (a.line2() != null)
			c.setPermanentAddressLine2(trimToNull(a.line2()));
		if (a.city() != null)
			c.setPermanentCity(a.city().trim());
		if (a.district() != null)
			c.setPermanentDistrict(trimToNull(a.district()));
		if (a.state() != null)
			c.setPermanentState(a.state().trim());
		if (a.country() != null)
			c.setPermanentCountry(a.country().trim());
		if (a.pincode() != null)
			c.setPermanentPincode(a.pincode().trim());
	}

	private void patchEmployment(Customer c, EmploymentUpdateRequest e) {
		if (e.type() != null)
			c.setEmploymentType(e.type());
		if (e.employerOrBusinessName() != null)
			c.setEmployerName(e.employerOrBusinessName().trim());
		if (e.designationOrBusinessType() != null)
			c.setDesignation(trimToNull(e.designationOrBusinessType()));
		if (e.startDate() != null)
			c.setEmploymentStartDate(e.startDate());
		if (e.employeeId() != null)
			c.setEmployeeId(trimToNull(e.employeeId()));
		if (e.department() != null)
			c.setDepartment(trimToNull(e.department()));
		if (e.existingEmployerLoans() != null)
			c.setExistingEmployerLoans(e.existingEmployerLoans());
		if (e.hasExistingLoans() != null)
			c.setHasExistingLoans(e.hasExistingLoans());
	}

	// STEP 4 ADDED
	private void patchOrganisation(Customer c, OrganisationUpdateRequest organisation) {
		if (organisation.entityName() != null)
			c.setDisplayName(organisation.entityName().trim());
		if (organisation.operationType() != null)
			c.setOrganisationOperationType(organisation.operationType());
		if (organisation.constitution() != null)
			c.setOrganisationConstitution(organisation.constitution());
		if (organisation.mcaRegistrationNo() != null)
			c.setMcaRegistrationNumber(organisation.mcaRegistrationNo().trim());
		if (organisation.industryType() != null)
			c.setIndustryType(organisation.industryType().trim());
		if (organisation.annualTurnover() != null)
			c.setAnnualTurnover(organisation.annualTurnover());
		if (organisation.gstin() != null)
			c.setGstin(trimToNull(organisation.gstin()));
		if (organisation.tradeName() != null)
			c.setOrganisationTradeName(trimToNull(organisation.tradeName()));
		if (organisation.countryOfIncorporation() != null)
			c.setOrganisationCountryOfIncorporation(trimToNull(organisation.countryOfIncorporation()));
		if (organisation.stateOfRegistration() != null)
			c.setOrganisationStateOfRegistration(trimToNull(organisation.stateOfRegistration()));
		if (organisation.yearsInBusiness() != null)
			c.setOrganisationYearsInBusiness(organisation.yearsInBusiness());
		if (organisation.numberOfEmployees() != null)
			c.setOrganisationNumberOfEmployees(organisation.numberOfEmployees());
		if (organisation.cin() != null)
			c.setOrganisationCin(trimToNull(organisation.cin()));
		if (organisation.llpin() != null)
			c.setOrganisationLlpin(trimToNull(organisation.llpin()));
		if (organisation.tanNumber() != null)
			c.setOrganisationTanNumber(trimToNull(organisation.tanNumber()));
		if (organisation.udyamRegistrationNo() != null)
			c.setOrganisationUdyamRegistrationNo(trimToNull(organisation.udyamRegistrationNo()));
		if (organisation.subIndustry() != null)
			c.setOrganisationSubIndustry(trimToNull(organisation.subIndustry()));
		if (organisation.productsServices() != null)
			c.setOrganisationProductsServices(trimToNull(organisation.productsServices()));
		if (organisation.operatingLocations() != null)
			c.setOrganisationOperatingLocations(trimToNull(organisation.operatingLocations()));
		if (organisation.businessDescription() != null)
			c.setOrganisationBusinessDescription(trimToNull(organisation.businessDescription()));
		if (organisation.annualRevenue() != null)
			c.setOrganisationAnnualRevenue(organisation.annualRevenue());
		if (organisation.annualProfit() != null)
			c.setOrganisationAnnualProfit(organisation.annualProfit());
		if (organisation.netWorth() != null)
			c.setOrganisationNetWorth(organisation.netWorth());
		if (organisation.existingDebt() != null)
			c.setOrganisationExistingDebt(organisation.existingDebt());
		if (organisation.primaryContactName() != null)
			c.setOrganisationPrimaryContactName(trimToNull(organisation.primaryContactName()));
		if (organisation.primaryContactDesignation() != null)
			c.setOrganisationPrimaryContactDesignation(trimToNull(organisation.primaryContactDesignation()));
		if (organisation.authorizedSignatories() != null || organisation.authorisedSignatory() != null) {
			c.setOrganisationAuthorisedSignatory(authorisedSignatoryAnswer(
					organisation.authorisedSignatory(), organisation.authorizedSignatories()));
		}

		// Keep matching owner rows so existing KYC subjects retain their source IDs.
		// A supplied list replaces membership; an omitted list leaves it unchanged.
		if (organisation.beneficialOwners() != null) {
			List<CustomerBeneficialOwner> previous = new ArrayList<>(c.getBeneficialOwners());
			List<CustomerBeneficialOwner> requested = new ArrayList<>();
			int ownerOrder = 0;
			for (BeneficialOwnerUpdateRequest ownerRequest : organisation.beneficialOwners()) {
				CustomerBeneficialOwner incoming = newBeneficialOwner(c, ownerRequest, ownerOrder++);
				CustomerBeneficialOwner match = previous.stream()
						.filter(existing -> has(ownerRequest.ownerId())
								? ownerRequest.ownerId().equals(existing.getId())
								: sameBeneficialOwner(existing, incoming))
						.findFirst().orElse(null);
				if (match != null) {
					previous.remove(match);
					copyBeneficialOwnerFields(match, incoming);
					requested.add(match);
				} else {
					requireFullAadhaarForNewPerson(incoming.getAadhaarLast4(), incoming.getAadhaar());
					requested.add(incoming);
				}
			}
			c.getBeneficialOwners().removeAll(previous);
			for (CustomerBeneficialOwner owner : requested) {
				if (!c.getBeneficialOwners().contains(owner)) c.getBeneficialOwners().add(owner);
			}
			c.getBeneficialOwners().sort(Comparator.comparing(CustomerBeneficialOwner::getSortOrder));
		}
		if (organisation.keyPersons() != null) {
			List<CustomerKeyPerson> previous = new ArrayList<>(c.getKeyPersons());
			List<CustomerKeyPerson> requested = new ArrayList<>();
			int personOrder = 0;
			for (KeyPersonRequest personRequest : organisation.keyPersons()) {
				CustomerKeyPerson incoming = newKeyPerson(c, personRequest, personOrder++);
				CustomerKeyPerson match = previous.stream()
						.filter(existing -> has(personRequest.personId())
								? personRequest.personId().equals(existing.getPersonId())
								: sameKeyPerson(existing, incoming))
						.findFirst().orElse(null);
				if (match != null) {
					rejectVerifiedKeyPersonAadhaarChange(c, match, incoming);
					previous.remove(match);
					copyKeyPersonFields(match, incoming);
					requested.add(match);
				} else {
					requireFullAadhaarForNewPerson(incoming.getAadhaarLast4(), incoming.getAadhaar());
					requested.add(incoming);
				}
			}
			if (previous.stream().anyMatch(person -> keyPersonAadhaarLocked(c, person)))
				throw new IllegalArgumentException("A verified key person cannot be removed");
			c.getKeyPersons().removeAll(previous);
			for (CustomerKeyPerson person : requested) {
				if (!c.getKeyPersons().contains(person)) c.getKeyPersons().add(person);
			}
			c.getKeyPersons().sort(Comparator.comparing(CustomerKeyPerson::getSortOrder));
		}
	}

	private void validateKeyPersons(List<KeyPersonRequest> persons) {
		if (persons == null) return; // Older organisation clients may not send this section yet.
		for (KeyPersonRequest person : persons) {
			if (person == null || !has(person.name()) || !has(person.role())) {
				throw new IllegalArgumentException("Each key person requires a name and role");
			}
			if (person.name().trim().length() > 200 || person.role().trim().length() > 100) {
				throw new IllegalArgumentException("Key person name or role is too long");
			}
			if (person.role().toLowerCase(Locale.ROOT).contains("director") && !has(person.din())) {
				throw new IllegalArgumentException("DIN is required for a key person with role Director");
			}
			if (!has(person.existingCustomerId()) && (!has(person.pan()) || !has(person.aadhaar())
					|| person.dob() == null || !has(person.mobile()) || !has(person.email()))) {
				throw new IllegalArgumentException("An unlinked key person requires PAN, Aadhaar, date of birth, mobile and email");
			}
			if (has(person.pan()) && !person.pan().matches("[A-Za-z]{5}[0-9]{4}[A-Za-z]")) {
				throw new IllegalArgumentException("Key person PAN format is invalid");
			}
			if (has(person.aadhaar())) aadhaarLast4(person.aadhaar());
			if (person.dob() != null && !person.dob().isBefore(LocalDate.now())) {
				throw new IllegalArgumentException("Key person date of birth must be in the past");
			}
			if (has(person.mobile()) && !person.mobile().matches("[0-9]{10}")) {
				throw new IllegalArgumentException("Key person mobile must contain 10 digits");
			}
			if (has(person.email()) && (person.email().length() > 254 || !person.email().contains("@"))) {
				throw new IllegalArgumentException("Key person email is invalid");
			}
			validatePercentage(person.ownershipPercentage(), "ownershipPercentage");
		}
	}

	private void validateAuthorisedSignatories(List<AuthorizedSignatoryRequest> signatories) {
		if (signatories == null) return;
		for (AuthorizedSignatoryRequest signatory : signatories) {
			if (signatory == null || !has(signatory.name()) || signatory.name().trim().length() > 200) {
				throw new IllegalArgumentException("Each authorised signatory requires a name of at most 200 characters");
			}
			if (has(signatory.aadhaar())) aadhaarLast4(signatory.aadhaar());
			if (signatory.effectiveDate() != null && signatory.expiryDate() != null
					&& signatory.expiryDate().isBefore(signatory.effectiveDate())) {
				throw new IllegalArgumentException("Signatory expiryDate cannot be before effectiveDate");
			}
		}
	}

	private String authorisedSignatoryAnswer(String explicitAnswer, List<AuthorizedSignatoryRequest> signatories) {
		if (signatories == null) return explicitAnswer;
		return signatories.isEmpty() ? "No" : "Yes";
	}

	private void validatePercentage(BigDecimal percentage, String field) {
		if (percentage != null && (percentage.signum() < 0
				|| percentage.compareTo(new BigDecimal("100.00")) > 0 || percentage.scale() > 2)) {
			throw new IllegalArgumentException(field + " must be between 0 and 100 with at most 2 decimal places");
		}
	}

	private Customer linkedIndividual(String customerId) {
		if (!has(customerId)) return null;
		Customer linked = customerRepository.findById(customerId.trim())
				.orElseThrow(() -> new IllegalArgumentException("Linked customer " + customerId + " was not found"));
		if (!"Individual".equals(linked.getType())) {
			throw new IllegalArgumentException("Linked customer must be an Individual");
		}
		return linked;
	}

	private void syncAuthorisedSignatories(Customer organisation,
			List<AuthorizedSignatoryRequest> requests, String actor) {
		if (signatoryRepository == null) {
			throw new IllegalStateException("Authorised signatory storage is not configured");
		}
		List<CustomerAuthSignatory> previous = signatoryRepository
				.findByCustomer_IdAndActiveTrueOrderByFullNameAsc(organisation.getId());
		Set<CustomerAuthSignatory> retained = new HashSet<>();
		LocalDateTime now = LocalDateTime.now();
		for (AuthorizedSignatoryRequest request : requests) {
			Customer linked = linkedIndividual(request.existingCustomerId());
			CustomerAuthSignatory matched = previous.stream()
					.filter(candidate -> !retained.contains(candidate)
							&& matchesSignatory(candidate, request, linked))
					.findFirst().orElse(null);
			CustomerAuthSignatory signatory = matched == null ? new CustomerAuthSignatory() : matched;
			if (matched == null) {
				signatory.setId("SIG-" + UUID.randomUUID());
				signatory.setCustomer(organisation);
				signatory.setKycStatus("PENDING");
				signatory.setCreatedAt(now);
				signatory.setCreatedBy(has(actor) ? actor.trim() : "system");
			} else {
				retained.add(matched);
				signatory.setUpdatedAt(now);
				signatory.setUpdatedBy(has(actor) ? actor.trim() : "system");
			}
			String name = linked == null ? request.name().trim() : linked.getDisplayName();
			String pan = linked == null ? upperOrNull(request.pan()) : linked.getPan();
			String aadhaar = linked == null ? trimToNull(request.aadhaar()) : trimToNull(linked.getAadhaar());
			signatory.setFullName(name);
			signatory.setDesignation(trimToNull(request.designation()));
			signatory.setPan(pan);
			signatory.setExistingCustomerId(linked == null ? null : linked.getId());
		if (has(aadhaar)) {
			String last4 = aadhaarLast4(aadhaar);
			if (matched != null && !aadhaar.matches("[0-9]{12}")
					&& !Objects.equals(last4, matched.getAadhaarLast4())) {
				throw new IllegalArgumentException("Changing a signatory's Aadhaar requires the full 12 digits");
			}
			signatory.setAadhaarLast4(last4);
			if (aadhaar.matches("[0-9]{12}")) {
				signatory.setAadhaar(aadhaar);
			} else if (matched == null) {
				signatory.setAadhaar(null);
			}
			}
			signatory.setMobile(linked == null ? trimToNull(request.mobile()) : linked.getMobile());
			signatory.setEmail(linked == null ? lowerOrNull(request.email()) : linked.getEmail());
			signatory.setAuthorityType(trimToNull(request.authorityType()));
			signatory.setSigningAuthority(trimToNull(request.signingAuthority()));
			signatory.setScopeOfAuthority(trimToNull(request.scopeOfAuthority()));
			signatory.setBoardResolutionRef(trimToNull(request.boardResolutionRef()));
			signatory.setEffectiveDate(request.effectiveDate());
			signatory.setExpiryDate(request.expiryDate());
			signatory.setActive(true);
			signatoryRepository.save(signatory);
		}
		for (CustomerAuthSignatory signatory : previous) {
			if (!retained.contains(signatory)) {
				signatory.setActive(false);
				signatory.setUpdatedAt(now);
				signatory.setUpdatedBy(has(actor) ? actor.trim() : "system");
				signatoryRepository.save(signatory);
			}
		}
	}

	private boolean matchesSignatory(CustomerAuthSignatory existing,
			AuthorizedSignatoryRequest request, Customer linked) {
		if (has(request.personId()) && Objects.equals(existing.getId(), request.personId())) return true;
		if (linked != null && Objects.equals(existing.getExistingCustomerId(), linked.getId())) return true;
		String pan = linked == null ? upperOrNull(request.pan()) : linked.getPan();
		return has(pan) && has(existing.getPan()) && existing.getPan().equalsIgnoreCase(pan);
	}

	private String aadhaarLast4(String value) {
		String aadhaar = trimToNull(value);
		if (aadhaar == null) return null;
		if (!aadhaar.matches("[0-9]{12}|XXXX-XXXX-[0-9]{4}")) {
			throw new IllegalArgumentException("Person Aadhaar must be 12 digits or XXXX-XXXX-1234");
		}
		return aadhaar.substring(aadhaar.length() - 4);
	}

	private String maskedAadhaar(String last4) {
		return has(last4) ? "XXXX-XXXX-" + last4 : null;
	}

	private void requireFullAadhaarForNewPerson(String last4, String fullAadhaar) {
		if (last4 != null && fullAadhaar == null) {
			throw new IllegalArgumentException("A new organisation person requires full 12-digit Aadhaar, not a masked value");
		}
	}

	private String apiKycStatus(String status) {
		if (status == null) return "Pending";
		return switch (status) {
			case "IN_REVIEW" -> "In Review";
			case "VERIFIED" -> "Verified";
			case "REJECTED" -> "Rejected";
			default -> "Pending";
		};
	}

	private CustomerKeyPerson newKeyPerson(Customer organisation, KeyPersonRequest request, int order) {
		Customer linked = linkedIndividual(request.existingCustomerId());
		CustomerKeyPerson person = new CustomerKeyPerson();
		person.setPersonId("KP-" + UUID.randomUUID());
		person.setCustomer(organisation);
		person.setSortOrder(order);
		person.setExistingCustomerId(linked == null ? null : linked.getId());
		person.setName(linked == null ? request.name().trim() : linked.getDisplayName());
		person.setRole(request.role().trim());
		person.setDesignation(trimToNull(request.designation()));
		person.setPan(linked == null ? upperOrNull(request.pan()) : linked.getPan());
		String aadhaar = linked == null ? request.aadhaar() : linked.getAadhaar();
		person.setAadhaarLast4(aadhaarLast4(aadhaar));
		if (has(aadhaar) && aadhaar.matches("[0-9]{12}")) {
			person.setAadhaar(aadhaar);
		}
		person.setDob(linked == null ? request.dob() : linked.getDob());
		person.setGender(linked == null ? trimToNull(request.gender()) : linked.getGender());
		person.setNationality(linked == null ? trimToNull(request.nationality()) : linked.getNationality());
		person.setAddress(linked == null ? trimToNull(request.address()) : linked.getAddressLine1());
		person.setMobile(linked == null ? trimToNull(request.mobile()) : linked.getMobile());
		person.setEmail(linked == null ? trimToNull(request.email()) : linked.getEmail());
		person.setDin(trimToNull(request.din()));
		person.setOwnershipPercentage(request.ownershipPercentage());
		person.setDateOfAppointment(request.dateOfAppointment());
		return person;
	}

	private CustomerBeneficialOwner newBeneficialOwner(Customer organisation, BeneficialOwnerFields request, int order) {
		if (request == null || !has(request.name()) || request.name().trim().length() > 200) {
			throw new IllegalArgumentException("Each beneficial owner requires a name of at most 200 characters");
		}
		if (has(request.panOrId()) && request.panOrId().trim().length() > 50) {
			throw new IllegalArgumentException("Beneficial owner panOrId is too long");
		}
		validatePercentage(request.sharePercentage(), "sharePercentage");
		validatePercentage(request.controlPercentage(), "controlPercentage");
		if (has(request.natureOfControl()) && !Set.of("Direct", "Indirect", "Through Nominee")
				.contains(request.natureOfControl())) {
			throw new IllegalArgumentException("natureOfControl is invalid");
		}
		if (request.dob() != null && !request.dob().isBefore(LocalDate.now())) {
			throw new IllegalArgumentException("Beneficial owner date of birth must be in the past");
		}
		if (has(request.aadhaar())) aadhaarLast4(request.aadhaar());
		if (has(request.mobile()) && !request.mobile().matches("[0-9]{10}")) {
			throw new IllegalArgumentException("Beneficial owner mobile must contain 10 digits");
		}
		if (has(request.email()) && (request.email().length() > 254 || !request.email().contains("@"))) {
			throw new IllegalArgumentException("Beneficial owner email is invalid");
		}
		Customer linked = linkedIndividual(request.existingCustomerId());
		CustomerBeneficialOwner owner = new CustomerBeneficialOwner();
		owner.setId("BEN-" + UUID.randomUUID());
		owner.setCustomer(organisation);
		owner.setSortOrder(order);
		owner.setExistingCustomerId(linked == null ? null : linked.getId());
		owner.setName(linked == null ? request.name().trim() : linked.getDisplayName());
		owner.setPanOrId(linked == null ? trimToNull(request.panOrId()) : linked.getPan());
		String aadhaar = linked == null ? request.aadhaar() : linked.getAadhaar();
		owner.setAadhaarLast4(aadhaarLast4(aadhaar));
		if (has(aadhaar) && aadhaar.matches("[0-9]{12}")) {
			owner.setAadhaar(aadhaar);
		}
		owner.setDob(linked == null ? request.dob() : linked.getDob());
		owner.setGender(linked == null ? trimToNull(request.gender()) : linked.getGender());
		owner.setNationality(linked == null ? trimToNull(request.nationality()) : linked.getNationality());
		owner.setAddress(linked == null ? trimToNull(request.address()) : linked.getAddressLine1());
		owner.setMobile(linked == null ? trimToNull(request.mobile()) : linked.getMobile());
		owner.setEmail(linked == null ? trimToNull(request.email()) : linked.getEmail());
		owner.setSharePercentage(request.sharePercentage());
		owner.setControlPercentage(request.controlPercentage());
		owner.setNatureOfControl(trimToNull(request.natureOfControl()));
		owner.setCersaiRegistrationNo(trimToNull(request.cersaiRegistrationNo()));
		owner.setIsPep(Boolean.TRUE.equals(request.isPEP()));
		return owner;
	}

	private boolean sameBeneficialOwner(CustomerBeneficialOwner existing, CustomerBeneficialOwner incoming) {
		if (has(existing.getExistingCustomerId()) && has(incoming.getExistingCustomerId())) {
			return existing.getExistingCustomerId().equalsIgnoreCase(incoming.getExistingCustomerId());
		}
		if (has(existing.getPanOrId()) && has(incoming.getPanOrId())
				&& existing.getPanOrId().equalsIgnoreCase(incoming.getPanOrId())) return true;
		return !has(existing.getPanOrId()) && !has(incoming.getPanOrId())
				&& existing.getName().equalsIgnoreCase(incoming.getName());
	}

	private void copyBeneficialOwnerFields(CustomerBeneficialOwner existing, CustomerBeneficialOwner incoming) {
		existing.setSortOrder(incoming.getSortOrder());
		existing.setExistingCustomerId(incoming.getExistingCustomerId());
		existing.setName(incoming.getName());
		existing.setPanOrId(incoming.getPanOrId());
		mergeBeneficialOwnerAadhaar(existing, incoming);
		existing.setDob(incoming.getDob());
		existing.setGender(incoming.getGender());
		existing.setNationality(incoming.getNationality());
		existing.setAddress(incoming.getAddress());
		existing.setMobile(incoming.getMobile());
		existing.setEmail(incoming.getEmail());
		existing.setSharePercentage(incoming.getSharePercentage());
		existing.setControlPercentage(incoming.getControlPercentage());
		existing.setNatureOfControl(incoming.getNatureOfControl());
		existing.setCersaiRegistrationNo(incoming.getCersaiRegistrationNo());
		if (incoming.getIsPep() != null) existing.setIsPep(incoming.getIsPep());
	}

	private void mergeBeneficialOwnerAadhaar(CustomerBeneficialOwner existing, CustomerBeneficialOwner incoming) {
		if (incoming.getAadhaar() != null) {
			existing.setAadhaarLast4(incoming.getAadhaarLast4());
			existing.setAadhaar(incoming.getAadhaar());
		} else if (incoming.getAadhaarLast4() != null
				&& !Objects.equals(incoming.getAadhaarLast4(), existing.getAadhaarLast4())) {
			throw new IllegalArgumentException("Changing a beneficial owner's Aadhaar requires the full 12 digits");
		}
	}

	private boolean sameKeyPerson(CustomerKeyPerson existing, CustomerKeyPerson incoming) {
		boolean sameLink = has(existing.getExistingCustomerId()) && has(incoming.getExistingCustomerId())
				&& existing.getExistingCustomerId().equalsIgnoreCase(incoming.getExistingCustomerId());
		boolean samePan = has(existing.getPan()) && has(incoming.getPan())
				&& existing.getPan().equalsIgnoreCase(incoming.getPan());
		if (has(existing.getExistingCustomerId()) && has(incoming.getExistingCustomerId()) && !sameLink) return false;
		return sameLink || samePan;
	}

	private boolean keyPersonAadhaarLocked(Customer organisation, CustomerKeyPerson person) {
		return "Verified".equalsIgnoreCase(organisation.getKycStatus())
				|| "Verified".equalsIgnoreCase(person.getKycStatus());
	}

	private void rejectVerifiedKeyPersonAadhaarChange(Customer organisation,
			CustomerKeyPerson existing, CustomerKeyPerson incoming) {
		if (!keyPersonAadhaarLocked(organisation, existing)) return;
		boolean changedLink = !Objects.equals(existing.getExistingCustomerId(), incoming.getExistingCustomerId());
		boolean changedAadhaar = incoming.getAadhaar() != null
				? !Objects.equals(existing.getAadhaar(), incoming.getAadhaar())
				: !Objects.equals(existing.getAadhaarLast4(), incoming.getAadhaarLast4());
		if (changedLink || changedAadhaar)
			throw new IllegalArgumentException("Key person Aadhaar cannot be changed after KYC verification");
	}

	private void copyKeyPersonFields(CustomerKeyPerson existing, CustomerKeyPerson incoming) {
		existing.setSortOrder(incoming.getSortOrder());
		existing.setExistingCustomerId(incoming.getExistingCustomerId());
		existing.setName(incoming.getName());
		existing.setRole(incoming.getRole());
		existing.setDesignation(incoming.getDesignation());
		existing.setPan(incoming.getPan());
		mergeKeyPersonAadhaar(existing, incoming);
		existing.setDob(incoming.getDob());
		existing.setGender(incoming.getGender());
		existing.setNationality(incoming.getNationality());
		existing.setAddress(incoming.getAddress());
		existing.setMobile(incoming.getMobile());
		existing.setEmail(incoming.getEmail());
		existing.setDin(incoming.getDin());
		existing.setOwnershipPercentage(incoming.getOwnershipPercentage());
		existing.setDateOfAppointment(incoming.getDateOfAppointment());
	}

	private void mergeKeyPersonAadhaar(CustomerKeyPerson existing, CustomerKeyPerson incoming) {
		if (incoming.getAadhaar() != null) {
			existing.setAadhaarLast4(incoming.getAadhaarLast4());
			existing.setAadhaar(incoming.getAadhaar());
		} else if (incoming.getAadhaarLast4() != null
				&& !Objects.equals(incoming.getAadhaarLast4(), existing.getAadhaarLast4())) {
			throw new IllegalArgumentException("Changing a key person's Aadhaar requires the full 12 digits");
		}
	}

	// STEP 4 ADDED
	private void patchAccountDetails(Customer c, AccountDetailsUpdateRequest account) {
		if (account.branchName() != null)
			c.setAccountBranchName(account.branchName().trim());
		if (account.branchId() != null)
			c.setAccountBranchId(account.branchId().trim());
		if (account.ifscCode() != null)
			c.setAccountIfscCode(account.ifscCode().trim().toUpperCase(Locale.ROOT));
		if (account.accountType() != null)
			c.setAccountType(account.accountType());
		if (account.holdingType() != null)
			c.setAccountHoldingType(account.holdingType());
	}

	// STEP 4 ADDED
	private void patchNominee(Customer c, NomineeUpdateRequest nominee) {
		if (nominee.name() != null)
			c.setNomineeName(nominee.name().trim());
		if (nominee.relationship() != null)
			c.setNomineeRelationship(nominee.relationship());
	}

	// STEP 4 ADDED
	private void patchLocationVerification(Customer c, LocationVerificationUpdateRequest location) {
		if (Boolean.FALSE.equals(location.verified())) {
			c.setLocationVerified(false);
			c.setLocationLatitude(null);
			c.setLocationLongitude(null);
			c.setLocationCheckedAt(null);
		} else {
			if (location.verified() != null)
				c.setLocationVerified(location.verified());
			if (location.latitude() != null)
				c.setLocationLatitude(location.latitude());
			if (location.longitude() != null)
				c.setLocationLongitude(location.longitude());
			if (location.checkedAt() != null)
				c.setLocationCheckedAt(location.checkedAt().toLocalDateTime());
		}
		if (location.note() != null)
			c.setLocationNote(trimToNull(location.note()));
	}

	private void clearIndividualFields(Customer c) {
		c.setMemberId(null);
		c.setMembershipNumber(null);
		c.setFirstName(null);
		c.setMiddleName(null);
		c.setLastName(null);
		c.setGender(null);
		c.setMaritalStatus(null);
		c.setFatherOrSpouseName(null);
		c.setNationality(null);
		c.setResidentialStatus(null);
		c.setNumberOfDependents(null);
		c.setOccupationType(null);
		clearOccupationDetails(c);
		c.setSourceOfIncome(null);
		c.setAnnualIncome(null);
		c.setNomineeName(null);
		c.setNomineeRelationship(null);
	}

	private void clearOrganisationFields(Customer c) {
		c.setOrganisationOperationType(null);
		c.setOrganisationConstitution(null);
		c.setMcaRegistrationNumber(null);
		c.setIndustryType(null);
		c.setAnnualTurnover(null);
		c.setGstin(null);
		c.setOrganisationTradeName(null);
		c.setOrganisationCountryOfIncorporation(null);
		c.setOrganisationStateOfRegistration(null);
		c.setOrganisationYearsInBusiness(null);
		c.setOrganisationNumberOfEmployees(null);
		c.setOrganisationCin(null);
		c.setOrganisationLlpin(null);
		c.setOrganisationTanNumber(null);
		c.setOrganisationUdyamRegistrationNo(null);
		c.setOrganisationSubIndustry(null);
		c.setOrganisationProductsServices(null);
		c.setOrganisationOperatingLocations(null);
		c.setOrganisationBusinessDescription(null);
		c.setOrganisationAnnualRevenue(null);
		c.setOrganisationAnnualProfit(null);
		c.setOrganisationNetWorth(null);
		c.setOrganisationExistingDebt(null);
		c.setOrganisationPrimaryContactName(null);
		c.setOrganisationPrimaryContactDesignation(null);
		c.setOrganisationAuthorisedSignatory(null);
		c.getBeneficialOwners().clear();
		c.getKeyPersons().clear();
	}

	private void setAddress(Customer c, CustomerCreateRequest.AddressRequest a) {
		c.setAddressType(a.type());
		c.setAddressLine1(a.line1().trim());
		c.setAddressLine2(trimToNull(a.line2()));
		c.setCity(a.city().trim());
		c.setDistrict(trimToNull(a.district()));
		c.setState(a.state().trim());
		c.setCountry(a.country().trim());
		c.setPincode(a.pincode().trim());
	}

	// STEP 3 ADDED
	private void setPermanentAddress(Customer c, CustomerCreateRequest.AddressRequest a) {
		c.setPermanentAddressLine1(a.line1().trim());
		c.setPermanentAddressLine2(trimToNull(a.line2()));
		c.setPermanentCity(a.city().trim());
		c.setPermanentDistrict(trimToNull(a.district()));
		c.setPermanentState(a.state().trim());
		c.setPermanentCountry(a.country().trim());
		c.setPermanentPincode(a.pincode().trim());
	}

	private void setEmployment(Customer c, CustomerCreateRequest.EmploymentRequest e) {
		c.setEmploymentType(e.type());
		c.setEmployerName(e.employerOrBusinessName().trim());
		c.setDesignation(trimToNull(e.designationOrBusinessType()));
		c.setEmploymentStartDate(e.startDate());
		c.setEmployeeId(trimToNull(e.employeeId()));
		c.setDepartment(trimToNull(e.department()));
		c.setExistingEmployerLoans(e.existingEmployerLoans());
		c.setHasExistingLoans(e.hasExistingLoans());
	}

	private void addActivityInternal(Customer c, String description, String actor) {
		CustomerActivity a = new CustomerActivity();
		a.setId("ACT-" + UUID.randomUUID());
		a.setCustomer(c);
		a.setActivityDate(LocalDateTime.now());
		a.setDescription(description);
		a.setActor(actor);
		c.getActivity().add(a);
	}

	private CustomerResponse toResponse(Customer c) {
		return toResponse(c, true);
	}

	private CustomerResponse toResponse(Customer c, boolean includeSignatories) {
		CustomerResponse.AddressResponse currentAddress = new CustomerResponse.AddressResponse(
				c.getAddressType(),
				c.getAddressLine1(),
				c.getAddressLine2(),
				c.getCity(),
				c.getDistrict(),
				c.getState(),
				c.getCountry(),
				c.getPincode()
		);

		CustomerResponse.AddressResponse permanentAddress = null;
		if (has(c.getPermanentAddressLine1())
				|| has(c.getPermanentCity())
				|| has(c.getPermanentState())
				|| has(c.getPermanentPincode())) {
			permanentAddress = new CustomerResponse.AddressResponse(
					"Permanent",
					c.getPermanentAddressLine1(),
					c.getPermanentAddressLine2(),
					c.getPermanentCity(),
					c.getPermanentDistrict(),
					c.getPermanentState(),
					c.getPermanentCountry(),
					c.getPermanentPincode()
			);
		}

		CustomerResponse.OrganisationResponse organisation = null;
		if ("Organisation".equals(c.getType())) {
			List<CustomerResponse.KeyPersonResponse> keyPersons = c.getKeyPersons().stream()
					.map(person -> new CustomerResponse.KeyPersonResponse(
							person.getPersonId(), person.getExistingCustomerId(), person.getName(),
							person.getRole(), person.getDesignation(), person.getPan(),
							maskedAadhaar(person.getAadhaarLast4()), person.getDob(), person.getGender(),
							person.getNationality(), person.getAddress(), person.getMobile(), person.getEmail(),
							person.getDin(), person.getOwnershipPercentage(), person.getDateOfAppointment(),
							apiKycStatus(person.getKycStatus())))
					.toList();
			List<CustomerResponse.BeneficialOwnerResponse> owners = c.getBeneficialOwners().stream()
					.map(owner -> new CustomerResponse.BeneficialOwnerResponse(
							owner.getName(),
							owner.getPanOrId(),
							owner.getSharePercentage(),
							maskedAadhaar(owner.getAadhaarLast4()), owner.getDob(), owner.getGender(),
							owner.getNationality(), owner.getAddress(), owner.getMobile(), owner.getEmail(),
							owner.getControlPercentage(), owner.getNatureOfControl(), owner.getCersaiRegistrationNo(),
							owner.getExistingCustomerId(), apiKycStatus(owner.getKycStatus()), owner.getIsPep(), owner.getId()
					))
					.toList();
			List<CustomerResponse.AuthorizedSignatoryResponse> signatories =
					includeSignatories && signatoryRepository != null
							? signatoryRepository.findByCustomer_IdAndActiveTrueOrderByFullNameAsc(c.getId()).stream()
									.map(signatory -> new CustomerResponse.AuthorizedSignatoryResponse(
											signatory.getId(), signatory.getExistingCustomerId(), signatory.getFullName(),
											signatory.getDesignation(), signatory.getPan(),
											maskedAadhaar(signatory.getAadhaarLast4()), signatory.getMobile(), signatory.getEmail(),
											signatory.getAuthorityType(), signatory.getSigningAuthority(),
											signatory.getScopeOfAuthority(), signatory.getBoardResolutionRef(),
											signatory.getEffectiveDate(), signatory.getExpiryDate(),
											apiKycStatus(signatory.getKycStatus())))
									.toList()
								: List.of();
			organisation = new CustomerResponse.OrganisationResponse(
					c.getDisplayName(),
					c.getOrganisationOperationType(),
					c.getOrganisationConstitution(),
					c.getMcaRegistrationNumber(),
					c.getIndustryType(),
					c.getAnnualTurnover(),
					c.getGstin(),
					owners,
					c.getOrganisationTradeName(),
					c.getOrganisationCountryOfIncorporation(),
					c.getOrganisationStateOfRegistration(),
					c.getOrganisationYearsInBusiness(),
					c.getOrganisationNumberOfEmployees(),
					c.getOrganisationCin(),
					c.getOrganisationLlpin(),
					c.getOrganisationTanNumber(),
					c.getOrganisationUdyamRegistrationNo(),
					c.getOrganisationSubIndustry(),
					c.getOrganisationProductsServices(),
					c.getOrganisationOperatingLocations(),
					c.getOrganisationBusinessDescription(),
					c.getOrganisationAnnualRevenue(),
					c.getOrganisationAnnualProfit(),
					c.getOrganisationNetWorth(),
					c.getOrganisationExistingDebt(),
					c.getOrganisationPrimaryContactName(),
					c.getOrganisationPrimaryContactDesignation(),
					keyPersons,
					c.getOrganisationAuthorisedSignatory(),
					signatories
			);
		}

		CustomerResponse.AccountDetailsResponse accountDetails = null;
		if (has(c.getAccountBranchName())
				|| has(c.getAccountBranchId())
				|| has(c.getAccountIfscCode())) {
			accountDetails = new CustomerResponse.AccountDetailsResponse(
					c.getAccountBranchName(),
					c.getAccountBranchId(),
					c.getAccountIfscCode(),
					c.getAccountType(),
					c.getAccountHoldingType()
			);
		}

		CustomerResponse.NomineeResponse nominee = null;
		if (has(c.getNomineeName()) || has(c.getNomineeRelationship())) {
			nominee = new CustomerResponse.NomineeResponse(
					c.getNomineeName(),
					c.getNomineeRelationship()
			);
		}

		CustomerResponse.OccupationDetailsResponse occupationDetails = null;
		if (has(c.getPracticeName()) || has(c.getNatureOfWork()) || c.getSelfEmployedStartDate() != null
				|| has(c.getProfession()) || has(c.getPracticeOrgName()) || c.getYearsInProfession() != null
				|| has(c.getAgricultureType()) || has(c.getLandOwnershipType()) || c.getLandArea() != null
				|| has(c.getLandAreaUnit()) || c.getYearsInAgriculture() != null || has(c.getInstitutionName())
				|| has(c.getCourseProgram()) || has(c.getExpectedGraduationYear()) || has(c.getPreviousOccupation())
				|| has(c.getPreviousEmployer()) || has(c.getPensionType()) || has(c.getOccupationDescription())) {
			occupationDetails = new CustomerResponse.OccupationDetailsResponse(
					c.getPracticeName(),
					c.getNatureOfWork(),
					c.getSelfEmployedStartDate(),
					c.getProfession(),
					c.getPracticeOrgName(),
					c.getYearsInProfession(),
					c.getAgricultureType(),
					c.getLandOwnershipType(),
					c.getLandArea(),
					c.getLandAreaUnit(),
					c.getYearsInAgriculture(),
					c.getInstitutionName(),
					c.getCourseProgram(),
					c.getExpectedGraduationYear(),
					c.getPreviousOccupation(),
					c.getPreviousEmployer(),
					c.getPensionType(),
					c.getOccupationDescription()
			);
		}

		CustomerResponse.LocationVerificationResponse locationVerification =
				new CustomerResponse.LocationVerificationResponse(
						Boolean.TRUE.equals(c.getLocationVerified()),
						c.getLocationLatitude(),
						c.getLocationLongitude(),
						c.getLocationCheckedAt() == null
								? null
								: c.getLocationCheckedAt().atOffset(ZoneOffset.UTC),
						c.getLocationNote()
				);

		return new CustomerResponse(
				c.getId(),
				c.getType(),
				c.getStatus(),
				c.getStatusReason(),
				c.getStatusChangedAt(),
				c.getStatusChangedBy(),
				c.getSource(),
				c.getConsumerAppCustomerId(),
				c.getRegisteredBranch(),
				c.getCreatedAt(),
				c.getCreatedBy(),
				c.getUpdatedAt(),
				c.getUpdatedBy(),
				c.getDisplayName(),
				c.getFirstName(),
				c.getMiddleName(),
				c.getLastName(),
				c.getDob(),
				c.getGender(),
				c.getPan(),
				c.getAadhaar(),
				c.getMobile(),
				c.getEmail(),
				c.getAlternateMobile(),
				c.getAlternateEmail(),
				c.getMemberId(),
				c.getMembershipNumber(),
				c.getMaritalStatus(),
				c.getFatherOrSpouseName(),
				c.getNationality(),
				c.getResidentialStatus(),
				c.getNumberOfDependents(),
				currentAddress,
				currentAddress,
				permanentAddress,
				new CustomerResponse.EmploymentResponse(
						c.getEmploymentType(),
						c.getEmployerName(),
						c.getDesignation(),
						c.getEmploymentStartDate(),
						c.getEmployeeId(),
						c.getDepartment(),
						c.getExistingEmployerLoans(), c.getHasExistingLoans()
				),
				new CustomerResponse.FinancialResponse(
						c.getMonthlyNetIncome(),
						c.getOtherMonthlyIncome(),
						c.getExistingMonthlyObligations()
				),
				c.getOccupationType(),
				occupationDetails,
				c.getSourceOfIncome(),
				c.getAnnualIncome(),
				organisation,
				accountDetails,
				nominee,
				c.getESignStatus(),
				locationVerification,
				c.getKycStatus(),
				new CustomerResponse.KycDetailsResponse(
						c.getKycVerificationDate(),
						c.getKycVerificationSource(),
						c.getKycReferenceNumber(),
						c.getKycRemarks()
				),
				c.getDocuments().stream()
						.filter(document -> c.getCreatedAt() == null || document.getUploadedAt() == null
								|| !document.getUploadedAt().isBefore(c.getCreatedAt()))
						.map(CustomerDocumentResponse::from)
						.toList(),
				c.getActivity().stream()
						.map(activity -> new CustomerResponse.ActivityResponse(
								activity.getId(),
								activity.getActivityDate(),
								activity.getDescription(),
								activity.getActor()
						))
						.toList()
		);
	}
}
