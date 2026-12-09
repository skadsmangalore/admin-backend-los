package com.los.customerService;

import com.los.customerRequest.CustomerDocumentReviewRequest;
import com.los.customerResponse.CustomerDocumentResponse;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

public interface CustomerDocumentService {

	CustomerDocumentResponse upload(
			String customerId,
			String type,
			String reference,
			MultipartFile file,
			String actor
	);

	List<CustomerDocumentResponse> list(String customerId);

	List<CustomerDocumentResponse> listAll();

	CustomerDocumentResponse get(String customerId, String documentId);

	CustomerDocumentContent download(String customerId, String documentId);

	CustomerDocumentResponse review(
			String customerId,
			String documentId,
			CustomerDocumentReviewRequest request,
			String actor
	);

	void delete(String customerId, String documentId, String actor);

	record CustomerDocumentContent(
			byte[] content,
			String contentType,
			String originalFileName
	) {
	}
}
