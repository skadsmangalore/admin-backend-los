package com.los.customerController;

import com.los.customerRequest.CustomerDocumentReviewRequest;
import com.los.customerResponse.CustomerDocumentResponse;
import com.los.customerService.CustomerDocumentService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;
import java.util.List;

@RestController
@Validated
@RequestMapping("/api/customers/{customerId}/documents")
public class CustomerDocumentController {

	private final CustomerDocumentService documentService;

	public CustomerDocumentController(CustomerDocumentService documentService) {
		this.documentService = documentService;
	}

	@PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
	public ResponseEntity<CustomerDocumentResponse> upload(
			@PathVariable String customerId,
			@RequestParam("type") @NotBlank @Size(max = 100) String type,
			@RequestParam(value = "reference", required = false) @Size(max = 200) String reference,
			@RequestParam("file") MultipartFile file) {
		return ResponseEntity.status(HttpStatus.CREATED).body(
				documentService.upload(customerId, type, reference, file, currentActor())
		);
	}

	@GetMapping
	public List<CustomerDocumentResponse> list(@PathVariable String customerId) {
		return documentService.list(customerId);
	}

	@GetMapping("/{documentId}")
	public CustomerDocumentResponse get(
			@PathVariable String customerId,
			@PathVariable String documentId) {
		return documentService.get(customerId, documentId);
	}

	@GetMapping("/{documentId}/content")
	public ResponseEntity<byte[]> download(
			@PathVariable String customerId,
			@PathVariable String documentId) {
		CustomerDocumentService.CustomerDocumentContent document =
				documentService.download(customerId, documentId);

		HttpHeaders headers = new HttpHeaders();
		headers.setContentType(MediaType.parseMediaType(document.contentType()));
		headers.setContentDisposition(ContentDisposition.inline()
				.filename(document.originalFileName(), StandardCharsets.UTF_8)
				.build());
		headers.setCacheControl(CacheControl.noStore());
		headers.set("X-Content-Type-Options", "nosniff");
		return new ResponseEntity<>(document.content(), headers, HttpStatus.OK);
	}

	@PatchMapping("/{documentId}")
	public CustomerDocumentResponse review(
			@PathVariable String customerId,
			@PathVariable String documentId,
			@Valid @RequestBody CustomerDocumentReviewRequest request) {
		return documentService.review(customerId, documentId, request, currentActor());
	}

	@DeleteMapping("/{documentId}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void delete(
			@PathVariable String customerId,
			@PathVariable String documentId) {
		documentService.delete(customerId, documentId, currentActor());
	}

	private String currentActor() {
		var authentication = SecurityContextHolder.getContext().getAuthentication();
		return authentication != null && authentication.getName() != null
				? authentication.getName()
				: "SYSTEM";
	}
}
