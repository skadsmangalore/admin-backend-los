# OpenAI underwriting setup

## What is implemented

The existing AI Underwriting screen calls `POST /api/underwriting/applications/{id}/assessments` with `reviewPath: "AI"`. Optional `manualCreditScore` remains supported; it is labelled unverified and is not used as a creditworthiness threshold. `MANUAL` remains the existing non-AI route.

The backend loads the saved individual application and its currently approved product. OpenAI receives only allowlisted numeric inputs and normalized arithmetic options, not the existing Eligibility Calculator result. The backend independently checks every returned figure before saving it. It does not change application status or grant credit. Staff confirmation through the existing approval process is still required.

No Eligibility Calculator code, tables or calculation rules were changed.

## Required backend environment

```text
OPENAI_UNDERWRITING_ENABLED=true
OPENAI_API_KEY=<your project API key>
OPENAI_MODEL=gpt-5.4-mini
```

Set these in the Java IDE run configuration for localhost and in the backend deployment's secret/environment settings for the server. Restart the Java backend after changing them. Do not put a key in React/Vite, a committed properties file, GitHub source, a screenshot or chat. API billing/quota must be active separately from any ChatGPT subscription.

The selected model is `gpt-5.4-mini`, which is also the backend default when no model override is configured. Its [official model page](https://developers.openai.com/api/docs/models/gpt-5.4-mini) lists Responses and Structured Outputs support. Set `OPENAI_MODEL=gpt-5.4-mini` explicitly in both local and deployed environments to replace any previous model override. This is not a claim that its calculations have passed your bank's acceptance tests. You can change the configured model without changing code. Provider access remains disabled until explicitly enabled and an API key is supplied.

The backend needs outbound HTTPS access to `api.openai.com:443`. The frontend continues calling your own backend; it never calls OpenAI directly. Reverse-proxy request timeouts should exceed the backend's 60-second provider timeout (for example, 90 seconds). The client uses a 10-second connection timeout and does not follow redirects or automatically retry paid requests.

Missing/disabled configuration produces a clear 503 error; upstream authentication, quota, refused/incomplete answers or invalid arithmetic produce a safe error, not a dummy assessment. Manual review remains available.

## Database

Uses the existing V25 `LOS_UNDERWRITING_ASSESSMENT` table and its CLOB. No new migration is required if V25 is already applied. The table retains immutable history. The JSON contains provider/model/response ID, policy version, input snapshot, checked AI calculation, authenticated operator and application/product fingerprints.

Repeating an unchanged AI assessment reuses the latest saved result. Changed application, product, manual score, configured model or policy version triggers a new assessment. Across multiple backend replicas, simultaneous calls may both incur provider charges, but the database parent lock prevents duplicate saved results for the same latest input hash. The one-server limits are four concurrent external requests and one request per application lock stripe.

If application/product data changes during the external call, the result is rejected rather than saved. Reopening a historical assessment displays a stale warning when its source records changed. No live database or provider call was made during implementation testing.

## Temporary arithmetic convention — pending bank policy

This is a numerical comparison, not complete lending eligibility. Outcomes remain `MANUAL_REVIEW`; AI comparison is stored separately as `WITHIN_CALCULATED_LIMIT`, `EXCEEDS_CALCULATED_LIMIT` or `INSUFFICIENT_DATA`.

- Supported payment calculation: fixed-rate, fixed-rate-type term loans with explicit Flat or Reducing method. Repayment is monthly; absent frequency/repayment-type fields use this provisional monthly EMI convention. Explicit nonmonthly/bullet/moratorium/floating/slab/revolving structures are not calculated.
- Base monthly income is saved gross monthly income, or saved annual income divided by 12 if gross monthly income is unavailable. Declared monthly deductions must be present and are subtracted. Missing obligations/deductions are not assumed zero. Variable, other and co-applicant income are excluded pending your approved policy.
- Flat EMI: `P * (1 + annualRate * months / 1200) / months`.
- Reducing EMI: `P * r / (1 - (1 + r)^(-months))`, where `r = annualRate / 1200`. Zero-interest EMI: `P / months`.
- DTI: `(existing monthly obligations + proposed EMI) / base net monthly income * 100`. LTV: `requested amount / property value * 100`.
- Indicative capacity is limited by configured FOIR and product maximum amount; secured loans also require property value and generic `ltvPercent`. Product minimum income, minimum amount and tenure bounds are checked. No default FOIR or default credit-score threshold is invented. Missing required limits return an unavailable amount.
- Fees, insurance, specialised product cost/margin rules, maturity age, membership, guarantors and document verification still require staff review. The amount is not claimed to satisfy all Product Master rules. Confidence, fraud risk and risk band remain unavailable/unassessed because no calibrated model/evidence supports those metrics.

The OpenAI calculation is checked independently using decimal arithmetic. Differences over INR 0.01 or 0.01 percentage point are rejected; the indicative amount must be an exact whole-rupee amount. Do not use this provisional result as a production lending policy. Supply the bank arithmetic letter for the next policy revision and test it against approved examples before rollout.

## Privacy and verification

No customer/applicant name, PAN, Aadhaar, address, email, phone number, application/customer/product IDs, documents or arbitrary notes are sent. Numeric financial facts still require your organisation's approval for third-party processing. `store:false` is requested; this is not a promise of zero data retention. Review [OpenAI API data controls](https://developers.openai.com/api/docs/guides/your-data) before enabling real customer traffic.

Structured JSON does not guarantee correct financial conclusions. See [Structured Outputs](https://developers.openai.com/api/docs/guides/structured-outputs). The backend checks arithmetic but does not claim comprehensive legal, banking-policy, income or bureau verification.

After setting the environment, first use synthetic records. Confirm an assessment saves, survives refresh, restores a manual score, reuses identical requests, rejects changed-source results, and fails clearly for an invalid key. Check both localhost and the deployed backend separately. Live key/model access, model accuracy, Oracle persistence and deployed network/timeouts remain unverified until these checks are run.

## Edited code

Backend: `underwriting/AiUnderwritingPolicy.java`, `AiUnderwritingRecords.java`, `AiUnderwritingService.java`, `OpenAiUnderwritingClient.java`, `UnderwritingController.java`; matching tests in `src/test/java/com/los/underwriting`.

Frontend checkout: `outputs/frontend-latest-20261019`. Changed `src/screens/AIUnderwriting.tsx`, added `src/screens/underwritingApi.ts`, extended `src/types.ts`, added `tests/underwritingApi.test.mjs`. Form fields/layout are retained; action/status labels and backend wiring changed. No unrelated developer changes were merged or pushed.

## Local verification, 23 October 2026

Backend regression suite: 279 tests passed, zero failures/errors, excluding DigiLocker tests per the earlier request. Provider transport is mocked; these are not live model accuracy or Oracle integration tests. Frontend regression suite: 64 tests passed. Frontend production build passed, with the existing large-bundle warning. Frontend regression results are recorded in the local test log.

Independent review identified annual-income repeating-decimal validation and stale UI-response handling. The annual-income and history-loading regressions now have focused tests; a reassessment clears its displayed predecessor before sending so a conflict cannot leave an older assessment labelled current. No bank policy acceptance or production deployment is claimed.
