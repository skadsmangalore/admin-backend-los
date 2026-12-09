# KYC + eKYC: manager explanation and frontend handoff

## What to tell the manager

For each customer, staff must complete **two checks**:

1. **Document KYC:** Open the customer's required documents and mark each one Verified.
2. **eKYC:** Verify the customer's Aadhaar OTP. No live photo or face check is required.

For an **organisation**, the Aadhaar OTP belongs to one registered authorised
signatory, not the legal entity or every beneficial owner. Register at least
one signatory through `POST /api/kyc/cases/{caseId}/signatories`; the Yes/No
`organisation.authorisedSignatory` customer field and the `keyPersons` list do
not register a KYC signatory. Verify all required and uploaded entity/signatory
documents, and verify every beneficial-owner document that was uploaded. A
beneficial owner with no uploads has no document to review. OTP from any one
registered signatory completes the organisation eKYC gate.

This removes the **face-matching step**, not the existing manual-document
rules. The seeded `LOS_KYC_DOCUMENT_RULE` rows still require a `Photo` document
for an individual customer and an authorised signatory. If the bank also wants
to remove that document requirement, it needs a separate rule change.

The **Approve KYC** button becomes available only after both checks succeed.
Staff provide the account number when they approve. The backend then sets KYC
to Verified, creates a one-time password link valid for 30 minutes, and sends
that link to the email saved in `LOS_CUSTOMERS.EMAIL`. The customer opens the
link and sets a password.

There is **no Manual/eKYC/Hybrid selection button**: every new case uses HYBRID,
which means both checks. There is **no separate Submit button** in this UI.
An optional **Get CKYC** button may look up a CKYC number, but a missing number
does not stop the two required checks.

The account number must come from the bank's account-opening/CBS process or an
authorized staff entry. This KYC backend does not generate account numbers.

## Frontend: screens and actions

All staff requests below use `Authorization: Bearer <admin JWT>` and the `/api`
prefix. Use the actual LOS customer ID, for example `C000381`.

### API calls in order (individual customer)

| Step | API | Purpose / what the frontend does next |
|---|---|---|
| 1 | `GET /api/customers/{customerId}` | Load the selected customer's identity and email. The ID in the URL is the LOS ID, e.g. `C000381`. |
| 2 | `GET /api/customers/{customerId}/kyc/cases/current` | Resume an existing case. If this returns 404, go to step 3; otherwise save `caseId`, `version`, and the `CUSTOMER` `subjectId` from `subjects[]`. |
| 3 (only on 404) | `POST /api/customers/{customerId}/kyc/cases` | Create one HYBRID case using `{"verificationMode":"HYBRID"}`. Do not create a second active case. |
| 4 | `GET /api/kyc/cases/{caseId}/subjects/{subjectId}/documents` | Display the documents linked to this case and each document's status. |
| 5 (if missing) | `POST /api/kyc/cases/{caseId}/subjects/{subjectId}/documents` | Upload a document as multipart `type`, `file`, and optional `reference`. The document type must match the configured mandatory rule. |
| 6 | `GET /api/customers/{customerId}/documents/{documentId}/content` | Open the actual file for staff inspection. |
| 7 (repeat per required document) | `PATCH /api/kyc/cases/{caseId}/subjects/{subjectId}/documents/{documentId}/review` | Send `{"status":"Verified"}` after review; use `Rejected` plus a reason if invalid. Repeat steps 4–7 until all required documents are Verified. |
| 8 | `POST /api/kyc/cases/{caseId}/consents` | Record the customer's `AADHAAR_OTP` consent. Save the returned `consentId`. |
| 9 | `POST /api/kyc/cases/{caseId}/aadhaar/otp/request` | Ask the configured Aadhaar provider to send OTP; save the returned `transactionId`. |
| 10 | `POST /api/kyc/cases/{caseId}/aadhaar/otp/verify` | Submit the customer's six-digit OTP and continue only on `OTP_VERIFIED`. |
| 11 | `GET /api/kyc/cases/{caseId}` | Refresh `subjects[]`, `missingRequirements`, and `version`. Enable Approve KYC only if `missingRequirements` is empty and an account number is ready. Do not call face endpoints. |
| 12 | `POST /api/kyc/cases/{caseId}/approve` | Send `{"expectedVersion":3,"accountNumber":"000100000002"}` (use the actual latest version/account number). The backend marks KYC Verified and **automatically** starts portal onboarding. Do not call a separate onboarding-start API. |
| 13 | `GET /api/customers/{customerId}/portal-onboarding` | Show whether the password-setup email is `QUEUED`, `SENT`, or `FAILED`. Approval does not prove delivery. |
| 14 (only if needed) | `POST /api/customers/{customerId}/portal-onboarding/resend` | If email delivery failed or the link expired, issue a fresh one-time link. No body. |
| 15 (customer page) | `POST /api/customer-onboarding/password-setup/validate` | Public page checks the email link's `token` and `custId`. This does not need a staff JWT. |
| 16 (customer page) | `POST /api/customer-onboarding/password-setup/complete` | Customer sets their password; the token becomes unusable and portal account becomes `ACTIVE`. This does not need a staff JWT. |

Steps 8–10 cannot complete until an authorised Aadhaar OTP provider adapter is
configured. Do not display a demo OTP or fabricate a successful verification.

**Current frontend implementation needs replacement, not just a hidden camera:**
`src/screens/KYC-eKYC/KycApi.ts` still uses `Promise.resolve` for document
review, a fixed demo OTP (`123456`), and a simulated face result.
`KYC.tsx` currently enables approval for rejected customers using a local
document/photo check and directly changes customer KYC status; it does not
use the backend case's `missingRequirements` or the case approval endpoint.
Replace those paths with the case, document-review, OTP, and approval APIs in
the table above. In `EkycTab.tsx`, remove the camera/photo step and use the
backend `OTP_VERIFIED` status. Never treat the demo OTP or locally changed
document status as a real verification result.

| Screen/action | Frontend behavior | Backend call |
|---|---|---|
| Open customer | Display customer details and email. | `GET /api/customers/{customerId}` |
| Open KYC page | Load current case. On 404 only, create a HYBRID case. Save `caseId`, `version`, and the customer's `subjectId` from `subjects[]`. Do not create a second active case. | `GET /api/customers/{customerId}/kyc/cases/current`; if absent, `POST /api/customers/{customerId}/kyc/cases` with `{"verificationMode":"HYBRID"}` |
| KYC tab | Display the case's documents and their backend statuses. | `GET /api/kyc/cases/{caseId}/subjects/{subjectId}/documents` |
| Upload missing document | Send multipart fields `type`, `file`, and optional `reference`. Use the case-specific route so the document is linked to this case. | `POST /api/kyc/cases/{caseId}/subjects/{subjectId}/documents` |
| View document | Show the actual stored file. | `GET /api/customers/{customerId}/documents/{documentId}/content` |
| Verify document | Mark Verified only after staff review. Rejected documents require a reason in `remarks`; there is no general reviewer-notes form in this flow. | `PATCH /api/kyc/cases/{caseId}/subjects/{subjectId}/documents/{documentId}/review` |
| eKYC tab: consent | Capture explicit Aadhaar OTP consent. Save returned `consentId`. | `POST /api/kyc/cases/{caseId}/consents` |
| Send OTP | Save returned `transactionId`. Display only the masked destination supplied by the backend. | `POST /api/kyc/cases/{caseId}/aadhaar/otp/request` |
| Verify OTP | Send the entered OTP. Continue only if backend status is `OTP_VERIFIED`. Never save or log the OTP. | `POST /api/kyc/cases/{caseId}/aadhaar/otp/verify` |
| Approve KYC | Refresh case. Enable only when case is `PENDING` or `IN_REVIEW`, `missingRequirements` is empty, and an account number is available. Send the latest `version`. | `GET /api/kyc/cases/{caseId}`; `POST /api/kyc/cases/{caseId}/approve` |
| Email result | Show `QUEUED`, `SENT`, or `FAILED`. If failed, show **Resend link**. KYC approval alone does not prove email delivery. | `GET /api/customers/{customerId}/portal-onboarding`; if needed, `POST /api/customers/{customerId}/portal-onboarding/resend` |

### Important request bodies

Verify a document:

```json
{"status":"Verified"}
```

Reject a document (the backend requires a reason):

```json
{"status":"Rejected","remarks":"Document is unreadable"}
```

Capture OTP consent:

```json
{"subjectId":"SUB-...","consentType":"AADHAAR_OTP","consentTextVersion":"1.0","granted":true}
```

Request OTP:

```json
{"subjectId":"SUB-...","consentId":"CON-..."}
```

Verify OTP (use the `transactionId` returned by the request call):

```json
{"subjectId":"SUB-...","transactionId":"ADH-...","otp":"<customer-entered OTP>"}
```

Approve (the account number is required and is supplied to the backend):

```json
{"expectedVersion":3,"accountNumber":"000100000002"}
```

After every document review or OTP verification, refresh
`GET /api/kyc/cases/{caseId}`. The case response contains `subjects[]`,
`version`, and `missingRequirements`. Each item in `subjects[]` contains
`manualDocumentsComplete` and `aadhaarStatus`. `faceStatus` may remain
`NOT_STARTED` and must not block approval. The backend checks
the requirements again at approval.
`completedVia` is set only when every required subject has finished the
selected verification route. An empty `subjects[]` blocks approval. A rejected
case cannot have its documents or consent/OTP changed until staff reopen it;
the optional `submit` API accepts only a `PENDING` case. Once an Aadhaar OTP is
verified for a subject, another OTP request in the same case is rejected.
If `missingRequirements` contains `DOCUMENT_RULES_NOT_CONFIGURED`, the bank
must configure mandatory document rules before approval can work.

## Customer password page

The emailed link must open the **customer-facing** `/set-password` page. That
page reads `token` and `custId` from the URL, then calls:

1. `POST /api/customer-onboarding/password-setup/validate` with
   `{"token":"<URL token>","customerId":"<URL custId>"}`.
2. `POST /api/customer-onboarding/password-setup/complete` with
   `{"token":"<URL token>","customerId":"<URL custId>","newPassword":"...","confirmPassword":"..."}`.

The link is single use and expires after 30 minutes by default. On success the
portal account becomes `ACTIVE`. Configure `CUSTOMER_PASSWORD_SETUP_URL` to the
actual customer password page, not the LOS dashboard or a protected API route.

## Optional Get CKYC button

If requested, first capture `CKYC_SEARCH` consent, then call
`POST /api/kyc/cases/{caseId}/ckyc/search` with `subjectId`, `consentId`, and
`idType` (`PAN` or `CKYC`). Display the returned masked number when available;
otherwise display `—`. Continue document KYC and eKYC either way.

## Conditions before a live demonstration

- The Aadhaar OTP provider adapter must be connected. Its current fallback
  returns HTTP 503; the frontend must show that error and must not simulate a
  successful OTP. Face verification is not required.
- DevOps must apply `V12__track_customer_password_email_delivery.sql` before
  deploying the email-status API. Mandatory document rules, SMTP, document
  storage, and the customer password-page URL must also be configured.
- This handoff describes an **individual customer**. Organization KYC has
  multiple subjects and needs an agreed policy for which people complete
  Aadhaar eKYC before that screen can be finalized.

For the complete backend API contract, see `KYC_EKYC_API_CONTRACT.md`.
