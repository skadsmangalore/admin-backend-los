package com.los.authService;

import com.los.authRequest.AdminForgotPasswordRequest;
import com.los.authRequest.AdminResetPasswordRequest;
import com.los.authRequest.AdminSigninRequest;
import com.los.authRequest.AdminSignupRequest;
import com.los.authRequest.AdminVerifyOtpRequest;
import com.los.authResponse.AdminAuthResponse;
import com.los.authResponse.AdminSignupResponse;
import com.los.authResponse.ForgotPasswordResponse;
import com.los.authResponse.VerifyOtpResponse;

public interface AdminAuthService {
    AdminSignupResponse signup(AdminSignupRequest request);
    AdminAuthResponse signin(AdminSigninRequest request);
    ForgotPasswordResponse forgotPassword(AdminForgotPasswordRequest request);
    ForgotPasswordResponse resendSignupOtp(AdminForgotPasswordRequest request);

    VerifyOtpResponse verifyOtp(AdminVerifyOtpRequest request);

    VerifyOtpResponse verifyPasswordResetOtp(AdminVerifyOtpRequest request);

    ForgotPasswordResponse resetPassword(AdminResetPasswordRequest request);
}
