package com.los.customerController;

import com.los.customerResponse.CustomerDocumentResponse;
import com.los.customerService.CustomerDocumentService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** Document Management overview: every document across every customer. */
@RestController
@RequestMapping("/api/documents")
public class DocumentController {

	private final CustomerDocumentService documentService;

	public DocumentController(CustomerDocumentService documentService) {
		this.documentService = documentService;
	}

	@GetMapping
	public List<CustomerDocumentResponse> listAll() {
		return documentService.listAll();
	}
}
