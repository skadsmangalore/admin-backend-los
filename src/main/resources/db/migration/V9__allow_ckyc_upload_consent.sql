-- Adds the explicit consent type used before submitting a new or updated
-- customer KYC record to CKYCR. Kept separate from V8 because V8 may already
-- have been applied to the development database.

ALTER TABLE LOS_KYC_CONSENT DROP CONSTRAINT CK_KCONSENT_TYPE;

ALTER TABLE LOS_KYC_CONSENT ADD CONSTRAINT CK_KCONSENT_TYPE
  CHECK (CONSENT_TYPE IN (
    'CKYC_SEARCH',
    'CKYC_DOWNLOAD',
    'CKYC_UPLOAD',
    'AADHAAR_OTP',
    'FACE_CAPTURE',
    'FACE_MATCH'
  ));
