-- KYC approval can send a password setup link before a bank account is assigned.
-- Preserve existing account numbers and their unique constraint.
DECLARE
  v_nullable VARCHAR2(1);
BEGIN
  SELECT NULLABLE INTO v_nullable
  FROM USER_TAB_COLUMNS
  WHERE TABLE_NAME = 'LOS_CUSTOMER_PORTAL_ACCOUNT'
    AND COLUMN_NAME = 'ACCOUNT_NUMBER';

  IF v_nullable = 'N' THEN
    EXECUTE IMMEDIATE 'ALTER TABLE LOS_CUSTOMER_PORTAL_ACCOUNT MODIFY (ACCOUNT_NUMBER NULL)';
  END IF;
END;
/
