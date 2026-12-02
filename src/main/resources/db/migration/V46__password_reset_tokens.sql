-- Password reset tokens (OTP verified inline, not stored as FK)
CREATE TABLE password_reset_token (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES app_user(id) ON DELETE CASCADE,
    token_hash VARCHAR(64) NOT NULL, -- SHA-256 hash of secure token
    expires_at TIMESTAMP NOT NULL,
    used_at TIMESTAMP,
    ip_address VARCHAR(45), -- IPv4 or IPv6
    user_agent TEXT,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE(token_hash)
);

CREATE INDEX idx_password_reset_user_id ON password_reset_token(user_id);
CREATE INDEX idx_password_reset_token_hash ON password_reset_token(token_hash) WHERE used_at IS NULL;
CREATE INDEX idx_password_reset_expires ON password_reset_token(expires_at) WHERE used_at IS NULL;

COMMENT ON TABLE password_reset_token IS 'Password reset flow: OTP verified before token generation';
COMMENT ON COLUMN password_reset_token.token_hash IS 'SHA-256 hash of URL-safe token sent to user';
