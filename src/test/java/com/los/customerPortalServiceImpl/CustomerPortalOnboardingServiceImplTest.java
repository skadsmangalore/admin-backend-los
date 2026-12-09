package com.los.customerPortalServiceImpl;

import com.los.authService.PasswordHashService;
import com.los.customerEntity.Customer;
import com.los.customerPortalEntity.CustomerPasswordSetupToken;
import com.los.customerPortalEntity.CustomerPortalAccount;
import com.los.customerPortalEntity.CustomerPortalAccountStatus;
import com.los.customerPortalException.CustomerPortalOnboardingException;
import com.los.customerPortalException.InvalidPasswordSetupLinkException;
import com.los.customerPortalRepository.CustomerPasswordSetupTokenRepository;
import com.los.customerPortalRepository.CustomerPortalAccountRepository;
import com.los.customerPortalRequest.CustomerPortalRequests;
import com.los.customerRepository.CustomerRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.MockMakers;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CustomerPortalOnboardingServiceImplTest {
	@Mock(mockMaker = MockMakers.SUBCLASS) private CustomerRepository customerRepository;
	@Mock(mockMaker = MockMakers.SUBCLASS) private CustomerPortalAccountRepository accountRepository;
	@Mock(mockMaker = MockMakers.SUBCLASS) private CustomerPasswordSetupTokenRepository tokenRepository;
	@Mock(mockMaker = MockMakers.SUBCLASS) private PasswordHashService passwordHashService;
	@Mock(mockMaker = MockMakers.SUBCLASS) private ApplicationEventPublisher events;

	private CustomerPortalOnboardingServiceImpl service;
	private Customer customer;

	@BeforeEach
	void setUp() {
		service = new CustomerPortalOnboardingServiceImpl(
				customerRepository,
				accountRepository,
				tokenRepository,
				passwordHashService,
				events,
				30
		);
		customer = new Customer();
		customer.setId("C000901");
		customer.setDisplayName("Demo Customer");
		customer.setEmail("Demo@Example.com");
		customer.setKycStatus("Verified");
	}

	@Test
	void startsOnboardingWithHashedThirtyMinuteSingleUseToken() {
		when(customerRepository.findById(customer.getId())).thenReturn(Optional.of(customer));
		when(accountRepository.findByCustomer_Id(customer.getId())).thenReturn(Optional.empty());
		when(accountRepository.save(any(CustomerPortalAccount.class)))
				.thenAnswer(invocation -> invocation.getArgument(0));
		when(tokenRepository.findByPortalAccount_IdAndUsedAtIsNullAndRevokedAtIsNull(anyString()))
				.thenReturn(List.of());

		var response = service.start(
				customer.getId(),
				new CustomerPortalRequests.StartOnboarding("A-0002", "000100000002", null),
				"admin-1"
		);

		ArgumentCaptor<CustomerPasswordSetupToken> tokenCaptor =
				ArgumentCaptor.forClass(CustomerPasswordSetupToken.class);
		verify(tokenRepository).save(tokenCaptor.capture());
		CustomerPasswordSetupToken storedToken = tokenCaptor.getValue();
		assertEquals(64, storedToken.getTokenHash().length());
		assertEquals("QUEUED", storedToken.getEmailStatus());
		assertTrue(storedToken.getExpiresAt().isAfter(storedToken.getCreatedAt().plusMinutes(29)));
		assertTrue(storedToken.getExpiresAt().isBefore(storedToken.getCreatedAt().plusMinutes(31)));
		assertEquals("A-0002", customer.getConsumerAppCustomerId());
		assertEquals("PASSWORD_PENDING", response.status());
		assertEquals("********0002", response.maskedAccountNumber());
		verify(events).publishEvent(any(CustomerPasswordSetupMailEvent.class));
	}

	@Test
	void startsAndCompletesPasswordSetupWithoutBankAccountNumber() {
		when(customerRepository.findById(customer.getId())).thenReturn(Optional.of(customer));
		when(accountRepository.save(any(CustomerPortalAccount.class)))
				.thenAnswer(invocation -> invocation.getArgument(0));
		when(tokenRepository.findByPortalAccount_IdAndUsedAtIsNullAndRevokedAtIsNull(anyString()))
				.thenReturn(List.of());

		var response = service.start(customer.getId(),
				new CustomerPortalRequests.StartOnboarding(customer.getId(), null, null), "admin-1");

		ArgumentCaptor<CustomerPortalAccount> accountCaptor = ArgumentCaptor.forClass(CustomerPortalAccount.class);
		verify(accountRepository).save(accountCaptor.capture());
		assertNull(accountCaptor.getValue().getAccountNumber());
		assertEquals(customer.getId(), accountCaptor.getValue().getCbsCustomerId());
		assertNull(response.maskedAccountNumber());
		assertEquals("PASSWORD_PENDING", response.status());
		verify(accountRepository, never()).existsByAccountNumberAndCustomer_IdNot(any(), any());

		ArgumentCaptor<CustomerPasswordSetupToken> tokenCaptor =
				ArgumentCaptor.forClass(CustomerPasswordSetupToken.class);
		verify(tokenRepository).save(tokenCaptor.capture());
		CustomerPasswordSetupToken token = tokenCaptor.getValue();
		assertEquals("QUEUED", token.getEmailStatus());
		ArgumentCaptor<CustomerPasswordSetupMailEvent> eventCaptor =
				ArgumentCaptor.forClass(CustomerPasswordSetupMailEvent.class);
		verify(events).publishEvent(eventCaptor.capture());
		CustomerPasswordSetupMailEvent event = eventCaptor.getValue();
		assertEquals(customer.getId(), event.cbsCustomerId());
		assertEquals("demo@example.com", event.email());

		when(tokenRepository.findByTokenHash(token.getTokenHash())).thenReturn(Optional.of(token));
		assertTrue(service.validate(new CustomerPortalRequests.ValidatePasswordSetup(
				event.rawToken(), customer.getId())).valid());
		when(tokenRepository.findByTokenHashForUpdate(token.getTokenHash())).thenReturn(Optional.of(token));
		when(passwordHashService.hash("Secure@123")).thenReturn("pbkdf2$hash");
		var completeRequest = new CustomerPortalRequests.CompletePasswordSetup(
				event.rawToken(), customer.getId(), "Secure@123", "Secure@123");
		service.complete(completeRequest);
		assertEquals(CustomerPortalAccountStatus.ACTIVE, accountCaptor.getValue().getStatus());
		assertNotNull(token.getUsedAt());
		assertThrows(InvalidPasswordSetupLinkException.class, () -> service.complete(completeRequest));
	}

	@Test
	void omittedAccountNumberPreservesPreviouslyAssignedBankAccount() {
		CustomerPortalAccount account = pendingAccount();
		when(customerRepository.findById(customer.getId())).thenReturn(Optional.of(customer));
		when(accountRepository.findByCustomer_Id(customer.getId())).thenReturn(Optional.of(account));
		when(accountRepository.save(any(CustomerPortalAccount.class)))
				.thenAnswer(invocation -> invocation.getArgument(0));
		when(tokenRepository.findByPortalAccount_IdAndUsedAtIsNullAndRevokedAtIsNull(anyString()))
				.thenReturn(List.of());

		var response = service.start(customer.getId(),
				new CustomerPortalRequests.StartOnboarding("A-0002", "   ", null), "admin-1");

		assertEquals("000100000002", account.getAccountNumber());
		assertEquals("********0002", response.maskedAccountNumber());
		verify(events).publishEvent(any(CustomerPasswordSetupMailEvent.class));
	}

	@Test
	void resendsPasswordSetupWithoutBankAccountNumber() {
		CustomerPortalAccount account = pendingAccount();
		account.setAccountNumber(null);
		when(customerRepository.findById(customer.getId())).thenReturn(Optional.of(customer));
		when(accountRepository.findByCustomer_Id(customer.getId())).thenReturn(Optional.of(account));
		when(tokenRepository.findByPortalAccount_IdAndUsedAtIsNullAndRevokedAtIsNull(account.getId()))
				.thenReturn(List.of());

		var response = service.resend(customer.getId(), "admin-1");

		assertNull(response.maskedAccountNumber());
		verify(events).publishEvent(any(CustomerPasswordSetupMailEvent.class));
	}

	@Test
	void accountNumberIsOptionalInOnboardingRequestValidation() {
		try (var factory = jakarta.validation.Validation.buildDefaultValidatorFactory()) {
			assertTrue(factory.getValidator().validate(
					new CustomerPortalRequests.StartOnboarding(customer.getId(), null, customer.getEmail()))
					.isEmpty());
		}
	}

	@Test
	void reportsLatestPasswordEmailDeliveryStatus() {
		CustomerPortalAccount account = pendingAccount();
		CustomerPasswordSetupToken token = usableToken(account);
		token.setEmailStatus("FAILED");
		when(accountRepository.findByCustomer_Id(customer.getId())).thenReturn(Optional.of(account));
		when(tokenRepository.findFirstByPortalAccount_IdOrderByCreatedAtDesc(account.getId()))
				.thenReturn(Optional.of(token));

		var response = service.status(customer.getId());

		assertEquals("FAILED", response.emailStatus());
		assertEquals(CustomerPortalAccountStatus.PASSWORD_PENDING.name(), response.accountStatus());
	}

	@Test
	void refusesOnboardingUntilKycIsVerified() {
		customer.setKycStatus("In Review");
		when(customerRepository.findById(customer.getId())).thenReturn(Optional.of(customer));

		assertThrows(
				CustomerPortalOnboardingException.class,
				() -> service.start(
						customer.getId(),
						new CustomerPortalRequests.StartOnboarding("A-0002", "000100000002", null),
						"admin-1"
				)
		);
		verify(accountRepository, never()).save(any());
	}

	@Test
	void completesPasswordSetupAndConsumesToken() {
		CustomerPortalAccount account = pendingAccount();
		CustomerPasswordSetupToken token = usableToken(account);
		when(tokenRepository.findByTokenHashForUpdate(anyString())).thenReturn(Optional.of(token));
		when(passwordHashService.hash("Secure@123")).thenReturn("pbkdf2$hash");
		when(tokenRepository.findByPortalAccount_IdAndUsedAtIsNullAndRevokedAtIsNull(account.getId()))
				.thenReturn(List.of());

		var response = service.complete(new CustomerPortalRequests.CompletePasswordSetup(
				"raw-token", "A-0002", "Secure@123", "Secure@123"
		));

		assertEquals(CustomerPortalAccountStatus.ACTIVE, account.getStatus());
		assertEquals("pbkdf2$hash", account.getPasswordHash());
		assertNotNull(account.getPasswordSetAt());
		assertNotNull(token.getUsedAt());
		assertTrue(response.message().contains("active"));
	}

	@Test
	void rejectsExpiredPasswordSetupToken() {
		CustomerPortalAccount account = pendingAccount();
		CustomerPasswordSetupToken token = usableToken(account);
		token.setExpiresAt(LocalDateTime.now().minusSeconds(1));
		when(tokenRepository.findByTokenHashForUpdate(anyString())).thenReturn(Optional.of(token));

		assertThrows(
				InvalidPasswordSetupLinkException.class,
				() -> service.complete(new CustomerPortalRequests.CompletePasswordSetup(
						"raw-token", "A-0002", "Secure@123", "Secure@123"
				))
		);
		verify(passwordHashService, never()).hash(anyString());
	}

	private CustomerPortalAccount pendingAccount() {
		CustomerPortalAccount account = new CustomerPortalAccount();
		account.setId("portal-1");
		account.setCustomer(customer);
		account.setCbsCustomerId("A-0002");
		account.setAccountNumber("000100000002");
		account.setLoginEmail(customer.getEmail());
		account.setStatus(CustomerPortalAccountStatus.PASSWORD_PENDING);
		return account;
	}

	private CustomerPasswordSetupToken usableToken(CustomerPortalAccount account) {
		CustomerPasswordSetupToken token = new CustomerPasswordSetupToken();
		token.setId("token-1");
		token.setPortalAccount(account);
		token.setTokenHash("a".repeat(64));
		token.setCreatedAt(LocalDateTime.now());
		token.setExpiresAt(LocalDateTime.now().plusMinutes(30));
		return token;
	}
}
