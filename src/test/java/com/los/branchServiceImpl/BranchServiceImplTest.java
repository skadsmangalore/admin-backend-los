package com.los.branchServiceImpl;

import com.los.authService.EmailService;
import com.los.authService.PasswordHashService;
import com.los.branchEntity.Branch;
import com.los.branchRepository.BranchRepository;
import com.los.branchRequest.BranchCreateRequest;
import com.los.branchRequest.BranchUpdateRequest;
import com.los.branchResponse.BranchResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

import java.lang.reflect.Proxy;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class BranchServiceImplTest {

	private BranchRepository branchRepository;
	private BranchServiceImpl service;
	private Branch savedBranch;
	private Branch branchToFind;
	private int saveCalls;
	private int subBranchBankNameUpdateCalls;
	private String propagatedBankName;
	private List<Branch> subBranches = List.of();
	private List<Branch> savedSubBranches = new ArrayList<>();
	private Pageable capturedPageable;

	@BeforeEach
	void setUp() {
		branchRepository = repositoryStub();
		service = new BranchServiceImpl(
				branchRepository,
				new StubPasswordHashService(),
				new EmailService(null, "sender@example.com")
		);
	}

	@Test
	void headOfficeStoresNullWhenBranchNameIsMissing() {
		BranchResponse response = service.create(request("Head Office", null));

		assertNull(response.branchName());
		assertNull(savedBranch.getBranchName());
		assertEquals(1, saveCalls);
	}

	@Test
	void subBranchStoresProvidedBranchName() {
		BranchResponse response = service.create(request("Sub Branch", "Mangalore Branch"));

		assertEquals("Mangalore Branch", response.branchName());
		assertEquals("Mangalore Branch", savedBranch.getBranchName());
		assertEquals(1, saveCalls);
	}

	@Test
	void subBranchCanBeCreatedWithoutBranchName() {
		BranchResponse response = service.create(request("Sub Branch", null));
		assertNull(response.branchName());
		assertEquals(1, saveCalls);
	}

	@Test
	void changingToHeadOfficeClearsExistingBranchName() {
		branchToFind = existingBranch("Sub Branch", "Mangalore Branch");

		BranchResponse response = service.update(230L, updateRequest("Head Office", null));

		assertNull(response.branchName());
		assertNull(savedBranch.getBranchName());
		assertEquals(1, saveCalls);
	}

	@Test
	void changingHeadOfficeToSubBranchDoesNotRequireBranchName() {
		branchToFind = existingBranch("Head Office", null);

		BranchResponse response = service.update(230L, updateRequest("Sub Branch", null));
		assertNull(response.branchName());
		assertEquals(1, saveCalls);
	}

	@Test
	void changingHeadOfficeBankNameUpdatesAllSubBranches() {
		branchToFind = existingBranch("Head Office", null);

		BranchResponse response = service.update(230L, updateRequest("Head Office", "New Bank Name", null));

		assertEquals("New Bank Name", response.bankName());
		assertEquals("New Bank Name", savedBranch.getBankName());
		assertEquals("New Bank Name", propagatedBankName);
		assertEquals(1, subBranchBankNameUpdateCalls);
	}

	@Test
	void updatingSubBranchBankNameDoesNotUpdateOtherSubBranches() {
		branchToFind = existingBranch("Sub Branch", "Mangalore Branch");

		service.update(230L, updateRequest("Sub Branch", "Different Bank Name", "Mangalore Branch"));

		assertEquals(0, subBranchBankNameUpdateCalls);
	}

	@Test
	void keepingHeadOfficeBankNameDoesNotRunUnnecessaryBulkUpdate() {
		branchToFind = existingBranch("Head Office", null);

		service.update(230L, updateRequest("Head Office", "NERALAKATTE CA BANK", null));

		assertEquals(0, subBranchBankNameUpdateCalls);
	}

	@Test
	void searchOrdersHeadOfficeBeforeSubBranchesAndBranchIdsAscendingAcrossPages() {
		service.search(1, 5, null, null, null);

		assertEquals(0, capturedPageable.getPageNumber());
		assertEquals(5, capturedPageable.getPageSize());
		assertEquals(
				List.of("type", "branchId", "id"),
				capturedPageable.getSort().stream().map(Sort.Order::getProperty).toList()
		);
		assertEquals(
				List.of(Sort.Direction.ASC, Sort.Direction.ASC, Sort.Direction.ASC),
				capturedPageable.getSort().stream().map(Sort.Order::getDirection).toList()
		);
	}

	@Test
	void changingHeadOfficeIfscBankCodeUpdatesEverySubBranchPrefix() {
		branchToFind = existingBranch("Head Office", null, "BANK0000001");
		Branch puttur = existingBranch("Sub Branch", "Puttur", "SKAD0000002");
		Branch kalladka = existingBranch("Sub Branch", "Kalladka", "SKAD0000003");
		subBranches = List.of(puttur, kalladka);

		BranchResponse response = service.update(
				230L, updateRequest("Head Office", null, null, "AXIS0000001"));

		assertEquals("AXIS0000001", response.ifscCode());
		assertEquals("AXIS0000002", puttur.getIfscCode());
		assertEquals("AXIS0000003", kalladka.getIfscCode());
		assertEquals(2, savedSubBranches.size());
	}

	@Test
	void changingOnlyHeadOfficeIfscBranchSuffixDoesNotChangeSubBranches() {
		branchToFind = existingBranch("Head Office", null, "AXIS0000001");
		Branch puttur = existingBranch("Sub Branch", "Puttur", "AXIS0000002");
		subBranches = List.of(puttur);

		service.update(230L, updateRequest("Head Office", null, null, "AXIS0000099"));

		assertEquals("AXIS0000002", puttur.getIfscCode());
		assertEquals(0, savedSubBranches.size());
	}

	private BranchRepository repositoryStub() {
		return (BranchRepository) Proxy.newProxyInstance(
				BranchRepository.class.getClassLoader(),
				new Class<?>[]{BranchRepository.class},
				(proxy, method, args) -> switch (method.getName()) {
					case "existsByBranchIdIgnoreCase", "existsByIfscCodeIgnoreCase",
							"existsByBranchIdIgnoreCaseAndIdNot", "existsByIfscCodeIgnoreCaseAndIdNot" -> false;
					case "findById" -> Optional.ofNullable(branchToFind);
					case "findByTypeIgnoreCase" -> subBranches;
					case "findAll" -> {
						capturedPageable = (Pageable) args[1];
						yield new PageImpl<>(List.of(), capturedPageable, 0);
					}
					case "save" -> {
						saveCalls++;
						savedBranch = (Branch) args[0];
						yield savedBranch;
					}
					case "saveAll" -> {
						savedSubBranches = new ArrayList<>();
						((Iterable<Branch>) args[0]).forEach(savedSubBranches::add);
						yield savedSubBranches;
					}
					case "updateAllSubBranchBankNames" -> {
						subBranchBankNameUpdateCalls++;
						propagatedBankName = (String) args[0];
						yield 3;
					}
					case "toString" -> "BranchRepositoryStub";
					case "hashCode" -> System.identityHashCode(proxy);
					case "equals" -> proxy == args[0];
					default -> throw new UnsupportedOperationException(
							"Unexpected repository method: " + method.getName()
					);
				}
		);
	}

	private Branch existingBranch(String type, String branchName) {
		return existingBranch(type, branchName, "BANK0000001");
	}

	private Branch existingBranch(String type, String branchName, String ifscCode) {
		Branch branch = new Branch();
		branch.setType(type);
		branch.setBranchId("BRN-0001");
		branch.setBankName("NERALAKATTE CA BANK");
		branch.setBranchName(branchName);
		branch.setIfscCode(ifscCode);
		return branch;
	}

	private BranchUpdateRequest updateRequest(String type, String branchName) {
		return updateRequest(type, null, branchName);
	}

	private BranchUpdateRequest updateRequest(String type, String bankName, String branchName) {
		return updateRequest(type, bankName, branchName, null);
	}

	private BranchUpdateRequest updateRequest(String type, String bankName, String branchName, String ifscCode) {
		return new BranchUpdateRequest(
				type,
				bankName,
				branchName,
				ifscCode,
				null,
				null,
				null,
				null,
				null,
				null,
				null,
				null,
				null,
				null,
				null,
				null,
				null
		);
	}

	private BranchCreateRequest request(String type, String branchName) {
		return new BranchCreateRequest(
				type,
				"Head Office".equals(type) ? "HO-0001" : "BRN-0001",
				"NERALAKATTE CA BANK",
				branchName,
				"BANK0000001",
				"Mangalore",
				"9876543210",
				"branch@example.com",
				"Manager",
				"manager@example.com",
				"Password@1",
				"9876543210",
				"10:00 AM - 05:00 PM",
				LocalDate.of(2026, 1, 1),
				"Main Road",
				"Mangalore",
				"Karnataka",
				"575001",
				"India"
		);
	}

	private static final class StubPasswordHashService extends PasswordHashService {
		@Override
		public String hash(String password) {
			return "hash";
		}
	}
}
