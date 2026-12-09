# Audit Trail Backend Design

## Purpose and current contract

Build a real, append-only audit trail for supported LOS admin and staff operations, replacing the sample records in frontend `prince-hirpara` at `42e491b`. The page calls `GET /api/audit-logs` and renders the `AuditRecord` shape in `src/types.ts`. Record new events from deployment onward; do not fabricate historical events. Existing `LOS_KYC_AUDIT` remains the KYC workflow's specialist evidence and is not a substitute for the cross-module feed.

The current backend authenticates admin JWTs, but does not yet authenticate staff JWTs. The schema and recorder must accept a future staff actor; this release must not claim verified staff identities where the backend cannot provide them. No frontend UI/field redesign is in scope. The frontend developer will finish the screen integration.

## Event model and coverage

Use a new `LOS_AUDIT_EVENT` table with an Oracle-generated numeric ID and unique public `AUD-...` reference. A row stores: `recordType` (`Portal` or `Txn`), server-derived portal and actor identifiers/role/name when available, optional customer/account identifier and display name, module, action, outcome (`SUCCESS`, `FAILED`, or `PENDING` only where genuinely pending), HTTP method/path/status code, client IP, bounded user-agent, safe remarks, and UTC event time. JSON serialization exposes the frontend's existing `AuditRecord` names and an ISO-8601 `createdAt` with offset.

Capture authentication success/failure and meaningful state-changing actions in the modules currently implemented: customer, KYC/eKYC, branch, staff, loan product, document master, and loan application. Record only real endpoints and outcomes; do not generate fake credit-bureau or approval events for modules without an implementation. Routine GETs, static assets, and the audit-query/export endpoints do not create audit rows. Use server-side security context and persisted entity IDs rather than trusting request-supplied actor or customer names.

Successful business events are inserted in the same transaction as the business change, so audit-write failure rolls back that change. Authentication failures and rejected requests are recorded separately where a transaction does not exist. A safe cross-cutting request-metadata recorder can cover state-changing endpoints, while explicit domain-event calls attach the correct customer/entity identifiers and business action; avoid duplicate rows by correlating the two paths. Never store passwords, OTPs, tokens, authorization headers, request/response bodies, full provider payloads, or raw exception text. Failed-login records may have no verified actor ID.

Application code exposes no update/delete operation for audit rows. Oracle migration `V24` creates the table, indexes for time/customer/module queries, reference sequence, and update/delete prevention. This is append-only protection under ordinary application privileges, not a claim of cryptographic tamper-proofing or protection from a database administrator. The repository keeps Flyway disabled, so deployment requires the approved manual SQL migration before starting the new backend; JPA schema validation must succeed afterward. No retention deletion is introduced without a separate policy decision.

## Read and export API

`GET /api/audit-logs` is admin-only. Accept optional `customerId`, `moduleName`, `fromDate`, `toDate` (inclusive in Asia/Kolkata), record type, outcome, and bounded `page`/`pageSize`; reject invalid dates/ranges. Return `{ items: AuditRecord[], page, pageSize, totalItems, totalPages }` in descending event-time/ID order. Never silently truncate a requested complete export or pretend a single page is the full history. The present frontend `fetchAuditLogs` can parse `items` but does not request further pages.

The frontend client's optional `all` query parameter must not disable pagination; the frontend developer should remove it or use the dedicated export endpoint for complete results. Query responses always remain bounded.

`GET /api/audit-logs/export` is admin-only, uses the same filters, streams a complete CSV rather than exporting only browser-loaded records, and neutralizes spreadsheet-formula prefixes as well as normal CSV quoting. Both endpoints must avoid exposing secrets in remarks or errors. Security tests cover anonymous/non-admin denial.

## Frontend handoff and rollout

The frontend developer must turn `USE_AUDIT_TRAIL_MOCK_DATA` off after the API is deployed, send page/filter parameters, use server totals for counts/pagination, and call server export for a complete filtered CSV. The current Pending filter uses `UNKNOWN` although status normalization yields `PENDING`; change that value. Existing browser-only search/filters can remain only if clearly labeled as applying to the loaded page; otherwise move them to the API. Keep the current visual layout and fields.

Rollout order: apply Oracle migration; deploy backend with recorder and read/export API; verify real admin events and authorization against the database; then switch frontend off mock data and verify filters/export across multiple pages. Do not switch the UI to live data before the backend and database are ready.

## Verification

Add tests for event capture across each supported module, transaction rollback on successful-event persistence failure, safe treatment of failed authentication and secrets, duplicate prevention, admin-only access, date/filter/pagination order, CSV export completeness and injection safety, and `AuditRecord` field compatibility. Run the full Maven suite. Live Oracle migration and browser end-to-end checks are separate deployment checks and must not be claimed from unit tests alone.
