# Loan Application and Document Master integration

## What changed

The frontend developer's `prince-hirpara` updates through `fe5fbb2` were fast-forwarded locally. The latest Document Master screen supports one product type, multiple document types, and multiple document names per type. Existing customer/KYC uploaded documents remain in their existing tables and APIs.

The new integration preserves the application form sections (customer, individual/organisation, organisation people, co-applicants, loan, income/employment, eligibility, collateral, guarantor, bureau selection, remarks, sales officer, customer-document references) in the application's `CONFIG_JSON`. Searchable summary values are stored as separate columns. Attached loan files are stored through the existing document storage service, with database metadata and Document Master links.

Server-generated application IDs, audit values and initial statuses cannot be overridden by the browser. Customer name/type/KYC status and referenced customer-document verification values come from the database. Importantly, creating a loan application does **not** verify documents, approve KYC, sanction a loan or create a bureau report.

## Database action required before backend restart

No Flyway dependency or automatic schema update was introduced. Hibernate still validates the schema.

1. In the intended development database, connect as the application schema (normally `LOAN_APP`). Confirm the connection before executing any DDL.
2. Check whether the three new tables already exist:

   ```sql
   SELECT TABLE_NAME FROM USER_TABLES
   WHERE TABLE_NAME IN ('LOS_DOCUMENT_MASTER', 'LOS_LOAN_APPLICATION_CONFIG', 'LOS_LOAN_APPLICATION_FILE');
   ```

3. If none exist, run **once**: `src/main/resources/db/migration/V22__document_master_and_loan_applications.sql` as an SQL script. It depends on existing `LOS_CUSTOMERS`, `LOS_BRANCHES` and `LOS_LOAN_PRODUCT_CONFIG` (V21).
4. If some tables already exist, stop and compare their columns/constraints with V22. Do not drop them or blindly rerun the script. Oracle DDL commits implicitly; the script is intentionally not advertised as transactional or idempotent.
5. Restart the updated backend. Build/deploy the updated frontend using the correct `VITE_API_BASE_URL`, then hard-refresh the browser.

These changes have **not** applied the SQL to the shared database. Running the old backend with the updated frontend will produce missing-endpoint errors; starting the updated backend before creating the tables will fail schema validation.

## API contract

All endpoints below require an authenticated administrator, consistent with the current admin workflow.

| Endpoint | Behaviour |
| --- | --- |
| `GET /api/document-master` | Array; search, status, page (1-based), pageSize (maximum 500) |
| `GET /api/document-master/{id}` | Complete configuration and server audit/version |
| `POST /api/document-master` | Create document requirement; unique code |
| `PUT /api/document-master/{id}` | Update complete configuration; optional optimistic version check |
| `PATCH /api/document-master/{id}/status` | `{ "status": "ACTIVE" }` or `INACTIVE` |
| `DELETE /api/document-master/{id}` | 204; blocked when a saved loan file references the requirement |
| `GET /api/loan-applications` | `{data,total}`; search, status, page, pageSize (maximum 100) |
| `GET /api/loan-applications/stats` | Total, pending (including under review), approved and rejected counts |
| `GET /api/loan-applications/{id}` | Complete saved payload, product/requirements snapshots and file metadata |
| `POST /api/loan-applications` | JSON without new files, or multipart with text `payload` JSON and repeated `loanDocuments` file parts |
| `GET /api/loan-applications/{id}/documents/{fileId}/download` | Authenticated attachment download; file must belong to the application |

New Document Master payloads include `loanProduct` (the sub-product type), `documentTypes`, and `documentTypeAssignments` with `{documentType, documentNames[]}` entries. All assignments are stored in the existing `CONFIG_JSON` CLOB; no additional database columns or migration are required for this frontend change. The backend validates and returns every assigned name and type. Older single-type `documentType`/`loanProducts` records continue to load.

Multipart `loanDocuments` metadata in the JSON includes `documentMasterId`, the selected `documentType` category, its exact assigned `documentName`, and the zero-based `fileIndex`. The backend checks that this exact pair belongs to the applicable master row and enforces mandatory and multiple-file rules per assigned name. It checks matching file count/order, real file signatures, configured extensions, and configured per-file size. Saved application file responses retain `documentType` as the selected name for older clients and also return `documentName` and `documentCategory` from the application-time requirement snapshot. Supported formats: PDF, JPG, JPEG, PNG and WEBP. Current server upload settings permit 5 MB per file / 6 MB HTTP request, so the screen limits combined files to 5 MB per submission. Raising this limit needs coordinated backend/proxy/frontend changes.

Document Master selects product **type codes** (e.g. `PERSONAL_LOAN`), loaded from Loan Product Master by the developer's UI. Matching also supports legacy labels such as `Personal Loan`, and product IDs for specific-product rules. It uses customer type, effective dates, stage and product type/ID. Mandatory matching rules must have an uploaded loan file on submission; merely listing a customer KYC document is not an upload. Drafts may omit mandatory loan files.

The latest editor no longer sends upload-policy fields. New records receive server defaults (5 MB, PDF/JPG/JPEG/PNG/WEBP, one file per assigned name, verification required). Editing through the simplified payload preserves existing upload policies, roles, validity, renewal and effective dates instead of resetting them. These fields remain optional response metadata for the Loan Application checklist; no additional fields were added to the developer's screen. This screen does not implement per-person document review, renewal scheduling, or automatic verification.

## Current workflow boundaries

- Draft and Pending creation, persisted list/details and attachment retrieval are implemented. A saved draft is currently viewable; editing/resuming existing drafts is not provided by the developer's screen or this API version.
- Product selection is limited to approved, currently effective products available for the branch/customer. Requested amount and tenure are checked against product bounds on submission.
- Full product configuration is snapshotted; this is **not** a complete underwriting/rule engine for every product-specific rule. Rates and financial figures remain application inputs/indicative estimates subject to review.
- Bureau selection is stored. No bureau credentials/provider integration was supplied; the UI says “not configured” instead of inventing a score or a “No DPD” result.
- Approval, sanction, disbursement, bureau pulls and document verification remain separate workflows, not implemented by these creation endpoints.

## Verification and acceptance checklist

Automated tests use repository/storage doubles and MockMvc; they do not claim a live Oracle/GCS round trip. After merging `fe5fbb2`, the full backend suite passed 208 tests and the full frontend test suite passed 36 tests. Frontend API tests verify configured base URL, authentication, multipart handling, zero preservation, monthly flat/reducing estimates, grouped requirement matching and pagination beyond 500 documents. The production frontend build passes.

The repository-wide TypeScript check still reports pre-existing errors in `EnhancedHeader`, `data.ts`, `AIUnderwriting`, `Approvals`, `AuditTrail`, `BranchManagement`, `CustomerDetails`, `Disbursement`, `LoanAgreement`, `LoanProducts`, `MISReports`, and `PasswordResetScreen`. No errors remain in the changed origination files. Existing build chunk-size and Node/Mockito runtime warnings are not test failures.

The local frontend environment file is not part of this integration and must be configured separately for each deployment.

After applying V22 and restarting:

1. Create an active mandatory PDF document requirement for the type of an approved product. Refresh Document Master: the record must remain. Edit/deactivate/reactivate and refresh.
2. Open Loan Application, select an existing customer, active branch and approved product. Confirm all customer/organisation/co-applicant fields are shown.
3. Submit without the mandatory file: expect a named validation error and no saved application.
4. Attach a genuine matching PDF (combined files <=5 MB), submit: expect a server-generated `LA-...` ID and Pending. Refresh the application list, open the eye action, inspect every saved section and download the file.
5. Save an incomplete draft for an existing customer. Refresh and view it; ensure zero-valued financial inputs are still zero.
6. Attempt to delete a Document Master rule referenced by the uploaded application: expect a conflict with instructions to deactivate instead.
7. Confirm previous customer/KYC document preview and Loan Product Master still work.

No customer records were created or changed in the shared database during these automated tests. No credentials or local environment files are part of the new integration files.
