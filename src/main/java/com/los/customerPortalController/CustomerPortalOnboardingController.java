package com.los.customerPortalController;

import com.los.customerPortalRequest.CustomerPortalRequests;
import com.los.customerPortalResponse.CustomerPortalResponses;
import com.los.customerPortalService.CustomerPortalOnboardingService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
public class CustomerPortalOnboardingController {
	private final CustomerPortalOnboardingService onboardingService;

	public CustomerPortalOnboardingController(CustomerPortalOnboardingService onboardingService) {
		this.onboardingService = onboardingService;
	}

	@PostMapping("/customers/{customerId}/portal-onboarding")
	public ResponseEntity<CustomerPortalResponses.OnboardingStarted> start(
			@PathVariable String customerId,
			@Valid @RequestBody CustomerPortalRequests.StartOnboarding request,
			Authentication authentication) {
		return ResponseEntity.status(HttpStatus.CREATED)
				.body(onboardingService.start(customerId, request, actor(authentication)));
	}

	@PostMapping("/customers/{customerId}/portal-onboarding/resend")
	public CustomerPortalResponses.OnboardingStarted resend(
			@PathVariable String customerId,
			Authentication authentication) {
		return onboardingService.resend(customerId, actor(authentication));
	}

	@GetMapping("/customers/{customerId}/portal-onboarding")
	public CustomerPortalResponses.OnboardingStatus status(@PathVariable String customerId) {
		return onboardingService.status(customerId);
	}

	@PostMapping("/customer-onboarding/password-setup/validate")
	public CustomerPortalResponses.PasswordSetupValidation validate(
			@Valid @RequestBody CustomerPortalRequests.ValidatePasswordSetup request) {
		return onboardingService.validate(request);
	}

	@PostMapping("/customer-onboarding/password-setup/complete")
	public CustomerPortalResponses.PasswordSetupCompleted complete(
			@Valid @RequestBody CustomerPortalRequests.CompletePasswordSetup request) {
		return onboardingService.complete(request);
	}

	private String actor(Authentication authentication) {
		return authentication == null ? "system" : authentication.getName();
	}
}
