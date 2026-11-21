-- Donor profile enhancements with flexible JSON metadata
ALTER TABLE app_user ADD COLUMN IF NOT EXISTS donor_metadata JSONB DEFAULT '{}'::jsonb;

-- Add indexes for common JSON queries
CREATE INDEX idx_user_donor_metadata_gin ON app_user USING GIN (donor_metadata);

-- Add helpful columns for donor profiles
ALTER TABLE app_user ADD COLUMN IF NOT EXISTS bio TEXT;
ALTER TABLE app_user ADD COLUMN IF NOT EXISTS avatar_document_id UUID REFERENCES document(id) ON DELETE SET NULL;
ALTER TABLE app_user ADD COLUMN IF NOT EXISTS total_donations INT NOT NULL DEFAULT 0;
ALTER TABLE app_user ADD COLUMN IF NOT EXISTS avg_rating NUMERIC(3,2);
ALTER TABLE app_user ADD COLUMN IF NOT EXISTS last_donation_at TIMESTAMP;

CREATE INDEX idx_user_avatar ON app_user(avatar_document_id) WHERE avatar_document_id IS NOT NULL;
CREATE INDEX idx_user_total_donations ON app_user(total_donations) WHERE is_available = true;

COMMENT ON COLUMN app_user.donor_metadata IS 'Flexible donor profile data: preferences, badges, medical notes, etc.';
COMMENT ON COLUMN app_user.bio IS 'Short bio/tagline for donor profile (max 500 chars)';
COMMENT ON COLUMN app_user.avatar_document_id IS 'Profile picture from document table';
COMMENT ON COLUMN app_user.total_donations IS 'Lifetime donation count (auto-updated)';
COMMENT ON COLUMN app_user.avg_rating IS 'Average rating from requester feedback (1.00-5.00)';
