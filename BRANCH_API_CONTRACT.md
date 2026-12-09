# Branch Management API

Base path: `/api/branches`. Dates are ISO (`YYYY-MM-DD`) and every branch response matches the existing frontend `Branch` type exactly.

Before starting the service against an existing Oracle schema, apply `src/main/resources/db/migration/V2__create_branch_tables.sql`. It is additive: it creates only `LOS_BRANCHES`, `LOS_BRANCH_SEQ`, and an index.

| Method | Path | Purpose |
| --- | --- | --- |
| GET | `/api/branches?page=1&pageSize=10&search=&type=&status=` | Paginated list; filters are optional. |
| GET | `/api/branches/{id}` | Get one branch. |
| POST | `/api/branches` | Create a branch; status is set to `Active`. |
| PATCH | `/api/branches/{id}` | Partially update a branch. |
| DELETE | `/api/branches/{id}` | Permanently delete a branch; returns `204`. |
| POST | `/api/branches/{id}/activate` | Set status to `Active`. |
| POST | `/api/branches/{id}/deactivate` | Set status to `Inactive`. |

The create body contains `type`, `branchId`, `bankName`, `ifscCode`, `location`, `branchContact`, `branchEmail`, `managerName`, `managerEmail`, `contactNumber`, `operatingHours`, and `dateOpened`. `branchContact` and `contactNumber` are 10-digit strings. The list response is `{ "items": [...], "page": 1, "pageSize": 10, "totalItems": 1, "totalPages": 1 }`.
