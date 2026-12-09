# DigiLocker Aadhaar KYC setup

1. Apply [V33__kyc_digilocker_sessions.sql](../src/main/resources/db/migration/V33__kyc_digilocker_sessions.sql) to the LOS Oracle schema before starting the updated backend. Database migrations are not applied automatically in this project.
2. Configure the backend with the existing Sandbox API key and secret through SANDBOX_AADHAAR_API_KEY and SANDBOX_AADHAAR_API_SECRET. Set SANDBOX_AADHAAR_BASE_URL to the host matching those credentials: https://test-api.sandbox.co.in for test keys or https://api.sandbox.co.in for live keys.
3. Set SANDBOX_DIGILOCKER_ENABLED=true and SANDBOX_DIGILOCKER_REDIRECT_URL=https://develop.skadsmangalore.com/. Keep credentials on the backend.
4. Confirm Sandbox has enabled DigiLocker KYC for the account and accepts the HTTPS return URL.

In KYC & eKYC, select the person, start DigiLocker, open the returned link, complete login and Aadhaar document consent there, then return to the original LOS tab and select Check DigiLocker result. LOS compares the UIDAI-issued Aadhaar number with the selected person's stored Aadhaar number. A mismatch requires manual review.

The integration has passed local provider, KYC, and frontend build checks. A complete Sandbox account test and Oracle deployment check remain.
