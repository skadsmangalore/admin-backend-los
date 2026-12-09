# Aadhaar OTP sandbox: backend and DevOps responsibilities

## In one sentence

The **backend** must connect our existing KYC OTP endpoints to the bank's
authorised Aadhaar sandbox; **DevOps** must provide secure access and deploy
that connection. Neither team can complete this without the sandbox provider's
API documentation and access arrangements.

## Current status

- LOS already has staff endpoints to record consent, request an OTP, and
  verify an OTP. It stores transaction status, expiry, attempts, and audit
  metadata; it does not store the OTP.
- Backend request safety checks exist: 60 seconds between OTP requests, at
  most five requests per hour per case/subject, a maximum of five verification
  attempts per transaction, and rejection of expired or superseded requests.
- The Sandbox direct Aadhaar OTP adapter is installed. It requires backend
  `SANDBOX_AADHAAR_ENABLED`, `SANDBOX_AADHAAR_API_KEY`,
  `SANDBOX_AADHAAR_API_SECRET`, and `SANDBOX_AADHAAR_BASE_URL` configuration.
- On 23 October 2026, provider logs showed successful OTP requests followed
  by HTTP 503 verification failures. Sandbox's current documentation marks
  the direct OKYC endpoints discontinued:
  https://developer.sandbox.co.in/api-reference/kyc/aadhaar/endpoints/verify_otp
  Obtain written confirmation of a supported direct Aadhaar OTP contract
  from Sandbox before relying on this integration. A subscription or key
  change does not establish that the endpoint is supported.
- DigiLocker routes, provider and frontend SDK integration have been removed
  at the project owner's request. Existing KYC transactions and audit records
  are preserved; legacy pending sessions cannot be submitted as direct OTPs.
- Provider failures remain HTTP 502 from LOS with a safe error message.
  Verification and authentication failures now have operation-specific
  messages. No failure marks Aadhaar or KYC as verified.
- OTP alone is not enough to approve HYBRID KYC. Required documents must also
  be verified; live-face verification is not required.
- No new Oracle OTP table is needed for the existing transaction fields.

## What the backend developer will do

1. Obtain the chosen provider's **sandbox** send-OTP and verify-OTP API
   contract, including success, rejection, expiry, and error examples.
2. Implement a Spring `AadhaarEkycProvider` adapter that calls the sandbox
   through a server-to-server connection. Map provider transaction IDs,
   expiry, masked destination, verified status, and identity reference to the
   existing LOS API responses and database records.
3. Read provider URL and credentials from deployment configuration/secrets;
   do not hardcode them in Java or `application.properties`.
4. Validate provider responses, handle timeouts/failures safely, and ensure
   OTP and full Aadhaar details are not logged. Keep the unconfigured fallback
   when no authorised adapter/configuration is available.
5. Add adapter tests and run end-to-end sandbox tests with approved test
   identities. A fake/demo OTP must never mark a real customer Verified.

## What DevOps will do

1. Identify the bank's authorised Aadhaar OTP sandbox/provider contact and
   give the backend developer its API documentation or Postman collection.
2. Arrange sandbox access: account/tenant, test identifiers, test-OTP method,
   and any provider registration or approval required for the bank.
3. Confirm sandbox endpoint, outbound network route, DNS/TLS, IP allowlisting,
   certificates/mTLS, and any callback/webhook reachability required by the
   provider's contract.
4. Put API keys, client secrets, certificates, and passwords into a secret
   manager or protected deployment environment. Do not put them in Git,
   screenshots, tickets, or this chat. Exact environment-variable names will
   be agreed after the provider contract is known.
5. Deploy the backend build **containing the provider adapter** and inject
   the sandbox configuration. Changing `.env` on an older JAR alone cannot
   install an adapter.
6. Coordinate a sandbox smoke test and inspect backend logs for safe errors
   without exposing OTPs, Aadhaar numbers, or provider secrets.

## First question for the manager/integration owner

> Which authorised Aadhaar OTP sandbox does the bank use, and who can give us
> its send-OTP/verify-OTP API documentation and test access?

## How we will know the integration works

1. With valid consent and a test identity, `POST
   /api/kyc/cases/{caseId}/aadhaar/otp/request` returns `OTP_REQUESTED` and
   a transaction ID instead of `503`.
2. The provider's approved test OTP sent to `POST
   /api/kyc/cases/{caseId}/aadhaar/otp/verify` returns `OTP_VERIFIED`.
3. A wrong, expired, superseded, or over-limit OTP cannot become Verified.
4. The case remains unapprovable until required documents are verified as
   well. Face verification is not required. Only then can approval start the
   password email.

Related frontend flow: `KYC_EKYC_FRONTEND_HANDOFF.md`.
