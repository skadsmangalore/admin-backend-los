package com.los.authServiceImpl;

import com.los.authService.EmailService;
import org.junit.jupiter.api.Test;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class EmailServiceTest {
	@Test
	void customerPasswordSetupEmailDoesNotIncludeAccountNumber() {
		JavaMailSender mailSender = mock(JavaMailSender.class);
		EmailService emailService = new EmailService(mailSender, "support@example.test");

		emailService.sendCustomerPasswordSetup(
				"customer@example.test",
				"Customer",
				"C000901",
				"https://example.test/set-password?token=sample",
				30
		);

		org.mockito.ArgumentCaptor<SimpleMailMessage> messageCaptor =
				org.mockito.ArgumentCaptor.forClass(SimpleMailMessage.class);
		verify(mailSender).send(messageCaptor.capture());
		assertArrayEquals(new String[]{"customer@example.test"}, messageCaptor.getValue().getTo());
		assertTrue(messageCaptor.getValue().getText().contains("Customer ID: C000901"));
		assertTrue(messageCaptor.getValue().getText().contains("https://example.test/set-password?token=sample"));
		assertFalse(messageCaptor.getValue().getText().contains("Account Number:"));
	}
}
