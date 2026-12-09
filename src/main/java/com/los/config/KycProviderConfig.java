package com.los.config;

import com.los.kycProvider.AadhaarEkycProvider;
import com.los.kycProvider.DigilockerProvider;
import com.los.kycProvider.CkycProvider;
import com.los.kycProvider.SandboxAadhaarEkycProvider;
import com.los.kycProvider.SandboxDigilockerProvider;
import com.los.kycProvider.FaceVerificationProvider;
import com.los.kycProvider.UnconfiguredAadhaarEkycProvider;
import com.los.kycProvider.UnconfiguredCkycProvider;
import com.los.kycProvider.UnconfiguredFaceVerificationProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.web.client.RestClient;

/**
 * Safe defaults used until an authorised CKYC/Aadhaar/face provider adapter is installed.
 * A real provider bean automatically replaces its matching fallback.
 */
@Configuration
public class KycProviderConfig {
	@Bean
	@ConditionalOnMissingBean(CkycProvider.class)
	CkycProvider ckycProvider() {
		return new UnconfiguredCkycProvider();
	}

	@Bean
	@ConditionalOnMissingBean(AadhaarEkycProvider.class)
	AadhaarEkycProvider aadhaarEkycProvider(
			ObjectProvider<RestClient.Builder> builderProvider,
			@Value("${SANDBOX_AADHAAR_ENABLED:false}") boolean enabled,
			@Value("${SANDBOX_AADHAAR_API_KEY:}") String apiKey,
			@Value("${SANDBOX_AADHAAR_API_SECRET:}") String apiSecret,
			@Value("${SANDBOX_AADHAAR_BASE_URL:https://test-api.sandbox.co.in}") String baseUrl) {
		return enabled
				? new SandboxAadhaarEkycProvider(
						builderProvider.getIfAvailable(RestClient::builder), baseUrl, apiKey, apiSecret)
				: new UnconfiguredAadhaarEkycProvider();
	}

	@Bean
	@ConditionalOnMissingBean(DigilockerProvider.class)
	DigilockerProvider digilockerProvider(
			ObjectProvider<RestClient.Builder> builderProvider,
			@Value("${SANDBOX_DIGILOCKER_ENABLED:false}") boolean enabled,
			@Value("${SANDBOX_AADHAAR_API_KEY:}") String apiKey,
			@Value("${SANDBOX_AADHAAR_API_SECRET:}") String apiSecret,
			@Value("${SANDBOX_AADHAAR_BASE_URL:https://test-api.sandbox.co.in}") String baseUrl,
			@Value("${SANDBOX_DIGILOCKER_REDIRECT_URL:https://develop.skadsmangalore.com/}") String redirectUrl) {
		return new SandboxDigilockerProvider(builderProvider.getIfAvailable(RestClient::builder),
				baseUrl, apiKey, apiSecret, redirectUrl, enabled);
	}

	@Bean
	@ConditionalOnMissingBean(FaceVerificationProvider.class)
	FaceVerificationProvider faceVerificationProvider() {
		return new UnconfiguredFaceVerificationProvider();
	}
}
