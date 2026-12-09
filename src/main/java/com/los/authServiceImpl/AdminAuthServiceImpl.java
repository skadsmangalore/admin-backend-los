package com.los.authServiceImpl;

import com.los.authEntity.AdminAccount;
import com.los.authEntity.AdminPasswordResetOtp;
import com.los.authEntity.OtpPurpose;
import com.los.authException.AdminAlreadyExistsException;
import com.los.authException.InvalidCredentialsException;
import com.los.authException.InvalidOtpException;
import com.los.authException.OtpExpiredException;
import com.los.authRepository.AdminAccountRepository;
import com.los.authRepository.AdminPasswordResetOtpRepository;
import com.los.authRequest.AdminForgotPasswordRequest;
import com.los.authRequest.AdminResetPasswordRequest;
import com.los.authRequest.AdminSigninRequest;
import com.los.authRequest.AdminSignupRequest;
import com.los.authRequest.AdminVerifyOtpRequest;
import com.los.authResponse.AdminAuthResponse;
import com.los.authResponse.AdminSignupResponse;
import com.los.authResponse.ForgotPasswordResponse;
import com.los.authResponse.VerifyOtpResponse;
import com.los.authService.AdminAuthService;
import com.los.authService.EmailService;
import com.los.authService.PasswordHashService;

import com.los.security.JwtService;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.Optional;
import java.util.Locale;
import java.util.UUID;

@Service
@Transactional
public class AdminAuthServiceImpl implements AdminAuthService {
	private final AdminAccountRepository accounts;
	private final BCryptPasswordEncoder passwordEncoder = new BCryptPasswordEncoder();

	private final AdminPasswordResetOtpRepository otpRepository;
	private final PasswordHashService passwordHashes;
	private final EmailService emailService;
	private final JwtService jwtService;

	private final SecureRandom secureRandom = new SecureRandom();

	public AdminAuthServiceImpl(
	        AdminAccountRepository accounts,
	        AdminPasswordResetOtpRepository otpRepository,
	        PasswordHashService passwordHashes,
	        EmailService emailService,
			JwtService jwtService) {

	    this.accounts = accounts;
	    this.otpRepository = otpRepository;
	    this.passwordHashes = passwordHashes;
	    this.emailService = emailService;
		this.jwtService = jwtService;
	}
	@Override
	public AdminSignupResponse signup(AdminSignupRequest request) {
		String email = normaliseEmail(request.email());
		Optional<AdminAccount> existingAccount = accounts.findByEmailIgnoreCase(email);
		if (existingAccount.isPresent()) {
			AdminAccount account = existingAccount.get();

			if (Boolean.TRUE.equals(account.getEmailVerified())) {
				throw new AdminAlreadyExistsException();
			}

			// Allow an incomplete signup to be retried with a new password and OTP.
			account.setPasswordHash(passwordEncoder.encode(request.password()));
			accounts.save(account);
			createAndSendOtp(account, OtpPurpose.SIGNUP);
			return new AdminSignupResponse(
					account.getId(),
					account.getEmail(),
					"Signup continued. A new OTP was sent to your email."
			);
		}

		AdminAccount account = new AdminAccount();
		account.setId(UUID.randomUUID().toString());
		account.setEmail(email);
		account.setPasswordHash(passwordEncoder.encode(request.password()));
		account.setCreatedAt(LocalDateTime.now());
		account.setEmailVerified(false);
		accounts.save(account);

		// The OTP is generated only on the server, stored as a hash, and sent by email.
		createAndSendOtp(account, OtpPurpose.SIGNUP);
		return new AdminSignupResponse(
				account.getId(),
				account.getEmail(),
				"Signup successful. OTP sent to your email."
		);
	}
	@Override
	public AdminAuthResponse signin(AdminSigninRequest request) {
		AdminAccount account = accounts.findByEmailIgnoreCase(normaliseEmail(request.email()))
				.orElseThrow(InvalidCredentialsException::new);
		if (!passwordEncoder.matches(request.password(), account.getPasswordHash()))
			throw new InvalidCredentialsException();
		if (!Boolean.TRUE.equals(account.getEmailVerified()))
			throw new InvalidCredentialsException();
		account.setLastSignedInAt(LocalDateTime.now());
		accounts.save(account);
		return response(account);
	}

	private String normaliseEmail(String email) {
		return email.trim().toLowerCase(Locale.ROOT);
	}

	// =========================================================
	// FORGOT PASSWORD
	// =========================================================

	@Override
	@Transactional
	public ForgotPasswordResponse forgotPassword(AdminForgotPasswordRequest request) {
		String email = normaliseEmail(request.email());
		accounts.findByEmailIgnoreCase(email)
				.ifPresent(account -> createAndSendOtp(account, OtpPurpose.PASSWORD_RESET));
		return new ForgotPasswordResponse(
				"If an account exists for this email, a password-reset OTP has been sent.");
	}

	@Override
	public ForgotPasswordResponse resendSignupOtp(AdminForgotPasswordRequest request) {
		AdminAccount account = accounts.findByEmailIgnoreCase(normaliseEmail(request.email()))
				.orElseThrow(InvalidCredentialsException::new);
		if (Boolean.TRUE.equals(account.getEmailVerified())) {
			throw new IllegalArgumentException("Email is already verified.");
		}
		createAndSendOtp(account, OtpPurpose.SIGNUP);
		return new ForgotPasswordResponse("OTP has been resent to your registered email.");
	}
	// =========================================================
	// VERIFY OTP
	// =========================================================

	@Override
	public VerifyOtpResponse verifyOtp(AdminVerifyOtpRequest request) {

		String email = normaliseEmail(request.email());

		AdminAccount account = accounts.findByEmailIgnoreCase(email).orElseThrow(InvalidOtpException::new);

		AdminPasswordResetOtp resetOtp = otpRepository.findTopByAdminIdAndPurposeOrderByCreatedAtDesc(account.getId(), OtpPurpose.SIGNUP)
				.orElseThrow(InvalidOtpException::new);

		// Check expiry
		if (!LocalDateTime.now().isBefore(resetOtp.getExpiresAt())) {

			throw new OtpExpiredException();
		}

		// Check whether already verified
		if (resetOtp.getVerifiedAt() != null) {
			throw new InvalidOtpException();
		}

		// Compare OTP
		boolean matches = passwordHashes.matches(request.otp(), resetOtp.getOtpHash());

		if (!matches) {
			throw new InvalidOtpException();
		}

		resetOtp.setVerifiedAt(LocalDateTime.now());

		otpRepository.save(resetOtp);
		account.setEmailVerified(true);
		accounts.save(account);

		return new VerifyOtpResponse("Signup OTP verified successfully.", true);
	}

	@Override
	public VerifyOtpResponse verifyPasswordResetOtp(AdminVerifyOtpRequest request) {
		AdminAccount account = accounts.findByEmailIgnoreCase(normaliseEmail(request.email()))
				.orElseThrow(InvalidOtpException::new);
		AdminPasswordResetOtp resetOtp = otpRepository
				.findTopByAdminIdAndPurposeOrderByCreatedAtDesc(account.getId(), OtpPurpose.PASSWORD_RESET)
				.orElseThrow(InvalidOtpException::new);
		if (!LocalDateTime.now().isBefore(resetOtp.getExpiresAt())) {
			throw new OtpExpiredException();
		}
		if (resetOtp.getVerifiedAt() != null
				|| !passwordHashes.matches(request.otp(), resetOtp.getOtpHash())) {
			throw new InvalidOtpException();
		}
		resetOtp.setVerifiedAt(LocalDateTime.now());
		otpRepository.save(resetOtp);
		// Password-reset verification must not change signup email verification.
		return new VerifyOtpResponse("Password-reset OTP verified successfully.", true);
	}

	// =========================================================
	// RESET PASSWORD
	// =========================================================

	@Override
	public ForgotPasswordResponse resetPassword(AdminResetPasswordRequest request) {

		String email = normaliseEmail(request.email());

		AdminAccount account = accounts.findByEmailIgnoreCase(email).orElseThrow(InvalidOtpException::new);

		AdminPasswordResetOtp resetOtp = otpRepository.findTopByAdminIdAndPurposeOrderByCreatedAtDesc(account.getId(), OtpPurpose.PASSWORD_RESET)
				.orElseThrow(InvalidOtpException::new);

		// Check OTP expiry
		if (!LocalDateTime.now().isBefore(resetOtp.getExpiresAt())) {

			throw new OtpExpiredException();
		}

		// OTP must have been verified first
		if (resetOtp.getVerifiedAt() == null) {
			throw new InvalidOtpException();
		}

		// Check submitted OTP again
		if (!passwordHashes.matches(request.otp(), resetOtp.getOtpHash())) {

			throw new InvalidOtpException();
		}

		// Update existing admin password
		// Sign-in uses BCryptPasswordEncoder, so reset passwords must use the same encoder.
		account.setPasswordHash(passwordEncoder.encode(request.newPassword()));

		accounts.save(account);

		// Delete OTP after successful password reset
		otpRepository.delete(resetOtp);

		return new ForgotPasswordResponse("Password reset successfully.");
	}

	// =========================================================
	// HELPERS
	// =========================================================

	private void createAndSendOtp(AdminAccount account, OtpPurpose purpose) {
		String otp = generateOtp();
		AdminPasswordResetOtp record = new AdminPasswordResetOtp();
		otpRepository.deleteByAdminIdAndPurpose(account.getId(), purpose);
		record.setId(UUID.randomUUID().toString());
		record.setAdminId(account.getId());
		record.setPurpose(purpose);
		record.setOtpHash(passwordHashes.hash(otp));
		record.setCreatedAt(LocalDateTime.now());
		record.setExpiresAt(LocalDateTime.now().plusMinutes(5));
		otpRepository.save(record);
		emailService.sendOtpEmail(account.getEmail(), otp);
	}
	private String generateOtp() {

		int otp = secureRandom.nextInt(1_000_000);

		return String.format("%06d", otp);
	}

	private AdminAuthResponse response(AdminAccount account) {
		String token = jwtService.generateToken(account.getId(), account.getEmail(), "ADMIN");
		return new AdminAuthResponse(account.getId(), account.getEmail(), "ADMIN", account.getCreatedAt(), token);
	}
}
