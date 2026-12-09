package com.los.customerPortalServiceImpl;

import com.los.authService.PasswordHashService;
import com.los.customerEntity.Customer;
import com.los.customerException.CustomerNotFoundException;
import com.los.customerPortalEntity.CustomerPasswordSetupToken;
import com.los.customerPortalEntity.CustomerPortalAccount;
import com.los.customerPortalEntity.CustomerPortalAccountStatus;
import com.los.customerPortalException.CustomerPortalOnboardingException;
import com.los.customerPortalException.InvalidPasswordSetupLinkException;
import com.los.customerPortalRepository.CustomerPasswordSetupTokenRepository;
import com.los.customerPortalRepository.CustomerPortalAccountRepository;
import com.los.customerPortalRequest.CustomerPortalRequests;
import com.los.customerPortalResponse.CustomerPortalResponses;
import com.los.customerPortalService.CustomerPortalOnboardingService;
import com.los.customerRepository.CustomerRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Locale;
import java.util.UUID;

@Service
public class CustomerPortalOnboardingServiceImpl implements CustomerPortalOnboardingService {
	private static final SecureRandom SECURE_RANDOM = new SecureRandom();

	private final CustomerRepository customerRepository;
	private final CustomerPortalAccountRepository accountRepository;
	private final CustomerPasswordSetupTokenRepository tokenRepository;
	private final PasswordHashService passwordHashService;
	private final ApplicationEventPublisher events;
	private final long tokenExpiryMinutes;

	public CustomerPortalOnboardingServiceImpl(
			CustomerRepository customerRepository,
			CustomerPortalAccountRepository accountRepository,
			CustomerPasswordSetupTokenRepository tokenRepository,
			PasswordHashService passwordHashService,
			ApplicationEventPublisher events,
			@Value("${customer.portal.password-token-expiry-minutes:30}") long tokenExpiryMinutes) {
		this.customerRepository = customerRepository;
		this.accountRepository = accountRepository;
		this.tokenRepository = tokenRepository;
		this.passwordHashService = passwordHashService;
		this.events = events;
		if (tokenExpiryMinutes < 1 || tokenExpiryMinutes > 1440) {
			throw new IllegalArgumentException("customer portal password token expiry must be between 1 and 1440 minutes");
		}
		this.tokenExpiryMinutes = tokenExpiryMinutes;
	}

	@Override
	@Transactional
	public CustomerPortalResponses.OnboardingStarted start(
			String customerId,
			CustomerPortalRequests.StartOnboarding request,
			String actor) {
		Customer customer = verifiedCustomer(customerId);
		String cbsCustomerId = required(request.cbsCustomerId(), "CBS customer ID");
		String accountNumber = request.accountNumber() == null || request.accountNumber().isBlank()
				? null : request.accountNumber().trim();
		String loginEmail = normaliseEmail(
				request.loginEmail() == null || request.loginEmail().isBlank()
						? customer.getEmail()
						: request.loginEmail()
		);

		if (accountRepository.existsByCbsCustomerIdAndCustomer_IdNot(cbsCustomerId, customerId)) {
			throw new CustomerPortalOnboardingException("CBS customer ID is already assigned to another customer");
		}
		if (accountNumber != null
				&& accountRepository.existsByAccountNumberAndCustomer_IdNot(accountNumber, customerId)) {
			throw new CustomerPortalOnboardingException("Account number is already assigned to another customer");
		}

		LocalDateTime now = LocalDateTime.now();
		CustomerPortalAccount account = accountRepository.findByCustomer_Id(customerId).orElseGet(() -> {
			CustomerPortalAccount value = new CustomerPortalAccount();
			value.setId(UUID.randomUUID().toString());
			value.setCustomer(customer);
			value.setStatus(CustomerPortalAccountStatus.PASSWORD_PENDING);
			value.setCreatedAt(now);
			return value;
		});
		if (account.getStatus() != CustomerPortalAccountStatus.PASSWORD_PENDING) {
			throw new CustomerPortalOnboardingException("Customer portal account cannot be onboarded in status " + account.getStatus());
		}
		account.setCbsCustomerId(cbsCustomerId);
		if (accountNumber != null) {
			account.setAccountNumber(accountNumber);
		}
		account.setLoginEmail(loginEmail);
		account.setStatus(CustomerPortalAccountStatus.PASSWORD_PENDING);
		account.setUpdatedAt(now);
		account = accountRepository.save(account);

		customer.setConsumerAppCustomerId(cbsCustomerId);
		customer.setUpdatedAt(now);
		customer.setUpdatedBy(actor(actor));
		customerRepository.save(customer);

		return createAndSendToken(account, actor, now);
	}

	@Override
	@Transactional
	public CustomerPortalResponses.OnboardingStarted resend(String customerId, String actor) {
		verifiedCustomer(customerId);
		CustomerPortalAccount account = accountRepository.findByCustomer_Id(customerId)
				.orElseThrow(() -> new CustomerPortalOnboardingException("Customer portal onboarding has not been started"));
		if (account.getStatus() != CustomerPortalAccountStatus.PASSWORD_PENDING) {
			throw new CustomerPortalOnboardingException("Password setup can only be resent for a pending portal account");
		}
		return createAndSendToken(account, actor, LocalDateTime.now());
	}

	@Override
	@Transactional(readOnly = true)
	public boolean hasCompletedOnboarding(String customerId) {
		return accountRepository.findByCustomer_Id(customerId)
				.map(account -> account.getStatus() != CustomerPortalAccountStatus.PASSWORD_PENDING)
				.orElse(false);
	}

	@Override
	@Transactional(readOnly = true)
	public CustomerPortalResponses.OnboardingStatus status(String customerId) {
		CustomerPortalAccount account = accountRepository.findByCustomer_Id(customerId)
				.orElseThrow(() -> new CustomerPortalOnboardingException("Customer portal onboarding has not been started"));
		CustomerPasswordSetupToken token = tokenRepository
				.findFirstByPortalAccount_IdOrderByCreatedAtDesc(account.getId())
				.orElseThrow(() -> new CustomerPortalOnboardingException("Password setup token was not found"));
		return new CustomerPortalResponses.OnboardingStatus(
				customerId,
				account.getStatus().name(),
				token.getEmailStatus(),
				token.getExpiresAt(),
				token.getEmailAttemptedAt(),
				token.getEmailSentAt()
		);
	}

	@Override
	@Transactional(readOnly = true)
	public CustomerPortalResponses.PasswordSetupValidation validate(
			CustomerPortalRequests.ValidatePasswordSetup request) {
		CustomerPasswordSetupToken token = tokenRepository.findByTokenHash(hashToken(request.token()))
				.orElseThrow(InvalidPasswordSetupLinkException::new);
		validateUsable(token, request.customerId(), LocalDateTime.now());
		CustomerPortalAccount account = token.getPortalAccount();
		return new CustomerPortalResponses.PasswordSetupValidation(
				true,
				account.getCbsCustomerId(),
				account.getCustomer().getDisplayName(),
				maskEmail(account.getLoginEmail()),
				token.getExpiresAt()
		);
	}

	@Override
	@Transactional
	public CustomerPortalResponses.PasswordSetupCompleted complete(
			CustomerPortalRequests.CompletePasswordSetup request) {
		if (!request.newPassword().equals(request.confirmPassword())) {
			throw new IllegalArgumentException("Password and confirmation do not match");
		}
		CustomerPasswordSetupToken token = tokenRepository.findByTokenHashForUpdate(hashToken(request.token()))
				.orElseThrow(InvalidPasswordSetupLinkException::new);
		LocalDateTime now = LocalDateTime.now();
		validateUsable(token, request.customerId(), now);

		CustomerPortalAccount account = token.getPortalAccount();
		account.setPasswordHash(passwordHashService.hash(request.newPassword()));
		account.setStatus(CustomerPortalAccountStatus.ACTIVE);
		account.setPasswordSetAt(now);
		account.setUpdatedAt(now);
		accountRepository.save(account);

		token.setUsedAt(now);
		tokenRepository.save(token);
		revokeOpenTokens(account.getId(), now, token.getId());
		return new CustomerPortalResponses.PasswordSetupCompleted("Password set successfully. The customer portal account is active.");
	}

	private CustomerPortalResponses.OnboardingStarted createAndSendToken(
			CustomerPortalAccount account,
			String actor,
			LocalDateTime now) {
		revokeOpenTokens(account.getId(), now, null);
		String rawToken = generateRawToken();
		CustomerPasswordSetupToken token = new CustomerPasswordSetupToken();
		token.setId(UUID.randomUUID().toString());
		token.setPortalAccount(account);
		token.setTokenHash(hashToken(rawToken));
		token.setExpiresAt(now.plusMinutes(tokenExpiryMinutes));
		token.setCreatedAt(now);
		token.setCreatedBy(actor(actor));
		token.setEmailStatus("QUEUED");
		tokenRepository.save(token);

		events.publishEvent(new CustomerPasswordSetupMailEvent(
				token.getId(),
				account.getLoginEmail(),
				account.getCustomer().getDisplayName(),
				account.getCbsCustomerId(),
				rawToken
		));

		return new CustomerPortalResponses.OnboardingStarted(
				account.getCustomer().getId(),
				account.getCbsCustomerId(),
				maskAccountNumber(account.getAccountNumber()),
				maskEmail(account.getLoginEmail()),
				account.getStatus().name(),
				token.getExpiresAt(),
				"Password setup email has been queued"
		);
	}

	private void revokeOpenTokens(String accountId, LocalDateTime now, String excludedTokenId) {
		for (CustomerPasswordSetupToken existing :
				tokenRepository.findByPortalAccount_IdAndUsedAtIsNullAndRevokedAtIsNull(accountId)) {
			if (excludedTokenId == null || !existing.getId().equals(excludedTokenId)) {
				existing.setRevokedAt(now);
				tokenRepository.save(existing);
			}
		}
	}

	private Customer verifiedCustomer(String customerId) {
		Customer customer = customerRepository.findById(customerId)
				.orElseThrow(() -> new CustomerNotFoundException(customerId));
		if (!"Verified".equalsIgnoreCase(customer.getKycStatus())) {
			throw new CustomerPortalOnboardingException("Customer KYC must be verified before portal onboarding");
		}
		if (customer.getEmail() == null || customer.getEmail().isBlank()) {
			throw new CustomerPortalOnboardingException("Customer email is required for portal onboarding");
		}
		return customer;
	}

	private void validateUsable(CustomerPasswordSetupToken token, String cbsCustomerId, LocalDateTime now) {
		CustomerPortalAccount account = token.getPortalAccount();
		if (!account.getCbsCustomerId().equals(cbsCustomerId)
				|| token.getUsedAt() != null
				|| token.getRevokedAt() != null
				|| !token.getExpiresAt().isAfter(now)
				|| account.getStatus() != CustomerPortalAccountStatus.PASSWORD_PENDING) {
			throw new InvalidPasswordSetupLinkException();
		}
	}

	private String generateRawToken() {
		byte[] bytes = new byte[32];
		SECURE_RANDOM.nextBytes(bytes);
		return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
	}

	private String hashToken(String rawToken) {
		try {
			return HexFormat.of().formatHex(
					MessageDigest.getInstance("SHA-256").digest(rawToken.getBytes(StandardCharsets.UTF_8))
			);
		} catch (NoSuchAlgorithmException exception) {
			throw new IllegalStateException("SHA-256 is unavailable", exception);
		}
	}

	private String normaliseEmail(String email) {
		if (email == null || email.isBlank()) {
			throw new CustomerPortalOnboardingException("Customer email is required for portal onboarding");
		}
		return email.trim().toLowerCase(Locale.ROOT);
	}

	private String required(String value, String name) {
		if (value == null || value.isBlank()) {
			throw new CustomerPortalOnboardingException(name + " is required");
		}
		return value.trim();
	}

	private String actor(String value) {
		return value == null || value.isBlank() ? "system" : value;
	}

	private String maskAccountNumber(String accountNumber) {
		if (accountNumber == null || accountNumber.isBlank()) {
			return null;
		}
		if (accountNumber.length() <= 4) {
			return accountNumber;
		}
		return "*".repeat(accountNumber.length() - 4) + accountNumber.substring(accountNumber.length() - 4);
	}

	private String maskEmail(String email) {
		int at = email.indexOf('@');
		if (at <= 1) {
			return "***" + (at >= 0 ? email.substring(at) : "");
		}
		return email.charAt(0) + "***" + email.substring(at);
	}
}
