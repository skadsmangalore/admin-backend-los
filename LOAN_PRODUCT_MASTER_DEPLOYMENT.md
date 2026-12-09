# Loan Product Master deployment

Frontend branch: `LOS-Frontend/prince-hirpara`.
Backend branch: `LOS-Backend/Prince-Hirpara`.

The frontend uses authenticated `/api/loan-products` endpoints for listing,
creating, editing, approving and rejecting products, and for benchmark rates.
Branch choices come from `/api/branches`. GL mapping is not required.
All supplied product configuration fields, including category-specific fields,
arrays and schedules, are stored in `CONFIG_JSON` and returned on reload.

## Database setup

The JPA entities use `LOS_LOAN_PRODUCT_CONFIG` and `LOS_LOAN_BENCHMARK_RATE`.
An existing `LOS_LOAN_PRODUCT` table is a different table; do not rename or drop it.

Before starting the updated backend, check the application schema:

```sql
SELECT TABLE_NAME
FROM USER_TABLES
WHERE TABLE_NAME IN ('LOS_LOAN_PRODUCT_CONFIG', 'LOS_LOAN_BENCHMARK_RATE');
```

If neither table exists, have the database administrator apply
`src/main/resources/db/migration/V21__create_loan_product_master.sql` once,
using the same schema as the application. If either table already exists,
compare its columns and constraints with that script before applying missing
changes; do not rerun the whole CREATE TABLE script blindly.

The current Maven configuration does not include Flyway. The SQL file is a
deployment script and is not executed automatically on application startup.
Hibernate is configured to validate the schema. Both tables need the `VERSION`
column defined by the script; its value is managed by JPA for concurrent edits.
No reset of customer or staff data is required.

The script seeds benchmark rates. Confirm those rates with the business before
using them for real products; they can be updated through the benchmark screen.

## Release checks

1. Apply any missing database setup, then deploy/restart the backend.
2. Build the frontend with the deployment's API base URL and deploy it.
3. Create a test product, refresh, and reopen it. Check all entered fields,
   branch/customer-type selections, schedules and category-specific fields.
4. Edit and save it twice. Both saves should succeed with the returned version.
5. Approve a pending product and refresh. Its status and checker should persist.
   The same administrator or another administrator can approve it.
6. Edit an approved product. It returns to Pending for review.
7. Reject a pending product with a reason and refresh; the reason should persist.
8. Update a benchmark rate and refresh to verify it persists.

Automated checks cover service validation, configuration preservation, workflow
transitions, consecutive-edit versions and frontend API routing. A successful
push does not itself deploy either application or apply database changes.
