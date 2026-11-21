-- V52: Link avatar uploads to document service
-- Avatar images are stored via the existing document service

-- Add avatar_document_id column to app_user (already exists as image_url, but we need proper FK)
ALTER TABLE app_user
ADD COLUMN IF NOT EXISTS avatar_document_id UUID REFERENCES document(id) ON DELETE SET NULL;

CREATE INDEX IF NOT EXISTS idx_user_avatar_document ON app_user(avatar_document_id);

COMMENT ON COLUMN app_user.avatar_document_id IS 'Reference to avatar image in document service';

-- Note: image_url column remains for backward compatibility but avatar_document_id is preferred
