package com.los.branchController;

import com.los.branchRequest.*;
import com.los.branchResponse.*;
import com.los.branchService.BranchService;
import jakarta.validation.Valid;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/branches")
public class BranchController {
	private final BranchService branchService;

	public BranchController(BranchService branchService) {
		this.branchService = branchService;
	}

	@GetMapping
	public BranchPageResponse list(@RequestParam(defaultValue = "1") int page,
			@RequestParam(defaultValue = "10") int pageSize, @RequestParam(required = false) String search,
			@RequestParam(required = false) String type, @RequestParam(required = false) String status) {
		return branchService.search(page, pageSize, search, type, status);
	}

	@GetMapping("/{id}")
	public BranchResponse get(@PathVariable Long id) {
		return branchService.getById(id);
	}

	@PostMapping
	public ResponseEntity<BranchResponse> create(@Valid @RequestBody BranchCreateRequest request) {
		return ResponseEntity.status(HttpStatus.CREATED).body(branchService.create(request));
	}

	@PatchMapping("/{id}")
	public BranchResponse update(@PathVariable Long id, @Valid @RequestBody BranchUpdateRequest request) {
		return branchService.update(id, request);
	}

	@DeleteMapping("/{id}")
	public ResponseEntity<Void> delete(@PathVariable Long id) {
		branchService.delete(id);
		return ResponseEntity.noContent().build();
	}

	@PostMapping("/{id}/activate")
	public BranchResponse activate(@PathVariable Long id) {
		return branchService.setStatus(id, "Active");
	}

	@PostMapping("/{id}/deactivate")
	public BranchResponse deactivate(@PathVariable Long id) {
		return branchService.setStatus(id, "Inactive");
	}
}
