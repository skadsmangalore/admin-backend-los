package com.los.kycService;

import com.los.customerRequest.CustomerDocumentReviewRequest;
import com.los.customerResponse.CustomerDocumentResponse;
import com.los.kycRequest.KycRequests;
import com.los.kycResponse.KycCaseResponse;
import com.los.kycResponse.KycConsentResponse;
import com.los.kycResponse.KycProviderResponse;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

public interface KycService {
	KycCaseResponse createCase(String customerId, KycRequests.CreateCase request, String actor);
	KycCaseResponse currentCase(String customerId);
	KycCaseResponse getCase(String caseId);
	void syncUnassignedDocuments(String caseId);
	KycCaseResponse saveNotes(String caseId, KycRequests.Notes request, String actor);
	KycCaseResponse submit(String caseId, Long expectedVersion, String actor);
	KycCaseResponse approve(String caseId, KycRequests.Approve request, String actor);
	KycCaseResponse reject(String caseId, KycRequests.Reject request, String actor);
	KycCaseResponse reopen(String caseId, KycRequests.Reopen request, String actor);
	KycCaseResponse addSignatory(String caseId, KycRequests.AddSignatory request, String actor);
	KycCaseResponse registerExistingSignatory(String caseId, KycRequests.RegisterExistingSignatory request, String actor);

	KycConsentResponse captureConsent(
			String caseId,
			KycRequests.Consent request,
			String actor,
			String ipAddress,
			String userAgent
	);

	CustomerDocumentResponse uploadDocument(
			String caseId,
			String subjectId,
			String type,
			String reference,
			MultipartFile file,
			String actor
	);

	List<CustomerDocumentResponse> listDocuments(String caseId, String subjectId);

	CustomerDocumentResponse reviewDocument(
			String caseId,
			String subjectId,
			String documentId,
			CustomerDocumentReviewRequest request,
			String actor
	);

	KycProviderResponse searchCkyc(String caseId, KycRequests.CkycSearch request, String actor);
	KycProviderResponse downloadCkyc(String caseId, KycRequests.CkycDownload request, String actor);
	KycProviderResponse uploadCkyc(String caseId, KycRequests.CkycUpload request, String actor);
	KycProviderResponse requestAadhaarOtp(String caseId, KycRequests.AadhaarOtpRequest request, String actor);
	KycProviderResponse verifyAadhaarOtp(String caseId, KycRequests.AadhaarOtpVerify request, String actor);
	KycProviderResponse createFaceSession(String caseId, KycRequests.FaceSession request, String actor);
	KycProviderResponse faceStatus(String caseId, String subjectId);
}
