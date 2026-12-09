package com.los.authController;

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
import com.los.audit.AuditRequestInterceptor;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth/admin")
public class AdminAuthController {
    private final AdminAuthService authService;

    public AdminAuthController(AdminAuthService authService) { this.authService = authService; }

    @PostMapping("/signup")
    public ResponseEntity<AdminSignupResponse> signup(@Valid @RequestBody AdminSignupRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(authService.signup(request));
    }

    @PostMapping("/signin")
    public AdminAuthResponse signin(@Valid @RequestBody AdminSigninRequest request, HttpServletRequest servletRequest) {
        AdminAuthResponse result = authService.signin(request);
        servletRequest.setAttribute(AuditRequestInterceptor.AUTH_ACTOR_ID, result.id());
        servletRequest.setAttribute(AuditRequestInterceptor.AUTH_ACTOR_NAME, result.email());
        return result;
    }

    @PostMapping("/signup/resend-otp")
    public ForgotPasswordResponse resendSignupOtp(
            @Valid @RequestBody AdminForgotPasswordRequest request) {
        return authService.resendSignupOtp(request);
    }
    
    // FORGOT PASSWORD
    @PostMapping("/forgot-password")
    public ForgotPasswordResponse forgotPassword(
            @Valid @RequestBody AdminForgotPasswordRequest request) {

        return authService.forgotPassword(request);
    }

    // VERIFY OTP
    @PostMapping("/verify-otp")
    public VerifyOtpResponse verifyOtp(
            @Valid @RequestBody AdminVerifyOtpRequest request) {

        return authService.verifyOtp(request);
    }

    @PostMapping("/forgot-password/verify-otp")
    public VerifyOtpResponse verifyPasswordResetOtp(
            @Valid @RequestBody AdminVerifyOtpRequest request) {
        return authService.verifyPasswordResetOtp(request);
    }

    // RESET PASSWORD
    @PostMapping("/reset-password")
    public ForgotPasswordResponse resetPassword(
            @Valid @RequestBody AdminResetPasswordRequest request) {

        return authService.resetPassword(request);
    }
}
