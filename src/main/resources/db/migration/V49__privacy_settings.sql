-- Privacy settings with flexible JSONB structure
ALTER TABLE app_user ADD COLUMN IF NOT EXISTS privacy_settings JSONB DEFAULT '{
  "profileVisibility": "PUBLIC",
  "showLocation": true,
  "showDonationCount": true,
  "showLastDonation": true,
  "allowDirectMessages": true,
  "allowInvitations": true,
  "emailNotifications": true,
  "pushNotifications": true,
  "locationTracking": true
}'::jsonb;

-- User blocks table for privacy
CREATE TABLE user_block (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    blocker_id UUID NOT NULL REFERENCES app_user(id) ON DELETE CASCADE,
    blocked_id UUID NOT NULL REFERENCES app_user(id) ON DELETE CASCADE,
    reason VARCHAR(50), -- HARASSMENT, SPAM, OTHER
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE(blocker_id, blocked_id),
    CHECK (blocker_id != blocked_id)
);

CREATE INDEX idx_user_block_blocker ON user_block(blocker_id);
CREATE INDEX idx_user_block_blocked ON user_block(blocked_id);
CREATE INDEX idx_user_block_lookup ON user_block(blocker_id, blocked_id);

-- Data export requests for GDPR compliance
CREATE TABLE data_export_request (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES app_user(id) ON DELETE CASCADE,
    status VARCHAR(20) NOT NULL DEFAULT 'PENDING', -- PENDING, PROCESSING, COMPLETED, FAILED
    format VARCHAR(10) NOT NULL DEFAULT 'JSON', -- JSON, CSV
    file_path VARCHAR(500), -- S3/MinIO path to generated ZIP
    expires_at TIMESTAMP, -- Download link expiry
    requested_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    completed_at TIMESTAMP,
    error_message TEXT
);

CREATE INDEX idx_data_export_user_id ON data_export_request(user_id);
CREATE INDEX idx_data_export_status ON data_export_request(status, requested_at);

COMMENT ON TABLE user_block IS 'User blocking for privacy/harassment prevention';
COMMENT ON TABLE data_export_request IS 'GDPR data export requests';
COMMENT ON COLUMN app_user.privacy_settings IS 'User privacy preferences as flexible JSON';
