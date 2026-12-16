-- The reset code is checked before a reset token is created, so a token never
-- points at a code (see V46). Some databases still have a required otp_code_id,
-- which made saving every reset token fail. Works on either shape.
ALTER TABLE password_reset_token DROP COLUMN IF EXISTS otp_code_id;
