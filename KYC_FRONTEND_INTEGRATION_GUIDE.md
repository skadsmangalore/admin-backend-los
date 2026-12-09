# KYC/eKYC Frontend Integration Guide

This document explains how the LOS frontend must connect to the KYC/eKYC backend APIs.

## 1. API configuration

Development API host:

```text
https://develop.api.skadsmangalore.com
```

All KYC routes begin with `/api` and require an administrator JWT:

```http
Authorization: Bearer <admin-jwt>
```

Use JSON for normal requests:

```http
Content-Type: application/json
```

Do not use the administrator token for public customer password-setup APIs. Those APIs are outside the scope of this guide.

## 2. Required business flow

Every customer uses a `HYBRID` KYC case. CKYC is an optional lookup performed on request; it is not a KYC-completion route for a hybrid case.

The administrator must be able to:

1. Click **Get CKYC** to search for the customer's CKYC number.
2. Display and store the masked CKYC number when one is available.
3. Leave the CKYC number blank when no number is available.
4. Complete both manual document verification and Aadhaar eKYC.

The submission rule is:

```text
manual documents complete AND Aadhaar OTP verified
```

CKYC availability does not block submission and a CKYC match alone does not complete a hybrid KYC case. Both manual KYC and Aadhaar eKYC are mandatory.

For organisation cases, register at least one authorised signatory via
`POST /api/kyc/cases/{caseId}/signatories`. The backend requires verified
mandatory and uploaded documents for the entity and signatories, every
uploaded beneficial-owner document to be verified, and Aadhaar OTP verified
for **any one** registered signatory. A beneficial owner with no uploaded
documents does not block approval. `organisation.authorisedSignatory: "Yes"`
and `organisation.keyPersons` do not create a KYC signatory automatically.

## 3. Required UI

Do not show Manual/CKYC/eKYC/Hybrid mode-selection buttons. `HYBRID` is mandatory for every new case. When no case exists, show one **Start KYC Verification** button; clicking it creates the `HYBRID` case automatically.

After creation, display:

```text
Case Status: Pending
Case ID: KYC-...
CKYC Status: Not Started
CKYC Number: —

[ Get CKYC ]

[ KYC Documents ] [ eKYC ]
```

The **KYC Documents** tab is the manual route. The **eKYC** tab is the Aadhaar OTP route; no photo or face verification is required. Staff must complete both routes.
The seeded document rules still require a `Photo` document in manual KYC; this
is distinct from face matching. Do not remove it from the checklist unless
the bank changes the mandatory document rule.

The **Get CKYC** button remains separate. Do not call CKYC automatically on every React render or browser refresh because provider requests can have cost, consent, and rate-limit implications.

## 4. Frontend workflow

```text
Select customer
    |
    v
GET current KYC case
    |
    +-- Case found ------> Store caseId/subjectId and render its workflow
    |
    +-- No case found ---> Show Start KYC Verification
                              |
                              v
                      POST create HYBRID case
                              |
                              v
                    Optional Get CKYC lookup
                              |
                              v
                  Complete manual KYC
                              |
                              v
                  Complete Aadhaar eKYC
                              |
                              v
                    missingRequirements = []
                              |
                              v
                       Enable Approve KYC
                              |
                              v
                    POST approve directly
                              |
                              v
              Backend records review + approval
                              |
                              v
             Status VERIFIED + approval email
```

## 5. TypeScript data types

```typescript
export type KycVerificationMode =
  | "MANUAL"
  | "CKYC"
  | "AADHAAR_EKYC"
  | "HYBRID";

export type KycCaseStatus =
  | "PENDING"
  | "IN_REVIEW"
  | "VERIFIED"
  | "REJECTED";

export type KycCompletedVia =
  | "MANUAL"
  | "AADHAAR_EKYC"
  | "MANUAL_AND_AADHAAR_EKYC";

export interface KycSubject {
  subjectId: string;
  subjectType: string;
  sourceEntityId: string;
  displayName: string;
  designation?: string | null;
  status: string;
  version: number;
  manualDocumentsComplete: boolean;
  ckycStatus?: string | null;
  maskedCkycNumber?: string | null;
  aadhaarStatus?: string | null;
  faceStatus?: string | null;
}

export interface KycCase {
  caseId: string;
  customerId: string;
  customerType: string;
  status: KycCaseStatus;
  verificationMode: KycVerificationMode;
  completedVia?: KycCompletedVia | null;
  currentStage: string;
  active: boolean;
  reviewerNotes?: string | null;
  submittedAt?: string | null;
  submittedBy?: string | null;
  verifiedAt?: string | null;
  verifiedBy?: string | null;
  rejectedAt?: string | null;
  rejectedBy?: string | null;
  rejectionCode?: string | null;
  rejectionReason?: string | null;
  version: number;
  subjects: KycSubject[];
  missingRequirements: string[];
}
```

## 6. Read the current case first

Call this endpoint whenever the administrator selects a customer:

```http
GET /api/customers/{customerId}/kyc/cases/current
Authorization: Bearer <admin-jwt>
```

Example:

```http
GET https://develop.api.skadsmangalore.com/api/customers/C000381/kyc/cases/current
```

If the response is `200`, store:

```typescript
const caseId = response.caseId;
const subjectId = response.subjects[0].subjectId;
const version = response.version;
```

Do not create another case when one already exists. Attempting to create another active case returns HTTP `409`.

If the backend returns `404`, show the **Start KYC Verification** button.

## 7. Create a KYC case

Endpoint:

```http
POST /api/customers/{customerId}/kyc/cases
Authorization: Bearer <admin-jwt>
Content-Type: application/json
```

Request body (no user choice is shown):

```json
{
  "verificationMode": "HYBRID"
}
```

Successful creation returns HTTP `201` with a `KycCase` response. Store `caseId`, `subjects[0].subjectId`, `verificationMode`, `status`, and `version` in frontend state.

## 8. Suggested frontend API functions

Adapt the token-reading logic to the project's existing authentication code.

```typescript
const API_BASE_URL =
  import.meta.env.VITE_API_BASE_URL ??
  "https://develop.api.skadsmangalore.com";

async function kycRequest<T>(
  path: string,
  token: string,
  init: RequestInit = {},
): Promise<T> {
  const response = await fetch(`${API_BASE_URL}${path}`, {
    ...init,
    headers: {
      Authorization: `Bearer ${token}`,
      ...(init.body instanceof FormData
        ? {}
        : { "Content-Type": "application/json" }),
      ...init.headers,
    },
  });

  if (!response.ok) {
    const error = await response.json().catch(() => null);
    throw new Error(error?.message ?? `Request failed: ${response.status}`);
  }

  return response.json() as Promise<T>;
}

export function getCurrentKycCase(
  customerId: string,
  token: string,
): Promise<KycCase> {
  return kycRequest<KycCase>(
    `/api/customers/${encodeURIComponent(customerId)}/kyc/cases/current`,
    token,
  );
}

export function createKycCase(
  customerId: string,
  token: string,
): Promise<KycCase> {
  return kycRequest<KycCase>(
    `/api/customers/${encodeURIComponent(customerId)}/kyc/cases`,
    token,
    {
      method: "POST",
      body: JSON.stringify({ verificationMode: "HYBRID" }),
    },
  );
}

export function approveKycCase(
  caseId: string,
  version: number,
  accountNumber: string,
  token: string,
): Promise<KycCase> {
  return kycRequest<KycCase>(
    `/api/kyc/cases/${encodeURIComponent(caseId)}/approve`,
    token,
    {
      method: "POST",
      body: JSON.stringify({
        expectedVersion: version,
        accountNumber,
      }),
    },
  );
}
```

## 9. Manual KYC flow

Use this flow when the administrator uses the KYC Documents tab of the `HYBRID` case.

### 9.1 List subject documents

```http
GET /api/kyc/cases/{caseId}/subjects/{subjectId}/documents
Authorization: Bearer <admin-jwt>
```

### 9.2 Upload a missing document

```http
POST /api/kyc/cases/{caseId}/subjects/{subjectId}/documents
Authorization: Bearer <admin-jwt>
Content-Type: multipart/form-data
```

Multipart form fields:

| Field | Required | Value |
|---|---:|---|
| `type` | Yes | For example `PAN`, `Aadhaar`, `Address Proof` |
| `reference` | No | Document reference number |
| `file` | Yes | Selected file |

Do not manually set the multipart boundary header in JavaScript. The browser sets it when `FormData` is used.

### 9.3 Verify or reject a document

```http
PATCH /api/kyc/cases/{caseId}/subjects/{subjectId}/documents/{documentId}/review
Authorization: Bearer <admin-jwt>
Content-Type: application/json
```

Verify:

```json
{
  "status": "Verified",
  "remarks": "Document details matched"
}
```

Reject:

```json
{
  "status": "Rejected",
  "remarks": "The document is unclear"
}
```

Rejection remarks are mandatory.

Refresh the case after every review:

```http
GET /api/kyc/cases/{caseId}
```

Enable **Approve KYC** only when:

```typescript
kycCase.missingRequirements.length === 0
```

The backend remains the final authority and validates requirements again during approval.

## 10. CKYC flow

CKYC is an optional lookup for the `HYBRID` case. It enriches the customer with a CKYC number when available, but does not replace manual/eKYC verification.

An explicit customer consent must be captured before calling CKYC provider endpoints.

### 10.1 Capture consent

```http
POST /api/kyc/cases/{caseId}/consents
```

```json
{
  "subjectId": "SUB-...",
  "consentType": "CKYC_SEARCH",
  "consentTextVersion": "1.0",
  "granted": true
}
```

Store the returned `consentId`.

### 10.2 Search CKYC

```http
POST /api/kyc/cases/{caseId}/ckyc/search
```

```json
{
  "subjectId": "SUB-...",
  "consentId": "CON-...",
  "idType": "PAN"
}
```

Allowed `idType` values are `PAN` and `CKYC`.

When the backend reports `MATCHED`, display `maskedCkycNumber`. When it reports `NOT_FOUND`, `MISMATCH`, `PARTIAL_MATCH`, or no number, display `—`. In all cases the administrator must continue with both manual KYC and Aadhaar eKYC.

## 11. Aadhaar eKYC flow

Use this flow from the eKYC tab of the `HYBRID` case.

### 11.1 Capture Aadhaar OTP consent

```http
POST /api/kyc/cases/{caseId}/consents
```

```json
{
  "subjectId": "SUB-...",
  "consentType": "AADHAAR_OTP",
  "consentTextVersion": "1.0",
  "granted": true
}
```

### 11.2 Request OTP

```http
POST /api/kyc/cases/{caseId}/aadhaar/otp/request
```

```json
{
  "subjectId": "SUB-...",
  "consentId": "CON-..."
}
```

Store the returned provider transaction ID.

### 11.3 Verify OTP

```http
POST /api/kyc/cases/{caseId}/aadhaar/otp/verify
```

```json
{
  "subjectId": "SUB-...",
  "transactionId": "ADH-...",
  "otp": "123456"
}
```

Never store or log the OTP in the frontend or backend.

The Aadhaar eKYC route is complete when the backend returns `OTP_VERIFIED`.
Do not request face consent, start a face session, or wait for a face status.
The legacy face endpoints remain available but are not an approval requirement.

## 12. Approve or reject

### Approve

The frontend does not need a separate Submit button. A `PENDING` case can be
approved directly after `missingRequirements` becomes empty. The backend
records the review transition internally before completing approval.

```http
POST /api/kyc/cases/{caseId}/approve
```

```json
{
  "expectedVersion": 3,
  "accountNumber": "000100000002"
}
```

Successful result:

```json
{
  "status": "VERIFIED",
  "currentStage": "COMPLETE"
}
```

In the same transaction, the backend creates the portal account using the
selected LOS customer ID and supplied account number, then creates a single-use
password token. After the database transaction commits, it sends the 30-minute
password-setup email to `LOS_CUSTOMERS.EMAIL`. No separate portal-onboarding
button or API call is required from this frontend flow. SMTP failure is logged
and does not roll back the completed KYC approval and portal provisioning.

To show staff whether the email actually left the backend, call
`GET /api/customers/{customerId}/portal-onboarding` after approval. Its
`emailStatus` is `QUEUED`, `SENT`, or `FAILED`; it also returns `linkExpiresAt`.
If it is `FAILED`, show a retry action that calls
`POST /api/customers/{customerId}/portal-onboarding/resend`. Resend invalidates
the previous token and creates a fresh 30-minute link.

### Reject

```http
POST /api/kyc/cases/{caseId}/reject
```

```json
{
  "reasonCode": "DOCUMENT_MISMATCH",
  "reason": "Address does not match the submitted proof",
  "expectedVersion": 3
}
```

The reason code and reason are mandatory.

## 13. Button rules

| Button | Show or enable when |
|---|---|
| Start Verification | No KYC case was found |
| Get CKYC | A case exists, is editable, and CKYC consent can be captured |
| Verify/Reject Document | Case is editable and a document exists |
| Approve KYC | Case status is `PENDING` or `IN_REVIEW`, `missingRequirements` is empty, and an account number is present |
| Reject KYC | Case status is `PENDING` or `IN_REVIEW` |
| Reopen | Case status is `REJECTED` and case is still active |

Disable buttons while an API request is running to prevent duplicate requests.

## 14. Error handling

The backend returns errors in this general form:

```json
{
  "timestamp": "2026-09-23T11:51:46.8298566",
  "status": 409,
  "errorCode": "KYC_WORKFLOW_CONFLICT",
  "message": "An active KYC case already exists",
  "fieldErrors": []
}
```

Handle these response codes:

| HTTP status | Frontend action |
|---:|---|
| `400` | Display validation errors |
| `401` | Clear expired authentication and redirect to login |
| `403` | Display insufficient-permission message |
| `404` | For current-case lookup, show Start KYC Verification |
| `409` | Refresh the case and display the workflow conflict message |
| `413` | Inform the user that the document is too large |
| `502` | Display provider/storage operation failure |
| `503` | Display provider/storage not configured or unavailable |

For a `409` during case creation, call the current-case endpoint again instead of retrying case creation.

## 15. Provider availability warning

Manual document verification is implemented without an external identity provider.

Aadhaar OTP endpoints return HTTP `503` with error code `KYC_PROVIDER_NOT_CONFIGURED` until DevOps configures an authorised provider adapter. The frontend should display this backend message and must not simulate a successful OTP in production. Optional CKYC and legacy face endpoints require their own adapters if used.

## 16. Definition of done for frontend integration

The integration is complete when all of the following are true:

- Selecting a customer first loads the current backend KYC case.
- A Start KYC Verification button appears only when no case exists.
- Starting verification creates exactly one `HYBRID` backend case.
- The frontend stores and reuses `caseId` and `subjectId`.
- Document verification calls the backend instead of `Promise.resolve` mocks.
- Get CKYC calls the consent and provider endpoints and displays the number or a blank value.
- Both Manual KYC and Aadhaar eKYC are required.
- A CKYC match by itself does not enable approval.
- The UI displays `completedVia` from the backend response.
- There is no separate Submit button in the required UI.
- Approve calls `/api/kyc/cases/{caseId}/approve` directly.
- Successful approval changes the response to `VERIFIED`, provisions the portal account, and sends the 30-minute password-setup email.
- Reject calls the backend reject API.
- Refreshing the browser restores the workflow from the backend.
- No OTP, JWT, Aadhaar number, or other secret is logged.
