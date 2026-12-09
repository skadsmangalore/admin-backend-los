-- Run as LOAN_APP with customer creation/import stopped.
-- Use only after deleting customer data and its dependent records.
-- A retained audit record with a customer ID also prevents ID reuse.

SELECT (SELECT COUNT(*) FROM LOS_CUSTOMERS) AS CUSTOMERS,
       (SELECT COUNT(*) FROM LOS_KYC_CASE) AS KYC_CASES,
       (SELECT COUNT(*) FROM LOS_CUSTOMER_DOCUMENT) AS DOCUMENTS,
       (SELECT COUNT(*) FROM LOS_LOAN_APPLICATION_CONFIG) AS LOANS,
       (SELECT COUNT(*) FROM LOS_AUDIT_EVENT
        WHERE REGEXP_LIKE(CUSTOMER_ID, '^C[0-9]{6,}$')) AS CUSTOMER_AUDIT_EVENTS
FROM DUAL;

MERGE INTO LOS_CUSTOMER_ID_COUNTER counter_row
USING (
    SELECT 1 AS ID
    FROM DUAL
    WHERE NOT EXISTS (SELECT 1 FROM LOS_CUSTOMERS)
      AND NOT EXISTS (SELECT 1 FROM LOS_KYC_CASE)
      AND NOT EXISTS (SELECT 1 FROM LOS_CUSTOMER_DOCUMENT)
      AND NOT EXISTS (SELECT 1 FROM LOS_LOAN_APPLICATION_CONFIG)
      AND NOT EXISTS (
          SELECT 1 FROM LOS_AUDIT_EVENT
          WHERE REGEXP_LIKE(CUSTOMER_ID, '^C[0-9]{6,}$')
      )
) empty_customer_data
ON (counter_row.ID = empty_customer_data.ID)
WHEN MATCHED THEN
    UPDATE SET counter_row.LAST_NUMBER = 0
WHEN NOT MATCHED THEN
    INSERT (ID, LAST_NUMBER) VALUES (empty_customer_data.ID, 0);

COMMIT;

SELECT ID, LAST_NUMBER
FROM LOS_CUSTOMER_ID_COUNTER
WHERE ID = 1;

-- LAST_NUMBER = 0 means the next new customer will be C000001.
-- If LAST_NUMBER did not become 0, inspect the counts above; do not force a reset.
