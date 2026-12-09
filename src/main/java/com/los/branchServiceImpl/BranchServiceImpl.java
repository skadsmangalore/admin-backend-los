package com.los.branchServiceImpl;

import com.los.branchEntity.Branch;
import com.los.branchException.*;
import com.los.branchRepository.BranchRepository;
import com.los.branchRequest.*;
import com.los.branchResponse.*;
import com.los.branchService.BranchService;
import com.los.authService.EmailService;
import com.los.authService.PasswordHashService;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.*;
import java.security.SecureRandom;

@Service
@Transactional
public class BranchServiceImpl implements BranchService {
	private final BranchRepository branchRepository;
	private final PasswordHashService passwordHashes;
	private final EmailService emailService;
	private final SecureRandom secureRandom = new SecureRandom();

	public BranchServiceImpl(BranchRepository branchRepository, PasswordHashService passwordHashes, EmailService emailService) {
		this.branchRepository = branchRepository;

		this.passwordHashes = passwordHashes;
		this.emailService = emailService;
	}
	@Override
	@Transactional(readOnly = true)
	public BranchPageResponse search(int page, int pageSize, String search, String type, String status) {
		int safePage = Math.max(1, page), safeSize = Math.min(Math.max(1, pageSize), 100);
		Specification<Branch> spec = (root, query, cb) -> {
			List<Predicate> predicates = new ArrayList<>();
			if (has(search)) {
				String v = "%" + search.trim().toLowerCase() + "%";
				predicates.add(cb.or(cb.like(cb.lower(root.get("branchId")), v),
						cb.like(cb.lower(root.get("bankName")), v), cb.like(cb.lower(root.get("branchName")), v),
						cb.like(cb.lower(root.get("ifscCode")), v),
						cb.like(cb.lower(root.get("location")), v), cb.like(cb.lower(root.get("managerName")), v),
						cb.like(cb.lower(root.get("managerEmail")), v), cb.like(root.get("contactNumber"), v)));
			}
			if (has(type))
				predicates.add(cb.equal(root.get("type"), type));
			if (has(status))
				predicates.add(cb.equal(root.get("status"), status));
			return cb.and(predicates.toArray(Predicate[]::new));
		};
		Page<Branch> result = branchRepository.findAll(spec,
				PageRequest.of(safePage - 1, safeSize, Sort.by("type").ascending()
						.and(Sort.by("branchId").ascending())
						.and(Sort.by("id").ascending())));
		return new BranchPageResponse(result.getContent().stream().map(this::toResponse).toList(), safePage, safeSize,
				result.getTotalElements(), result.getTotalPages());
	}

	@Override
	@Transactional(readOnly = true)
	public BranchResponse getById(Long id) {
		return toResponse(find(id));
	}

	@Override
	public BranchResponse create(BranchCreateRequest r) {
		String branchId = r.branchId().trim();
		String ifscCode = r.ifscCode().trim().toUpperCase(Locale.ROOT);
		String bankName = r.bankName().trim();
		String branchName = resolveBranchNameForCreate(r.type(), r.branchName());
		ensureUnique(branchId, ifscCode, null);
		Branch b = new Branch();
		copyCreate(b, r, branchId, bankName, branchName, ifscCode);
		b.setStatus("Active");
		return toResponse(branchRepository.save(b));
	}

	@Override
	public BranchResponse update(Long id, BranchUpdateRequest r) {
		Branch b = find(id);
		String targetType = has(r.type()) ? r.type().trim() : b.getType();
		String targetBankName = has(r.bankName()) ? r.bankName().trim() : b.getBankName();
		boolean headOfficeBankNameChanged = "Head Office".equals(b.getType())
				&& "Head Office".equals(targetType)
				&& !Objects.equals(b.getBankName(), targetBankName);
		String targetBranchName = "Head Office".equals(targetType)
				? null
				: has(r.branchName()) ? r.branchName().trim() : b.getBranchName();
		String ifscCode = has(r.ifscCode()) ? r.ifscCode().trim().toUpperCase(Locale.ROOT) : b.getIfscCode();
		ensureUnique(b.getBranchId(), ifscCode, id);
		boolean headOfficeIfscBankCodeChanged = "Head Office".equals(b.getType())
				&& "Head Office".equals(targetType)
				&& !ifscCode.substring(0, 4).equalsIgnoreCase(b.getIfscCode().substring(0, 4));
		List<Branch> subBranchIfscUpdates = headOfficeIfscBankCodeChanged
				? prepareSubBranchIfscUpdates(ifscCode)
				: List.of();
		boolean managerEmailChanged = has(r.managerEmail())
				&& !b.getManagerEmail().equalsIgnoreCase(r.managerEmail().trim());
		b.setType(targetType);
		b.setIfscCode(ifscCode);
		b.setBankName(targetBankName);
		b.setBranchName(targetBranchName);
		if (has(r.location()))
			b.setLocation(r.location().trim());
		if (has(r.branchContact()))
			b.setBranchContact(r.branchContact());
		if (has(r.branchEmail()))
			b.setBranchEmail(r.branchEmail().trim());
		if (has(r.managerName()))
			b.setManagerName(r.managerName().trim());
		if (has(r.managerEmail()))
			b.setManagerEmail(r.managerEmail().trim());
		if (has(r.contactNumber()))
			b.setContactNumber(r.contactNumber());
		if (has(r.operatingHours()))
			b.setOperatingHours(r.operatingHours().trim());
		String temporaryPassword = null;
		if (managerEmailChanged) {
			temporaryPassword = generateTemporaryPassword();
			b.setManagerPasswordHash(passwordHashes.hash(temporaryPassword));
		}
		if (r.dateOpened() != null)
			b.setDateOpened(r.dateOpened());
		if (has(r.fullAddress()))
			b.setFullAddress(r.fullAddress().trim());

		if (has(r.city()))
			b.setCity(r.city().trim());

		if (has(r.state()))
			b.setState(r.state().trim());

		if (has(r.pincode()))
			b.setPincode(r.pincode().trim());

		if (has(r.country()))
			b.setCountry(r.country().trim());
		BranchResponse response = toResponse(branchRepository.save(b));
		if (headOfficeBankNameChanged)
			branchRepository.updateAllSubBranchBankNames(targetBankName);
		if (!subBranchIfscUpdates.isEmpty())
			branchRepository.saveAll(subBranchIfscUpdates);
		if (temporaryPassword != null)
			emailService.sendManagerTemporaryPassword(b.getManagerEmail(), b.getManagerName(), temporaryPassword);
		return response;
	}

	@Override
	public void delete(Long id) {
		branchRepository.delete(find(id));
	}

	@Override
	public BranchResponse setStatus(Long id, String status) {
		Branch b = find(id);
		b.setStatus(status);
		return toResponse(branchRepository.save(b));
	}

	private void ensureUnique(String branchId, String ifscCode, Long currentId) {
		boolean branchIdExists = currentId == null ? branchRepository.existsByBranchIdIgnoreCase(branchId)
				: branchRepository.existsByBranchIdIgnoreCaseAndIdNot(branchId, currentId);
		if (branchIdExists)
			throw new DuplicateBranchException("branchId", branchId);
		boolean ifscExists = currentId == null ? branchRepository.existsByIfscCodeIgnoreCase(ifscCode)
				: branchRepository.existsByIfscCodeIgnoreCaseAndIdNot(ifscCode, currentId);
		if (ifscExists)
			throw new DuplicateBranchException("ifscCode", ifscCode);
	}

	private List<Branch> prepareSubBranchIfscUpdates(String headOfficeIfscCode) {
		String bankCode = headOfficeIfscCode.substring(0, 4).toUpperCase(Locale.ROOT);
		Set<String> generatedIfscCodes = new HashSet<>();
		List<Branch> subBranches = branchRepository.findByTypeIgnoreCase("Sub Branch");

		for (Branch subBranch : subBranches) {
			String currentIfscCode = subBranch.getIfscCode();
			if (currentIfscCode == null || currentIfscCode.length() != 11 || currentIfscCode.charAt(4) != '0') {
				throw new IllegalStateException(
						"Sub Branch " + subBranch.getBranchId() + " has an invalid IFSC code");
			}

			String updatedIfscCode = bankCode + currentIfscCode.substring(4).toUpperCase(Locale.ROOT);
			String normalized = updatedIfscCode.toUpperCase(Locale.ROOT);
			boolean duplicateGeneratedCode = !generatedIfscCodes.add(normalized);
			boolean duplicatesHeadOffice = updatedIfscCode.equalsIgnoreCase(headOfficeIfscCode);
			boolean duplicatesExistingBranch = branchRepository.existsByIfscCodeIgnoreCaseAndIdNot(
					updatedIfscCode, subBranch.getId());
			if (duplicateGeneratedCode || duplicatesHeadOffice || duplicatesExistingBranch) {
				throw new DuplicateBranchException("ifscCode", updatedIfscCode);
			}
			subBranch.setIfscCode(updatedIfscCode);
		}

		return subBranches;
	}

	private Branch find(Long id) {
		return branchRepository.findById(id).orElseThrow(() -> new BranchNotFoundException(id));
	}

	private static boolean has(String value) {
		return value != null && !value.isBlank();
	}

	private String resolveBranchNameForCreate(String type, String requestedBranchName) {
		return "Head Office".equals(type) ? null : has(requestedBranchName) ? requestedBranchName.trim() : null;
	}

	private void copyCreate(Branch b, BranchCreateRequest r, String branchId, String bankName,
			String branchName, String ifscCode) {
		b.setType(r.type());
		b.setBranchId(branchId);
		b.setBankName(bankName);
		b.setBranchName(branchName);
		b.setIfscCode(ifscCode);
		b.setLocation(r.location().trim());
		b.setBranchContact(r.branchContact());
		b.setBranchEmail(r.branchEmail().trim());
		b.setManagerName(r.managerName().trim());
		b.setManagerEmail(r.managerEmail().trim());
		b.setContactNumber(r.contactNumber());
		b.setOperatingHours(r.operatingHours().trim());
		b.setDateOpened(r.dateOpened());
		// Address Details
		b.setFullAddress(r.fullAddress().trim());
		b.setManagerPasswordHash(passwordHashes.hash(r.managerPassword()));
		b.setCity(r.city().trim());
		b.setState(r.state().trim());
		b.setPincode(r.pincode().trim());
		b.setCountry(r.country().trim());
	}

	private BranchResponse toResponse(Branch b) {
		return new BranchResponse(b.getId(), b.getType(), b.getBranchId(), b.getBankName(), b.getBranchName(), b.getIfscCode(),
				b.getLocation(), b.getBranchContact(), b.getBranchEmail(), b.getManagerName(), b.getManagerEmail(),

				b.getContactNumber(), b.getOperatingHours(), b.getDateOpened(), b.getStatus(), b.getFullAddress(),
				b.getCity(), b.getState(), b.getPincode(), b.getCountry());
	}

	private String generateTemporaryPassword() {
		String alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz23456789";
		StringBuilder password = new StringBuilder("Tmp!");
		for (int i = 0; i < 10; i++)
			password.append(alphabet.charAt(secureRandom.nextInt(alphabet.length())));
		return password.toString();
	}
}
