package com.los.common.exception;

import com.los.authException.AdminAlreadyExistsException;
import com.los.authException.EmailDeliveryException;
import com.los.authException.InvalidCredentialsException;
import com.los.authException.InvalidOtpException;
import com.los.authException.OtpExpiredException;
import com.los.branchException.BranchNotFoundException;
import com.los.branchException.DuplicateBranchException;
import com.los.customerException.CustomerNotFoundException;
import com.los.customerException.CustomerDocumentFileTooLargeException;
import com.los.customerException.CustomerDocumentNotFoundException;
import com.los.customerException.CustomerImportFileTooLargeException;
import com.los.customerException.CustomerIdCounterUnavailableException;
import com.los.customerException.DocumentStorageException;
import com.los.customerException.DocumentStorageUnavailableException;
import com.los.customerException.DuplicatePanException;
import com.los.customerException.DuplicateAadhaarException;
import com.los.customerException.DuplicateMobileException;
import com.los.customerException.DuplicateMemberIdException;
import com.los.customerException.DuplicateMembershipNumberException;
import com.los.customerException.InvalidKycTransitionException;
import com.los.customerResponse.ApiErrorResponse;
import com.los.customerPortalException.CustomerPortalOnboardingException;
import com.los.customerPortalException.InvalidPasswordSetupLinkException;
import com.los.kycException.KycCaseNotFoundException;
import com.los.kycException.KycProviderUnavailableException;
import com.los.kycException.KycProviderRequestException;
import com.los.kycException.KycSubjectNotFoundException;
import com.los.kycException.KycWorkflowException;
import com.los.loanProductException.DuplicateLoanProductCodeException;
import com.los.loanProductException.LoanProductNotFoundException;
import jakarta.validation.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;

import java.time.LocalDateTime;
import java.util.List;

@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(CustomerIdCounterUnavailableException.class)
    public ResponseEntity<ApiErrorResponse> customerIdCounterUnavailable(CustomerIdCounterUnavailableException exception) {
        return error(HttpStatus.SERVICE_UNAVAILABLE, "CUSTOMER_ID_COUNTER_UNAVAILABLE",
                "Customer numbering is not available. Please contact support before retrying customer creation.");
    }

    @ExceptionHandler(com.los.origination.OriginationException.class)
    public ResponseEntity<ApiErrorResponse> origination(com.los.origination.OriginationException exception) {
        return error(exception.status(), "ORIGINATION_ERROR", exception.getMessage());
    }

	@ExceptionHandler(CustomerPortalOnboardingException.class)
	public ResponseEntity<ApiErrorResponse> customerPortalOnboarding(CustomerPortalOnboardingException exception) {
		return error(HttpStatus.CONFLICT, "CUSTOMER_PORTAL_ONBOARDING_CONFLICT", exception.getMessage());
	}

	@ExceptionHandler(InvalidPasswordSetupLinkException.class)
	public ResponseEntity<ApiErrorResponse> invalidPasswordSetupLink(InvalidPasswordSetupLinkException exception) {
		return error(HttpStatus.BAD_REQUEST, "PASSWORD_SETUP_LINK_INVALID", exception.getMessage());
	}

	@ExceptionHandler({KycCaseNotFoundException.class, KycSubjectNotFoundException.class})
	public ResponseEntity<ApiErrorResponse> kycNotFound(RuntimeException exception) {
		return error(HttpStatus.NOT_FOUND, "KYC_NOT_FOUND", exception.getMessage());
	}

	@ExceptionHandler(KycWorkflowException.class)
	public ResponseEntity<ApiErrorResponse> kycWorkflow(KycWorkflowException exception) {
		return error(HttpStatus.CONFLICT, "KYC_WORKFLOW_CONFLICT", exception.getMessage());
	}

	@ExceptionHandler(KycProviderUnavailableException.class)
	public ResponseEntity<ApiErrorResponse> kycProviderUnavailable(KycProviderUnavailableException exception) {
		return error(HttpStatus.SERVICE_UNAVAILABLE, "KYC_PROVIDER_NOT_CONFIGURED", exception.getMessage());
	}

	@ExceptionHandler(KycProviderRequestException.class)
	public ResponseEntity<ApiErrorResponse> kycProviderRequest(KycProviderRequestException exception) {
		return error(HttpStatus.BAD_GATEWAY, "KYC_PROVIDER_REQUEST_FAILED", exception.getMessage());
	}

    @ExceptionHandler(CustomerNotFoundException.class)
    public ResponseEntity<ApiErrorResponse> customerNotFound(CustomerNotFoundException exception) {
        return error(HttpStatus.NOT_FOUND, "CUSTOMER_NOT_FOUND", exception.getMessage());
    }

    @ExceptionHandler(CustomerDocumentNotFoundException.class)
    public ResponseEntity<ApiErrorResponse> customerDocumentNotFound(
            CustomerDocumentNotFoundException exception) {
        return error(HttpStatus.NOT_FOUND, "CUSTOMER_DOCUMENT_NOT_FOUND", exception.getMessage());
    }

    @ExceptionHandler(CustomerDocumentFileTooLargeException.class)
    public ResponseEntity<ApiErrorResponse> customerDocumentFileTooLarge(
            CustomerDocumentFileTooLargeException exception) {
        return error(HttpStatus.PAYLOAD_TOO_LARGE, "CUSTOMER_DOCUMENT_FILE_TOO_LARGE", exception.getMessage());
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<ApiErrorResponse> maxUploadSizeExceeded(MaxUploadSizeExceededException exception) {
        return error(HttpStatus.PAYLOAD_TOO_LARGE, "UPLOAD_TOO_LARGE", "The upload exceeds the server's per-file or total request limit");
    }

    @ExceptionHandler(DocumentStorageUnavailableException.class)
    public ResponseEntity<ApiErrorResponse> documentStorageUnavailable(
            DocumentStorageUnavailableException exception) {
        return error(HttpStatus.SERVICE_UNAVAILABLE, "DOCUMENT_STORAGE_UNAVAILABLE", exception.getMessage());
    }

    @ExceptionHandler(DocumentStorageException.class)
    public ResponseEntity<ApiErrorResponse> documentStorageFailure(DocumentStorageException exception) {
        return error(HttpStatus.BAD_GATEWAY, "DOCUMENT_STORAGE_FAILED", exception.getMessage());
    }

    @ExceptionHandler(DuplicatePanException.class)
    public ResponseEntity<ApiErrorResponse> duplicatePan(DuplicatePanException exception) {
        return error(HttpStatus.CONFLICT, "DUPLICATE_PAN", exception.getMessage());
    }

    @ExceptionHandler(DuplicateAadhaarException.class)
    public ResponseEntity<ApiErrorResponse> duplicateAadhaar(DuplicateAadhaarException exception) {
        return error(HttpStatus.CONFLICT, "DUPLICATE_AADHAAR", exception.getMessage());
    }

    @ExceptionHandler(DuplicateMobileException.class)
    public ResponseEntity<ApiErrorResponse> duplicateMobile(DuplicateMobileException exception) {
        return error(HttpStatus.CONFLICT, "DUPLICATE_MOBILE", exception.getMessage());
    }

    @ExceptionHandler(DuplicateMemberIdException.class)
    public ResponseEntity<ApiErrorResponse> duplicateMemberId(DuplicateMemberIdException exception) {
        return error(HttpStatus.CONFLICT, "DUPLICATE_MEMBER_ID", exception.getMessage());
    }

    @ExceptionHandler(DuplicateMembershipNumberException.class)
    public ResponseEntity<ApiErrorResponse> duplicateMembershipNumber(DuplicateMembershipNumberException exception) {
        return error(HttpStatus.CONFLICT, "DUPLICATE_MEMBERSHIP_NUMBER", exception.getMessage());
    }

    @ExceptionHandler(BranchNotFoundException.class)
    public ResponseEntity<ApiErrorResponse> branchNotFound(BranchNotFoundException exception) {
        return error(HttpStatus.NOT_FOUND, "BRANCH_NOT_FOUND", exception.getMessage());
    }

    @ExceptionHandler(DuplicateBranchException.class)
    public ResponseEntity<ApiErrorResponse> duplicateBranch(DuplicateBranchException exception) {
        return error(HttpStatus.CONFLICT, "DUPLICATE_BRANCH", exception.getMessage());
    }

    @ExceptionHandler(LoanProductNotFoundException.class)
    public ResponseEntity<ApiErrorResponse> loanProductNotFound(LoanProductNotFoundException exception) {
        return error(HttpStatus.NOT_FOUND, "LOAN_PRODUCT_NOT_FOUND", exception.getMessage());
    }

    @ExceptionHandler(DuplicateLoanProductCodeException.class)
    public ResponseEntity<ApiErrorResponse> duplicateLoanProductCode(
            DuplicateLoanProductCodeException exception) {
        return error(HttpStatus.CONFLICT, "DUPLICATE_LOAN_PRODUCT_CODE", exception.getMessage());
    }

    @ExceptionHandler(InvalidKycTransitionException.class)
    public ResponseEntity<ApiErrorResponse> invalidKycTransition(InvalidKycTransitionException exception) {
        return error(HttpStatus.CONFLICT, "INVALID_KYC_TRANSITION", exception.getMessage());
    }

    @ExceptionHandler(CustomerImportFileTooLargeException.class)
    public ResponseEntity<ApiErrorResponse> customerImportFileTooLarge(
            CustomerImportFileTooLargeException exception) {
        return error(HttpStatus.PAYLOAD_TOO_LARGE, "CUSTOMER_IMPORT_FILE_TOO_LARGE", exception.getMessage());
    }

    @ExceptionHandler(AdminAlreadyExistsException.class)
    public ResponseEntity<ApiErrorResponse> adminAlreadyExists(AdminAlreadyExistsException exception) {
        return error(HttpStatus.CONFLICT, "ADMIN_ALREADY_EXISTS", exception.getMessage());
    }

    @ExceptionHandler(InvalidCredentialsException.class)
    public ResponseEntity<ApiErrorResponse> invalidCredentials(InvalidCredentialsException exception) {
        return error(HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS", exception.getMessage());
    }

    @ExceptionHandler(InvalidOtpException.class)
    public ResponseEntity<ApiErrorResponse> invalidOtp(InvalidOtpException exception) {
        return error(HttpStatus.BAD_REQUEST, "INVALID_OTP", exception.getMessage());
    }

    @ExceptionHandler(OtpExpiredException.class)
    public ResponseEntity<ApiErrorResponse> otpExpired(OtpExpiredException exception) {
        return error(HttpStatus.BAD_REQUEST, "OTP_EXPIRED", exception.getMessage());
    }

    @ExceptionHandler(EmailDeliveryException.class)
    public ResponseEntity<ApiErrorResponse> emailDeliveryFailed(EmailDeliveryException exception) {
        return error(HttpStatus.SERVICE_UNAVAILABLE, "EMAIL_DELIVERY_FAILED", exception.getMessage());
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiErrorResponse> methodArgumentNotValid(MethodArgumentNotValidException exception) {
        List<ApiErrorResponse.FieldError> fields = exception.getBindingResult().getFieldErrors().stream()
                .map(field -> new ApiErrorResponse.FieldError(field.getField(), field.getDefaultMessage()))
                .toList();

        return ResponseEntity.badRequest().body(new ApiErrorResponse(
                LocalDateTime.now(),
                HttpStatus.BAD_REQUEST.value(),
                "VALIDATION_ERROR",
                "Request validation failed",
                fields
        ));
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<ApiErrorResponse> constraintViolation(ConstraintViolationException exception) {
        List<ApiErrorResponse.FieldError> fields = exception.getConstraintViolations().stream()
                .map(violation -> new ApiErrorResponse.FieldError(
                        violation.getPropertyPath().toString(),
                        violation.getMessage()
                ))
                .toList();

        return ResponseEntity.badRequest().body(new ApiErrorResponse(
                LocalDateTime.now(),
                HttpStatus.BAD_REQUEST.value(),
                "VALIDATION_ERROR",
                "Request validation failed",
                fields
        ));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ApiErrorResponse> unreadableRequest(HttpMessageNotReadableException exception) {
        return error(HttpStatus.BAD_REQUEST, "MALFORMED_REQUEST", "Request body is missing or contains invalid JSON");
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ApiErrorResponse> argumentTypeMismatch(MethodArgumentTypeMismatchException exception) {
        return error(
                HttpStatus.BAD_REQUEST,
                "INVALID_PARAMETER",
                "Invalid value for parameter '" + exception.getName() + "'"
        );
    }

    @ExceptionHandler(MissingServletRequestParameterException.class)
    public ResponseEntity<ApiErrorResponse> missingRequestParameter(
            MissingServletRequestParameterException exception) {
        return error(
                HttpStatus.BAD_REQUEST,
                "MISSING_PARAMETER",
                "Required parameter '" + exception.getParameterName() + "' is missing"
        );
    }

    @ExceptionHandler(MissingServletRequestPartException.class)
    public ResponseEntity<ApiErrorResponse> missingRequestPart(
            MissingServletRequestPartException exception) {
        return error(
                HttpStatus.BAD_REQUEST,
                "MISSING_REQUEST_PART",
                "Required multipart field '" + exception.getRequestPartName() + "' is missing"
        );
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ApiErrorResponse> dataIntegrityViolation(DataIntegrityViolationException exception) {
        return error(
                HttpStatus.CONFLICT,
                "DATA_CONFLICT",
                "The request conflicts with existing or related data"
        );
    }

    @ExceptionHandler(ObjectOptimisticLockingFailureException.class)
    public ResponseEntity<ApiErrorResponse> optimisticLockingFailure(
            ObjectOptimisticLockingFailureException exception) {
        return error(
                HttpStatus.CONFLICT,
                "STALE_DATA",
                "This record was changed by another request. Refresh it and try again"
        );
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<ApiErrorResponse> illegalArgument(IllegalArgumentException exception) {
        return error(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", exception.getMessage());
    }

    private ResponseEntity<ApiErrorResponse> error(HttpStatus status, String code, String message) {
        return ResponseEntity.status(status).body(new ApiErrorResponse(
                LocalDateTime.now(),
                status.value(),
                code,
                message,
                List.of()
        ));
    }
}
