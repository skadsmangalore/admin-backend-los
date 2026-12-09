package com.los.kycServiceImpl;

import com.los.kycController.KycController;
import com.los.kycService.KycService;
import com.los.kycService.DigilockerKycService;
import com.los.kycResponse.KycProviderResponse;
import com.los.kycResponse.KycDigilockerResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockMakers;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.LocalDateTime;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class KycAadhaarEndpointTest {
    private KycService service;
    private DigilockerKycService digilocker;
    private MockMvc mvc;

    @BeforeEach
    void setup() {
        service = mock(KycService.class, withSettings().mockMaker(MockMakers.SUBCLASS));
        digilocker = mock(DigilockerKycService.class, withSettings().mockMaker(MockMakers.SUBCLASS));
        mvc = MockMvcBuilders.standaloneSetup(new KycController(service, digilocker))
                .setMessageConverters(new org.springframework.http.converter.json.MappingJackson2HttpMessageConverter(
                        new com.fasterxml.jackson.databind.ObjectMapper().findAndRegisterModules()))
                .build();
    }

    @Test
    void startsDigilockerSessionForSelectedSubject() throws Exception {
        when(digilocker.start(eq("KYC-1"), eq("SUB-1"), anyString()))
            .thenReturn(new KycDigilockerResponse("DIG-1", "SUB-1", "CREATED", "https://digilocker.meripehchaan.gov.in/start"));

        mvc.perform(post("/api/kyc/cases/KYC-1/digilocker/sessions")
                .contentType(MediaType.APPLICATION_JSON).content("{\"subjectId\":\"SUB-1\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("CREATED"))
            .andExpect(jsonPath("$.authorizationUrl").value("https://digilocker.meripehchaan.gov.in/start"));

        verify(digilocker).start(eq("KYC-1"), eq("SUB-1"), anyString());
    }

    @Test
    void removedDigilockerEndpointsAreNotAvailable() throws Exception {
        for (String operation : new String[]{"session", "result"}) {
            mvc.perform(post("/api/kyc/cases/KYC-1/digilocker/" + operation)
                            .contentType(MediaType.APPLICATION_JSON).content("{}"))
                    .andExpect(status().isNotFound());
        }
        verifyNoInteractions(service);
    }

    @Test
    void directOtpRequestPreservesConsent() throws Exception {
        when(service.requestAadhaarOtp(eq("KYC-1"), any(), anyString())).thenReturn(
                new KycProviderResponse("AADHAAR_OTP_REQUEST", "OTP_REQUESTED", "ADH-1",
                        "provider-ref-1", null, LocalDateTime.now().plusMinutes(5)));
        mvc.perform(post("/api/kyc/cases/KYC-1/aadhaar/otp/request")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"subjectId\":\"SUB-1\",\"consentId\":\"CON-1\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("OTP_REQUESTED"));
        verify(service).requestAadhaarOtp(eq("KYC-1"),
                argThat(request -> "SUB-1".equals(request.subjectId()) && "CON-1".equals(request.consentId())),
                anyString());
    }

    @Test
    void directOtpVerificationPreservesTransaction() throws Exception {
        when(service.verifyAadhaarOtp(eq("KYC-1"), any(), anyString())).thenReturn(
                new KycProviderResponse("AADHAAR_OTP_VERIFY", "OTP_VERIFIED", "ADH-1",
                        "provider-ref-1", null, LocalDateTime.now().plusMinutes(5)));
        mvc.perform(post("/api/kyc/cases/KYC-1/aadhaar/otp/verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"subjectId\":\"SUB-1\",\"transactionId\":\"ADH-1\",\"otp\":\"123456\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("OTP_VERIFIED"));
        verify(service).verifyAadhaarOtp(eq("KYC-1"),
                argThat(request -> "SUB-1".equals(request.subjectId())
                        && "ADH-1".equals(request.transactionId()) && "123456".equals(request.otp())),
                anyString());
    }

    @Test
    void invalidOtpIsRejectedBeforeCallingService() throws Exception {
        mvc.perform(post("/api/kyc/cases/KYC-1/aadhaar/otp/verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"subjectId\":\"SUB-1\",\"transactionId\":\"ADH-1\",\"otp\":\"bad\"}"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(service);
    }
}
