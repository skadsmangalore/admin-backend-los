package com.los.customerPortalService;

import com.los.customerPortalRequest.CustomerPortalRequests;
import com.los.customerPortalResponse.CustomerPortalResponses;

public interface CustomerPortalOnboardingService {
	boolean hasCompletedOnboarding(String customerId);
	CustomerPortalResponses.OnboardingStarted start(
			String customerId,
			CustomerPortalRequests.StartOnboarding request,
			String actor
	);

	CustomerPortalResponses.OnboardingStarted resend(String customerId, String actor);

	CustomerPortalResponses.OnboardingStatus status(String customerId);

	CustomerPortalResponses.PasswordSetupValidation validate(
			CustomerPortalRequests.ValidatePasswordSetup request
	);

	CustomerPortalResponses.PasswordSetupCompleted complete(
			CustomerPortalRequests.CompletePasswordSetup request
	);
}
