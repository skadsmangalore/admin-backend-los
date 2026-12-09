package com.los.customerController;

import com.los.customerRequest.*;
import com.los.customerResponse.*;
import com.los.customerService.CustomerService;
import com.los.audit.AuditRequestInterceptor;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.*;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;
import java.time.LocalDate;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/customers")
public class CustomerController {
	private final CustomerService customerService;

	public CustomerController(CustomerService customerService) {
		this.customerService = customerService;
	}

	// Reads the currently authenticated admin's id from the JWT-backed SecurityContext.
	// Falls back to "SYSTEM" if called with no authentication (e.g. while these routes are still permitAll()).
	private String currentActor() {
		var auth = SecurityContextHolder.getContext().getAuthentication();
		return (auth != null && auth.getName() != null) ? auth.getName() : "SYSTEM";
	}

	@GetMapping
	public CustomerPageResponse list(@RequestParam(defaultValue = "1") int page,
									 @RequestParam(defaultValue = "10") int pageSize, @RequestParam(required = false) String search,
									 @RequestParam(required = false) String searchField,
									 @RequestParam(required = false) String type, @RequestParam(required = false) String source,
									 @RequestParam(required = false) String kycStatus, @RequestParam(required = false) String activeStatus,
									 @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate registeredFrom,
									 @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate registeredTo,
									 @RequestParam(required = false) String sortBy,
									 @RequestParam(required = false) String sortDirection) {
		return customerService.search(page, pageSize, search, searchField, type, source, kycStatus, activeStatus, registeredFrom,
				registeredTo, sortBy, sortDirection);
	}

	@GetMapping("/{id}")
	public CustomerResponse get(@PathVariable String id) {
		return customerService.getById(id);
	}

	@PostMapping("/identity-availability")
	public CustomerIdentityAvailabilityResponse checkIdentityAvailability(
			@Valid @RequestBody CustomerIdentityAvailabilityRequest request) {
		return customerService.checkIdentityAvailability(request);
	}

	@PostMapping
	public ResponseEntity<CustomerResponse> create(@Valid @RequestBody CustomerCreateRequest request, HttpServletRequest servletRequest) {
		CustomerResponse saved = customerService.create(request, currentActor());
		servletRequest.setAttribute(AuditRequestInterceptor.CUSTOMER_ID, saved.id());
		return ResponseEntity.status(HttpStatus.CREATED).body(saved);
	}

	@PatchMapping("/{id}")
	public CustomerResponse update(@PathVariable String id, @Valid @RequestBody CustomerUpdateRequest request) {
		return customerService.update(id, request, currentActor());
	}

	@PostMapping("/{id}/branch-transfer")
	public CustomerResponse transferBranch(@PathVariable String id, @Valid @RequestBody CustomerBranchTransferRequest request) {
		return customerService.transferBranch(id, request.branchId(), currentActor());
	}

	@PostMapping("/{id}/kyc-status/advance")
	public CustomerResponse advanceKyc(@PathVariable String id) {
		return customerService.advanceKycStatus(id, currentActor());
	}

	@PostMapping("/{id}/activity")
	public CustomerResponse addActivity(@PathVariable String id, @Valid @RequestBody AddActivityRequest request) {
		return customerService.addActivity(id, request, currentActor());
	}

	@PostMapping(value = "/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
	public CustomerImportResponse importCsv(@RequestParam("file") MultipartFile file) {
		return customerService.importCsv(file, currentActor());
	}

	@GetMapping(value = "/export", produces = "text/csv")
	public ResponseEntity<byte[]> exportCsv(@RequestParam(defaultValue = "csv") String format,
											@RequestParam(required = false) String search,
											@RequestParam(required = false) String searchField,
											@RequestParam(required = false) String type,
											@RequestParam(required = false) String source, @RequestParam(required = false) String kycStatus,
											@RequestParam(required = false) String activeStatus,
											@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate registeredFrom,
											@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate registeredTo) {
		if (!"csv".equalsIgnoreCase(format)) {
			throw new IllegalArgumentException("Only csv export format is supported");
		}
		String filename = "customers-" + LocalDate.now() + ".csv";
		return ResponseEntity.ok().header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + filename + "\"")
				.contentType(MediaType.parseMediaType("text/csv;charset=UTF-8")).body(customerService.exportCsv(search,
						searchField, type, source, kycStatus, activeStatus, registeredFrom, registeredTo));
	}
}
