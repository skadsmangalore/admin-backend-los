package com.los.kycController;

import com.los.customerRequest.CustomerDocumentReviewRequest;
import com.los.customerResponse.CustomerDocumentResponse;
import com.los.kycRequest.KycRequests;
import com.los.kycResponse.KycCaseResponse;
import com.los.kycResponse.KycConsentResponse;
import com.los.kycResponse.KycDigilockerResponse;
import com.los.kycResponse.KycProviderResponse;
import com.los.kycService.KycService;
import com.los.kycService.DigilockerKycService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

@RestController
@Validated
@RequestMapping("/api")
public class KycController {
	private final KycService kycService;
	private final DigilockerKycService digilockerKycService;

	public KycController(KycService kycService, DigilockerKycService digilockerKycService) {
		this.kycService = kycService;
		this.digilockerKycService = digilockerKycService;
	}

	@PostMapping("/customers/{customerId}/kyc/cases")
	public ResponseEntity<KycCaseResponse> createCase(
			@PathVariable String customerId,
			@Valid @RequestBody(required = false) KycRequests.CreateCase request) {
		return ResponseEntity.status(HttpStatus.CREATED)
				.body(kycService.createCase(customerId, request, currentActor()));
	}

	@GetMapping("/customers/{customerId}/kyc/cases/current")
	public KycCaseResponse currentCase(@PathVariable String customerId) {
		return kycService.currentCase(customerId);
	}

	@GetMapping("/kyc/cases/{caseId}")
	public KycCaseResponse getCase(@PathVariable String caseId) {
		return kycService.getCase(caseId);
	}

	@PostMapping("/kyc/cases/{caseId}/documents/sync")
	public ResponseEntity<Void> syncUnassignedDocuments(@PathVariable String caseId) {
		kycService.syncUnassignedDocuments(caseId);
		return ResponseEntity.noContent().build();
	}

	@PatchMapping("/kyc/cases/{caseId}/notes")
	public KycCaseResponse saveNotes(
			@PathVariable String caseId,
			@Valid @RequestBody KycRequests.Notes request) {
		return kycService.saveNotes(caseId, request, currentActor());
	}

	@PostMapping("/kyc/cases/{caseId}/submit")
	public KycCaseResponse submit(
			@PathVariable String caseId,
			@RequestParam(required = false) Long expectedVersion) {
		return kycService.submit(caseId, expectedVersion, currentActor());
	}

	@PostMapping("/kyc/cases/{caseId}/approve")
	public KycCaseResponse approve(
			@PathVariable String caseId,
			@Valid @RequestBody KycRequests.Approve request) {
		return kycService.approve(caseId, request, currentActor());
	}

	@PostMapping("/kyc/cases/{caseId}/reject")
	public KycCaseResponse reject(
			@PathVariable String caseId,
			@Valid @RequestBody KycRequests.Reject request) {
		return kycService.reject(caseId, request, currentActor());
	}

	@PostMapping("/kyc/cases/{caseId}/reopen")
	public KycCaseResponse reopen(
			@PathVariable String caseId,
			@Valid @RequestBody KycRequests.Reopen request) {
		return kycService.reopen(caseId, request, currentActor());
	}

	@PostMapping("/kyc/cases/{caseId}/signatories")
	public ResponseEntity<KycCaseResponse> addSignatory(
			@PathVariable String caseId,
			@Valid @RequestBody KycRequests.AddSignatory request) {
		return ResponseEntity.status(HttpStatus.CREATED)
				.body(kycService.addSignatory(caseId, request, currentActor()));
	}

	@PostMapping("/kyc/cases/{caseId}/signatories/from-person")
	public KycCaseResponse registerExistingSignatory(
			@PathVariable String caseId,
			@Valid @RequestBody KycRequests.RegisterExistingSignatory request) {
		return kycService.registerExistingSignatory(caseId, request, currentActor());
	}

	@PostMapping("/kyc/cases/{caseId}/consents")
	public ResponseEntity<KycConsentResponse> captureConsent(
			@PathVariable String caseId,
			@Valid @RequestBody KycRequests.Consent request,
			HttpServletRequest servletRequest) {
		return ResponseEntity.status(HttpStatus.CREATED).body(kycService.captureConsent(
				caseId,
				request,
				currentActor(),
				clientIp(servletRequest),
				servletRequest.getHeader("User-Agent")
		));
	}

	@PostMapping(
			value = "/kyc/cases/{caseId}/subjects/{subjectId}/documents",
			consumes = MediaType.MULTIPART_FORM_DATA_VALUE
	)
	public ResponseEntity<CustomerDocumentResponse> uploadDocument(
			@PathVariable String caseId,
			@PathVariable String subjectId,
			@RequestParam("type") @NotBlank @Size(max = 100) String type,
			@RequestParam(value = "reference", required = false) @Size(max = 200) String reference,
			@RequestParam("file") MultipartFile file) {
		return ResponseEntity.status(HttpStatus.CREATED).body(kycService.uploadDocument(
				caseId, subjectId, type, reference, file, currentActor()
		));
	}

	@GetMapping("/kyc/cases/{caseId}/subjects/{subjectId}/documents")
	public List<CustomerDocumentResponse> listDocuments(
			@PathVariable String caseId,
			@PathVariable String subjectId) {
		return kycService.listDocuments(caseId, subjectId);
	}

	@PatchMapping("/kyc/cases/{caseId}/subjects/{subjectId}/documents/{documentId}/review")
	public CustomerDocumentResponse reviewDocument(
			@PathVariable String caseId,
			@PathVariable String subjectId,
			@PathVariable String documentId,
			@Valid @RequestBody CustomerDocumentReviewRequest request) {
		return kycService.reviewDocument(caseId, subjectId, documentId, request, currentActor());
	}

	@PostMapping("/kyc/cases/{caseId}/ckyc/search")
	public KycProviderResponse searchCkyc(
			@PathVariable String caseId,
			@Valid @RequestBody KycRequests.CkycSearch request) {
		return kycService.searchCkyc(caseId, request, currentActor());
	}

	@PostMapping("/kyc/cases/{caseId}/ckyc/download")
	public KycProviderResponse downloadCkyc(
			@PathVariable String caseId,
			@Valid @RequestBody KycRequests.CkycDownload request) {
		return kycService.downloadCkyc(caseId, request, currentActor());
	}

	@PostMapping("/kyc/cases/{caseId}/ckyc/upload")
	public KycProviderResponse uploadCkyc(
			@PathVariable String caseId,
			@Valid @RequestBody KycRequests.CkycUpload request) {
		return kycService.uploadCkyc(caseId, request, currentActor());
	}

	@PostMapping("/kyc/cases/{caseId}/digilocker/sessions")
	public KycDigilockerResponse startDigilocker(@PathVariable String caseId,
			@Valid @RequestBody KycRequests.DigilockerStart request) {
		return digilockerKycService.start(caseId, request.subjectId(), currentActor());
	}

	@GetMapping("/kyc/cases/{caseId}/digilocker/sessions/current")
	public KycDigilockerResponse currentDigilocker(@PathVariable String caseId,
			@RequestParam @NotBlank String subjectId) {
		return digilockerKycService.current(caseId, subjectId);
	}

	@PostMapping("/kyc/cases/{caseId}/digilocker/sessions/current/refresh")
	public KycDigilockerResponse refreshDigilocker(@PathVariable String caseId,
			@Valid @RequestBody KycRequests.DigilockerStart request) {
		return digilockerKycService.refresh(caseId, request.subjectId(), currentActor());
	}

	@PostMapping("/kyc/cases/{caseId}/aadhaar/otp/request")
	public KycProviderResponse requestAadhaarOtp(
			@PathVariable String caseId,
			@Valid @RequestBody KycRequests.AadhaarOtpRequest request) {
		return kycService.requestAadhaarOtp(caseId, request, currentActor());
	}

	@PostMapping("/kyc/cases/{caseId}/aadhaar/otp/verify")
	public KycProviderResponse verifyAadhaarOtp(
			@PathVariable String caseId,
			@Valid @RequestBody KycRequests.AadhaarOtpVerify request) {
		return kycService.verifyAadhaarOtp(caseId, request, currentActor());
	}

	@PostMapping("/kyc/cases/{caseId}/face/session")
	public KycProviderResponse createFaceSession(
			@PathVariable String caseId,
			@Valid @RequestBody KycRequests.FaceSession request) {
		return kycService.createFaceSession(caseId, request, currentActor());
	}

	@GetMapping("/kyc/cases/{caseId}/face/status")
	public KycProviderResponse faceStatus(
			@PathVariable String caseId,
			@RequestParam @NotBlank String subjectId) {
		return kycService.faceStatus(caseId, subjectId);
	}

	private String currentActor() {
		var authentication = SecurityContextHolder.getContext().getAuthentication();
		return authentication != null && authentication.getName() != null
				? authentication.getName()
				: "SYSTEM";
	}

	private String clientIp(HttpServletRequest request) {
		String forwarded = request.getHeader("X-Forwarded-For");
		if (forwarded != null && !forwarded.isBlank()) {
			return forwarded.split(",", 2)[0].trim();
		}
		return request.getRemoteAddr();
	}
}
