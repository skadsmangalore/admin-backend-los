# Organisation profile fields: Oracle, backend, and frontend handoff

## Why the page showed `—`

The updated organisation form sends more fields than the old backend saved.
Before this change, `LOS_CUSTOMERS` had only the core organisation columns
(`ORG_OPERATION_TYPE`, `ORG_CONSTITUTION`, `MCA_REGISTRATION_NO`,
`INDUSTRY_TYPE`, `ANNUAL_TURNOVER`, and `GSTIN`). The missing fields were
neither stored nor returned by `GET /api/customers/{id}`. The frontend displays
`—` for those absent values.

## Oracle change to give DevOps

Use the versioned Flyway migration:

`src/main/resources/db/migration/V13__add_organisation_profile_fields.sql`

It adds **19 nullable columns to `LOS_CUSTOMERS`**:

| Frontend `organisation` field | New Oracle column |
|---|---|
| `tradeName` | `ORG_TRADE_NAME` |
| `countryOfIncorporation` | `ORG_INCORPORATION_COUNTRY` |
| `stateOfRegistration` | `ORG_REGISTRATION_STATE` |
| `yearsInBusiness` | `ORG_YEARS_IN_BUSINESS` |
| `numberOfEmployees` | `ORG_NUMBER_OF_EMPLOYEES` |
| `cin` | `ORG_CIN` |
| `llpin` | `ORG_LLPIN` |
| `tanNumber` | `ORG_TAN_NUMBER` |
| `udyamRegistrationNo` | `ORG_UDYAM_REGISTRATION_NO` |
| `subIndustry` | `ORG_SUB_INDUSTRY` |
| `productsServices` | `ORG_PRODUCTS_SERVICES` |
| `operatingLocations` | `ORG_OPERATING_LOCATIONS` |
| `businessDescription` | `ORG_BUSINESS_DESCRIPTION` |
| `annualRevenue` | `ORG_ANNUAL_REVENUE` |
| `annualProfit` | `ORG_ANNUAL_PROFIT` |
| `netWorth` | `ORG_NET_WORTH` |
| `existingDebt` | `ORG_EXISTING_DEBT` |
| `primaryContactName` | `ORG_PRIMARY_CONTACT_NAME` |
| `primaryContactDesignation` | `ORG_PRIMARY_CONTACT_DESIGNATION` |

No new table is required for these scalar profile values. The backend now
accepts them in `POST /api/customers` and `PATCH /api/customers/{id}` under
`organisation`, persists them, and returns them under `organisation` in
`GET /api/customers/{id}`. The existing individual-customer path is unchanged.

## Deployment sequence

1. Confirm the target database/schema is the one the new backend JAR uses.
   Check which Flyway versions have already run. The backend package contains
   V12, V13, V14, V15, V16, and V17; migrations must be applied in version order.
2. Deploy the **new JAR containing V13 through V17**. With `spring.flyway.enabled=true`,
   Flyway should apply pending migrations once before Hibernate's `ddl-auto=validate` check.
   If DevOps runs SQL manually instead, coordinate Flyway history first;
   do not run the same migration manually and again through Flyway.
3. No Aadhaar encryption key is required by this build. Check startup logs for
   successful migration and a healthy application. Confirm the 19 `ORG_*`
   columns exist in `LOS_CUSTOMERS`, `AADHAAR VARCHAR2(12)` exists in the
   organisation-person and signatory tables, `IS_PEP` exists on beneficial
   owners, and signatory authority columns are present. Full Aadhaar is stored
   unencrypted in those columns, so restrict Oracle and backup access. Keep
   historical V15 ciphertext columns intact; older values are not automatically
   converted.
4. Create a **new** organisation with representative optional fields, then
   call `GET /api/customers/{id}`. Check that returned `organisation.tradeName`,
   `countryOfIncorporation`, `stateOfRegistration`, `annualRevenue`,
   `primaryContactName`, etc. match the submitted values.
5. Use `PATCH /api/customers/{id}` with an `organisation` object to edit one
   field, then GET again. Omitted fields should remain unchanged.

The repository tests passed, but this migration has **not** been run against
the deployment Oracle database from this workspace. DevOps must verify it
there before reporting a successful deployment.

## Important frontend distinctions

- The organisation creation form already sends the 19 fields above. Its
  organisation-details page reads them from `customer.organisation`.
- Older organisation records will still show `—` for these new columns: the
  old backend discarded those values, so SQL cannot reconstruct them. Staff
  must enter them again through PATCH/edit.
- `Member ID`, marital status, father/spouse name, nationality, residential
  status, and dependents are **individual** fields. The current frontend shows
  them on organisation profiles, so its developer should hide them there.
- The organisation form sends `financial.monthlyNetIncome=0` and no
  `sourceOfIncome` or `annualIncome`. The generic Financial Profile should be
  replaced by organisation metrics (turnover, revenue, profit, net worth,
  debt) or its individual-only rows hidden for organisations.
- The form sends no employment/business start date or
  `designationOrBusinessType`; those Business Profile rows will remain `—`
  until the frontend collects values or hides the rows.
- `keyPersons`, extra beneficial-owner attributes, and the
  `authorisedSignatory` Yes/No flag are supported by the separate V14 migration
  and customer API changes. See `ORGANISATION_PEOPLE_API.md` for their payload
  and deployment details. They were not recovered for previously created
  organisations; staff can supply them through PATCH.
