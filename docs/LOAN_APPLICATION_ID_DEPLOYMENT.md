# Loan application ID rollout

New applications use `APP-<LOAN_TYPE>-<YYYYMMDD>-<NNNNN>` (for example,
`APP-EL-20261014-00001`). The date is the backend save date in Asia/Kolkata;
the five-digit number continues per loan type across dates and branches.
Existing `LA-...` IDs remain unchanged.

## Database first

The committed backend configuration enables Flyway and uses
`spring.jpa.hibernate.ddl-auto=validate`. With Flyway enabled and the existing
migration history up to date, startup applies
[`V23__loan_application_sequence.sql`](../src/main/resources/db/migration/V23__loan_application_sequence.sql)
before Hibernate validates the schema. Confirm migration success in the
startup log before testing application creation.

The current developer's local configuration disables Flyway; that local
override is not included in this change. If Flyway is disabled in your
environment, apply V23 **once** in the Oracle schema that owns
`LOS_LOAN_APPLICATION_CONFIG` before starting the updated backend. Confirm
V22's tables already exist. If V23 was applied manually, coordinate its entry
in Flyway history before enabling Flyway; do not execute the same migration
twice. Do not change migration mode just for this release without checking the
environment's existing migration history.

V23 creates `LOS_LOAN_APPLICATION_SEQUENCE` and seeds 22 loan-type counters,
including `GEN` for a productless draft. It initializes each counter from the
highest existing formatted application suffix for that type; it does not
change or delete any application rows.

After applying V23, check in the same Oracle schema:

```sql
SELECT COUNT(*) AS COUNTER_ROWS FROM LOS_LOAN_APPLICATION_SEQUENCE;
SELECT LOAN_TYPE, LAST_NUMBER
FROM LOS_LOAN_APPLICATION_SEQUENCE
WHERE LOAN_TYPE = 'EDUCATION_LOAN';
```

`COUNTER_ROWS` should be 22. Then deploy the updated backend. After saving a
new Education Loan application, check its generated ID and counter:

```sql
SELECT APPLICATION_ID, CREATED_AT
FROM LOS_LOAN_APPLICATION_CONFIG
WHERE APPLICATION_ID LIKE 'APP-EL-%'
ORDER BY CREATED_AT DESC
FETCH FIRST 5 ROWS ONLY;

SELECT LOAN_TYPE, LAST_NUMBER
FROM LOS_LOAN_APPLICATION_SEQUENCE
WHERE LOAN_TYPE = 'EDUCATION_LOAN';
```

The frontend displays the ID returned by the backend; no new visible form
field is required. This migration has not been run against the user's Oracle
database in this workspace, so a database-backed smoke test remains necessary.
