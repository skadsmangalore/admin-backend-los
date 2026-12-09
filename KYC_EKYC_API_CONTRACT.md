# KYC and eKYC Backend API Contract

Base URL: `/api`

All routes require an admin JWT in `Authorization: Bearer <token>`.

## Case workflow

| Method | Route | Purpose |
|---|---|---|
| POST | `/customers/{customerId}/kyc/cases` | Create an active KYC case |
| GET | `/customers/{customerId}/kyc/cases/current` | Read the active or latest case |
| GET | `/kyc/cases/{caseId}` | Read one case, subjects and requirement statuses |
| PATCH | `/kyc/cases/{caseId}/notes` | Save reviewer notes |
| POST | `/kyc/cases/{caseId}/submit` | Optional compatibility endpoint to move to `IN_REVIEW` |
| POST | `/kyc/cases/{caseId}/approve` | Validate all requirements, submit if needed, and approve |
| POST | `/kyc/cases/{caseId}/reject` | Reject with mandatory code and reason |
| POST | `/kyc/cases/{caseId}/reopen` | Reopen an active rejected case |

Create request:

```json
{"verificationMode":"HYBRID"}
```

All new cases use `HYBRID`. The request may send
`{"verificationMode":"HYBRID"}` or omit the request body; omission defaults to
`HYBRID`. New Manual-only, CKYC-only, and Aadhaar-eKYC-only cases are rejected.

CKYC is an optional lookup: its number is returned when available and remains
blank when unavailable. For an individual HYBRID case, all mandatory and uploaded
documents must be verified and the customer's Aadhaar OTP must be verified.
For an organisation HYBRID case, all mandatory and uploaded documents for the
legal entity and authorised signatories must be verified; every uploaded
beneficial-owner document must also be verified. Beneficial owners have no
seeded mandatory document types, so an owner with no uploads adds no document
requirement. At least one authorised signatory must be registered, and Aadhaar
OTP for **one** registered signatory must be verified. Other signatories do not
need OTP. Face verification is not required. A CKYC match alone does not
complete a hybrid case.

The seeded mandatory document rules still include a `Photo` document. That is
a manual document requirement, not a face-match result. Removing it requires
a separate document-rule change.

`KycCaseResponse.completedVia` reports the actual completed verification route:
`MANUAL`, `AADHAAR_EKYC`, `MANUAL_AND_AADHAAR_EKYC`, or `null` while incomplete.

Approve request:

```json
{
  "expectedVersion":3,
  "accountNumber":"000100000002"
}
```

The frontend can call `approve` directly while the case is `PENDING`. The
backend first validates that all mandatory documents are verified and that
Aadhaar OTP verification is complete. It records the `IN_REVIEW`
transition internally, approves the case, updates `LOS_CUSTOMERS.KYC_STATUS` to
`Verified`, creates the customer portal account using the selected LOS customer
ID and supplied account number, creates a single-use token valid for 30 minutes,
and queues the password-setup email to `LOS_CUSTOMERS.EMAIL` after the
transaction commits. The older `submit` endpoint remains available when a
separate submit/reviewer step is required. `accountNumber` is mandatory and is
stored in `LOS_CUSTOMER_PORTAL_ACCOUNT.ACCOUNT_NUMBER`.

After approval, `GET /customers/{customerId}/portal-onboarding` reports the
latest password-link email status (`QUEUED`, `SENT`, or `FAILED`) and link expiry.
If delivery fails, an authenticated staff user can call
`POST /customers/{customerId}/portal-onboarding/resend` to revoke the old link
and issue a new 30-minute token. Email delivery happens after the KYC approval
transaction commits, so approval alone does not prove the email was delivered.

Reject request:

```json
{
  "reasonCode":"DOCUMENT_MISMATCH",
  "reason":"Address does not match the submitted proof",
  "expectedVersion":3
}
```

## Organisation signatories

`POST /api/kyc/cases/{caseId}/signatories`

```json
{
  "fullName":"Rajesh Kumar",
  "designation":"Managing Director",
  "pan":"ABCDE1234F",
  "aadhaarLast4":"4521",
  "aadhaarReference":"provider-or-vault-reference",
  "mobile":"9988776655",
  "email":"rajesh@example.com"
}
```

Never send or store an OTP. Prefer a provider/vault reference over a full Aadhaar number.
`organisation.authorisedSignatory: "Yes"` in the customer payload is only a
Yes/No answer; it does not register a signatory for KYC. A key person is not
automatically an authorised signatory. Register at least one signatory through
this endpoint and use its returned `subjectId` for consent and Aadhaar OTP.

## Consent

`POST /kyc/cases/{caseId}/consents`

```json
{
  "subjectId":"SUB-...",
  "consentType":"CKYC_SEARCH",
  "consentTextVersion":"1.0",
  "consentEvidenceHash":"optional-sha256",
  "granted":true,
  "expiresAt":"2026-09-22T12:00:00"
}
```

Consent types: `CKYC_SEARCH`, `CKYC_DOWNLOAD`, `CKYC_UPLOAD`, `AADHAAR_OTP`, `FACE_CAPTURE`, `FACE_MATCH`.

## KYC documents

| Method | Route |
|---|---|
| POST multipart | `/kyc/cases/{caseId}/subjects/{subjectId}/documents` |
| GET | `/kyc/cases/{caseId}/subjects/{subjectId}/documents` |
| PATCH | `/kyc/cases/{caseId}/subjects/{subjectId}/documents/{documentId}/review` |

Multipart fields: `type`, optional `reference`, and `file`.

Review request:

```json
{"status":"Verified","remarks":"Document details matched"}
```

Rejected documents require remarks.

## CKYC provider routes

| Method | Route |
|---|---|
| POST | `/kyc/cases/{caseId}/ckyc/search` |
| POST | `/kyc/cases/{caseId}/ckyc/download` |
| POST | `/kyc/cases/{caseId}/ckyc/upload` |

Search request:

```json
{"subjectId":"SUB-...","consentId":"CON-...","idType":"PAN"}
```

Download request:

```json
{
  "subjectId":"SUB-...",
  "consentId":"CON-...",
  "ckycRecordId":"CK-..."
}
```

Upload request:

```json
{"subjectId":"SUB-...","consentId":"CON-..."}
```

## Aadhaar OTP provider routes

Request OTP:

`POST /kyc/cases/{caseId}/aadhaar/otp/request`

```json
{"subjectId":"SUB-...","consentId":"CON-..."}
```

Verify OTP:

`POST /kyc/cases/{caseId}/aadhaar/otp/verify`

```json
{"subjectId":"SUB-...","transactionId":"ADH-...","otp":"123456"}
```

The OTP is passed directly to the provider and is never persisted or logged.

## Optional legacy face-verification routes (not required for KYC approval)

Create session:

`POST /kyc/cases/{caseId}/face/session`

```json
{"subjectId":"SUB-...","consentId":"CON-..."}
```

Read status:

`GET /kyc/cases/{caseId}/face/status?subjectId=SUB-...`

These endpoints remain available for existing integrations but are not part of
the required HYBRID workflow. Do not call them to enable approval. The face
session requires a verified Aadhaar OTP. Status polling asks the
configured face provider for its signed/trusted result and stores scores,
timestamps, and the provider's stored-photo evidence reference. `MATCHED` is
accepted only with a nonblank evidence reference. The backend does not expose a
staff endpoint for self-declaring a face match. A provider adapter must
implement `FaceVerificationProvider.getVerificationResult` when installed.

## Provider readiness

The workflow, persistence, consent and manual document APIs work without an external provider. Aadhaar OTP calls return HTTP `503` with error code `KYC_PROVIDER_NOT_CONFIGURED` until an authorised provider adapter is installed. Optional CKYC and legacy face calls likewise need their own adapters if used.

## Important response codes

| Status | Meaning |
|---|---|
| 200/201 | Operation completed |
| 400 | Invalid request or field validation |
| 401/403 | Authentication or permission failure |
| 404 | Customer, case or subject not found |
| 409 | Invalid workflow state or incomplete requirements |
| 413 | Uploaded document exceeds limit |
| 502 | Configured provider/storage failed |
| 503 | Provider or storage is not configured/available |
