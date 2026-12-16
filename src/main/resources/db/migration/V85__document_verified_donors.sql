-- is_verified only says that the account was confirmed, so nearly everyone has it.
-- This one says that an admin checked the donor's blood report.
ALTER TABLE app_user
    ADD COLUMN document_verified BOOLEAN NOT NULL DEFAULT FALSE;

UPDATE app_user u
SET document_verified = TRUE
WHERE u.is_active
  AND EXISTS (
    SELECT 1 FROM document d
    WHERE d.owner_id = u.id
      AND d.doc_type = 'BLOOD_REPORT'
      AND d.verification_status = 'APPROVED');
