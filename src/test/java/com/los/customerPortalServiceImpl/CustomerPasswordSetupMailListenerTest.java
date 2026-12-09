package com.los.customerPortalServiceImpl;

import com.los.authException.EmailDeliveryException;
import com.los.authService.EmailService;
import org.junit.jupiter.api.Test;
import org.mockito.MockMakers;

import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.withSettings;

class CustomerPasswordSetupMailListenerTest {
	private final EmailService emailService = mock(EmailService.class, withSettings().mockMaker(MockMakers.SUBCLASS));
	private final CustomerPasswordSetupMailStatusService statusService =
			mock(CustomerPasswordSetupMailStatusService.class, withSettings().mockMaker(MockMakers.SUBCLASS));
	private final CustomerPasswordSetupMailListener listener = new CustomerPasswordSetupMailListener(
			emailService, statusService, "https://example.test/set-password", 30
	);
	private final CustomerPasswordSetupMailEvent event = new CustomerPasswordSetupMailEvent(
			"token-1", "customer@example.test", "Customer", "C000901", "raw-token"
	);

	@Test
	void recordsSentAfterSuccessfulDelivery() {
		listener.sendPasswordSetupEmail(event);
		verify(emailService).sendCustomerPasswordSetup(
				"customer@example.test", "Customer", "C000901",
				"https://example.test/set-password?token=raw-token&custId=C000901", 30);
		verify(statusService).record("token-1", true);
	}

	@Test
	void recordsFailureForResendWhenSmtpFails() {
		doThrow(new EmailDeliveryException(new RuntimeException("SMTP failed")))
				.when(emailService).sendCustomerPasswordSetup(
						anyString(), anyString(), anyString(), anyString(), anyLong()
				);
		listener.sendPasswordSetupEmail(event);
		verify(statusService).record("token-1", false);
	}
}
