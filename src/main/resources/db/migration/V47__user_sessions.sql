-- Active user sessions for device management
CREATE TABLE user_session (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES app_user(id) ON DELETE CASCADE,
    jti VARCHAR(64) NOT NULL, -- JWT ID (from access token)
    device_name VARCHAR(255), -- e.g., "iPhone 14 Pro", "Chrome on Windows"
    device_type VARCHAR(20), -- WEB, IOS, ANDROID
    ip_address VARCHAR(45),
    user_agent TEXT,
    location_city VARCHAR(100),
    location_country VARCHAR(100),
    is_current BOOLEAN NOT NULL DEFAULT false, -- Current session flag
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    last_active_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    expires_at TIMESTAMP NOT NULL,
    revoked_at TIMESTAMP,
    UNIQUE(jti)
);

CREATE INDEX idx_user_session_user_id ON user_session(user_id);
CREATE INDEX idx_user_session_active ON user_session(user_id, expires_at) WHERE revoked_at IS NULL;
CREATE INDEX idx_user_session_jti ON user_session(jti) WHERE revoked_at IS NULL;

COMMENT ON TABLE user_session IS 'Active login sessions for multi-device management';
COMMENT ON COLUMN user_session.jti IS 'JWT ID from access token for correlation';
COMMENT ON COLUMN user_session.is_current IS 'Marks the session that made this request';
COMMENT ON COLUMN user_session.device_name IS 'Human-readable device description';
