# Aadhaar OTP sandbox integration: information needed

## Current backend state

- Staff APIs already exist: `POST /api/kyc/cases/{caseId}/consents`,
  `POST /api/kyc/cases/{caseId}/aadhaar/otp/request`, and
  `POST /api/kyc/cases/{caseId}/aadhaar/otp/verify`.
- The backend stores consent and OTP transaction metadata, not the OTP itself.
  It has a 60-second request cooldown, a five-requests-per-hour limit per
  case/subject, five verification attempts per transaction, and expiry checks.
- A real provider bean implementing `AadhaarEkycProvider` is **not installed**.
  The fallback returns `503 KYC_PROVIDER_NOT_CONFIGURED`. There is no magic
  `.env` value that turns the fallback into a working provider.
- Do **not** use a fixed/demo OTP or mark OTP verified without a trusted
  provider response. OTP alone is insufficient to approve HYBRID KYC: manual
  documents must also pass; face verification is not required.

## Ask the bank's integration owner / authorised provider

1. Provider name and whether this is a direct authorised integration or an
   authorised partner's sandbox. Confirm which party is responsible for
   Aadhaar OTP/e-KYC authentication.
2. Sandbox API specification or Postman collection, with request and response
   schemas for **request OTP** and **verify OTP** (including error responses).
3. Sandbox base URL, authentication method, certificate/mTLS requirements,
   signing/encryption requirements, and IP allowlisting procedure.
4. Test identifiers and the provider's documented test-OTP method. Send
   sensitive test identities and credentials through an approved secret
   channel, not in chat, source code, or Git.
5. Meaning of the provider transaction ID, expiry timestamp/timezone,
   verification-success indicator, and returned UID/token reference. Clarify
   whether OTP requests can be retried and how the provider rate-limits them.
6. Approved consent text/version and any retention, masking, audit, and
   webhook/callback requirements for this integration.

## Work once the contract is supplied

1. Implement a Spring bean for `AadhaarEkycProvider` that maps the provider's
   sandbox request/response to the existing `OtpRequestResult` and
   `OtpVerifyResult`. Keep credentials in deployment secrets.
2. Add adapter tests for success, wrong OTP, expiry, throttling, transport
   failure, invalid/signed response, and safe logging; then test end to end
   with the provider's *test identities only*.
3. Keep the unconfigured fallback active until the real adapter and sandbox
   credentials are present. Do not enable real-customer approval using a mock
   provider.

No Oracle schema change is required for the existing OTP transaction metadata.
Additional fields/migrations, if any, depend on the chosen provider contract.
