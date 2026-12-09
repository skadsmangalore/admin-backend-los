package com.los.authServiceImpl;

import com.los.authEntity.*;
import com.los.authException.*;
import com.los.authRepository.*;
import com.los.authRequest.*;
import com.los.authService.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.MockMakers;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import java.time.LocalDateTime;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class AdminAuthServiceImplTest {
    private AdminAccountRepository accounts;
    private AdminPasswordResetOtpRepository otps;
    private EmailService email;
    private final PasswordHashService hashes = new PasswordHashService();
    private AdminAuthServiceImpl service;
    private AdminAccount account;

    @BeforeEach
    void setup() {
        accounts = mock(AdminAccountRepository.class, withSettings().mockMaker(MockMakers.SUBCLASS));
        otps = mock(AdminPasswordResetOtpRepository.class, withSettings().mockMaker(MockMakers.SUBCLASS));
        email = mock(EmailService.class, withSettings().mockMaker(MockMakers.SUBCLASS));
        service = new AdminAuthServiceImpl(accounts, otps, hashes, email, null);
        account = new AdminAccount();
        account.setId("admin-1");
        account.setEmail("admin@example.com");
        account.setEmailVerified(false);
        account.setPasswordHash(new BCryptPasswordEncoder().encode("OldPassword@123"));
        when(accounts.findByEmailIgnoreCase(account.getEmail())).thenReturn(Optional.of(account));
    }

    private AdminPasswordResetOtp otp(OtpPurpose purpose, boolean verified) {
        AdminPasswordResetOtp record = new AdminPasswordResetOtp();
        record.setId("otp-1");
        record.setAdminId(account.getId());
        record.setPurpose(purpose);
        record.setOtpHash(hashes.hash("123456"));
        record.setExpiresAt(LocalDateTime.now().plusMinutes(5));
        if (verified) record.setVerifiedAt(LocalDateTime.now());
        when(otps.findTopByAdminIdAndPurposeOrderByCreatedAtDesc(account.getId(), purpose))
                .thenReturn(Optional.of(record));
        return record;
    }

    @Test
    void forgotPasswordCreatesHashedResetOtpAndPreservesSignupPurpose() {
        service.forgotPassword(new AdminForgotPasswordRequest(" ADMIN@example.com "));
        ArgumentCaptor<AdminPasswordResetOtp> saved = ArgumentCaptor.forClass(AdminPasswordResetOtp.class);
        ArgumentCaptor<String> sent = ArgumentCaptor.forClass(String.class);
        verify(otps).save(saved.capture());
        verify(email).sendOtpEmail(eq(account.getEmail()), sent.capture());
        assertEquals(OtpPurpose.PASSWORD_RESET, saved.getValue().getPurpose());
        assertTrue(sent.getValue().matches("[0-9]{6}"));
        assertTrue(hashes.matches(sent.getValue(), saved.getValue().getOtpHash()));
        assertNull(saved.getValue().getVerifiedAt());
        verify(otps).deleteByAdminIdAndPurpose(account.getId(), OtpPurpose.PASSWORD_RESET);
        verify(otps, never()).deleteByAdminIdAndPurpose(anyString(), eq(OtpPurpose.SIGNUP));
    }

    @Test
    void unknownEmailReturnsSameMessageWithoutSendingEmail() {
        String unknown = service.forgotPassword(new AdminForgotPasswordRequest("unknown@example.com")).message();
        verifyNoInteractions(email, otps);
        String known = service.forgotPassword(new AdminForgotPasswordRequest(account.getEmail())).message();
        assertEquals(known, unknown);
    }

    @Test
    void resetVerificationDoesNotVerifySignupEmail() {
        AdminPasswordResetOtp record = otp(OtpPurpose.PASSWORD_RESET, false);
        assertTrue(service.verifyPasswordResetOtp(new AdminVerifyOtpRequest(account.getEmail(), "123456")).verified());
        assertNotNull(record.getVerifiedAt());
        assertFalse(account.getEmailVerified());
        verify(accounts, never()).save(any());
    }

    @Test
    void signupVerificationStillVerifiesEmail() {
        otp(OtpPurpose.SIGNUP, false);
        service.verifyOtp(new AdminVerifyOtpRequest(account.getEmail(), "123456"));
        assertTrue(account.getEmailVerified());
        verify(accounts).save(account);
    }

    @Test
    void signupOtpCannotAuthorizePasswordReset() {
        AdminPasswordResetOtp signup = otp(OtpPurpose.SIGNUP, true);
        assertThrows(InvalidOtpException.class, () -> service.resetPassword(
                new AdminResetPasswordRequest(account.getEmail(), "123456", "NewPassword@123")));
        assertThrows(InvalidOtpException.class, () -> service.verifyPasswordResetOtp(
                new AdminVerifyOtpRequest(account.getEmail(), "123456")));
        verify(accounts, never()).save(any());
        verify(otps, never()).delete(signup);
    }

    @Test
    void unverifiedOtpCannotResetPassword() {
        otp(OtpPurpose.PASSWORD_RESET, false);
        assertThrows(InvalidOtpException.class, () -> service.resetPassword(
                new AdminResetPasswordRequest(account.getEmail(), "123456", "NewPassword@123")));
        verify(accounts, never()).save(any());
        verify(otps, never()).delete(any());
    }

    @Test
    void expiredOtpCannotVerifyOrReset() {
        AdminPasswordResetOtp record = otp(OtpPurpose.PASSWORD_RESET, true);
        record.setExpiresAt(LocalDateTime.now().minusSeconds(1));
        assertThrows(OtpExpiredException.class, () -> service.verifyPasswordResetOtp(
                new AdminVerifyOtpRequest(account.getEmail(), "123456")));
        assertThrows(OtpExpiredException.class, () -> service.resetPassword(
                new AdminResetPasswordRequest(account.getEmail(), "123456", "NewPassword@123")));
        verify(accounts, never()).save(any());
    }

    @Test
    void wrongOtpCannotVerifyOrReset() {
        AdminPasswordResetOtp record = otp(OtpPurpose.PASSWORD_RESET, false);
        assertThrows(InvalidOtpException.class, () -> service.verifyPasswordResetOtp(
                new AdminVerifyOtpRequest(account.getEmail(), "654321")));
        assertNull(record.getVerifiedAt());
        record.setVerifiedAt(LocalDateTime.now());
        assertThrows(InvalidOtpException.class, () -> service.resetPassword(
                new AdminResetPasswordRequest(account.getEmail(), "654321", "NewPassword@123")));
        verify(accounts, never()).save(any());
    }

    @Test
    void resetStoresNewPasswordHashAndConsumesOtp() {
        AdminPasswordResetOtp record = otp(OtpPurpose.PASSWORD_RESET, true);
        service.resetPassword(new AdminResetPasswordRequest(account.getEmail(), "123456", "NewPassword@123"));
        BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();
        assertTrue(encoder.matches("NewPassword@123", account.getPasswordHash()));
        assertFalse(encoder.matches("OldPassword@123", account.getPasswordHash()));
        assertFalse(account.getEmailVerified());
        verify(accounts).save(account);
        verify(otps).delete(record);
    }

    @Test
    void nullEmailVerificationCannotSignIn() {
        account.setEmailVerified(null);
        assertThrows(InvalidCredentialsException.class, () -> service.signin(
                new AdminSigninRequest(account.getEmail(), "OldPassword@123")));
        verify(accounts, never()).save(any());
    }
}
