package com.los.customerPortalServiceImpl;

import com.los.authService.EmailService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.web.util.UriComponentsBuilder;

@Component
public class CustomerPasswordSetupMailListener {
	private static final Logger LOGGER = LoggerFactory.getLogger(CustomerPasswordSetupMailListener.class);

	private final EmailService emailService;
	private final CustomerPasswordSetupMailStatusService mailStatusService;
	private final String passwordSetupUrl;
	private final long tokenExpiryMinutes;

	public CustomerPasswordSetupMailListener(
			EmailService emailService,
			CustomerPasswordSetupMailStatusService mailStatusService,
			@Value("${customer.portal.password-setup-url}") String passwordSetupUrl,
			@Value("${customer.portal.password-token-expiry-minutes:30}") long tokenExpiryMinutes) {
		this.emailService = emailService;
		this.mailStatusService = mailStatusService;
		this.passwordSetupUrl = passwordSetupUrl;
		this.tokenExpiryMinutes = tokenExpiryMinutes;
	}

	@TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
	public void sendPasswordSetupEmail(CustomerPasswordSetupMailEvent event) {
		boolean sent = false;
		try {
			String link = UriComponentsBuilder.fromUriString(passwordSetupUrl)
					.queryParam("token", event.rawToken())
					.queryParam("custId", event.cbsCustomerId())
					.build()
					.encode()
					.toUriString();
			emailService.sendCustomerPasswordSetup(
					event.email(),
					event.customerName(),
					event.cbsCustomerId(),
					link,
					tokenExpiryMinutes
			);
			sent = true;
		} catch (RuntimeException exception) {
			// KYC/account provisioning must remain committed even when SMTP is temporarily unavailable.
			// The authenticated resend endpoint creates and emails a replacement token.
			LOGGER.error("Customer password-setup email delivery failed for portal customer {}",
					event.cbsCustomerId(), exception);
		}
		try {
			mailStatusService.record(event.tokenId(), sent);
		} catch (RuntimeException statusException) {
			LOGGER.error("Could not record password-setup email delivery status for portal customer {}",
					event.cbsCustomerId(), statusException);
		}
	}
}
