# Customer portal onboarding API

The LOS does not generate real CBS customer IDs or bank account numbers. After KYC is verified and the CBS returns those values, an authenticated admin/integration client starts portal onboarding.

## 1. Start onboarding and send the 30-minute link

`POST /api/customers/{losCustomerId}/portal-onboarding`

Authorization: admin bearer token

```json
{
  "cbsCustomerId": "A-0002",
  "accountNumber": "000100000002",
  "loginEmail": "customer@example.com"
}
```

`loginEmail` is optional; the customer's registered email is used when omitted. The customer must have `KYC_STATUS = 'Verified'`.

The raw setup token is sent only by email. Oracle stores its SHA-256 hash. The API response masks the email and account number.

## 2. Validate the link

`POST /api/customer-onboarding/password-setup/validate`

No bearer token is required.

```json
{
  "token": "token-from-the-email-link",
  "customerId": "A-0002"
}
```

The link is valid only while the token is unused, not revoked, and before `EXPIRES_AT`.

## 3. Set the password

`POST /api/customer-onboarding/password-setup/complete`

No bearer token is required.

```json
{
  "token": "token-from-the-email-link",
  "customerId": "A-0002",
  "newPassword": "Secure@123",
  "confirmPassword": "Secure@123"
}
```

The operation locks the token row, hashes the password using PBKDF2-HMAC-SHA256, marks the token used, and activates the portal account in one transaction.

## 4. Resend an expired or failed email

`POST /api/customers/{losCustomerId}/portal-onboarding/resend`

Authorization: admin bearer token

All previous unused links are revoked and a new 30-minute link is generated.

## Configuration

```text
CUSTOMER_PASSWORD_SETUP_URL=https://develop.api.staff.neralakattecabank.com/set-password
CUSTOMER_PASSWORD_TOKEN_EXPIRY_MINUTES=30
```

The URL should be changed to the customer-facing frontend page if the API hostname does not serve that page.
