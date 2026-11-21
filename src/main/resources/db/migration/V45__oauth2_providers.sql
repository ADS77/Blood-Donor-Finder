-- OAuth2 provider accounts linked to users
CREATE TABLE oauth2_account (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES app_user(id) ON DELETE CASCADE,
    provider VARCHAR(20) NOT NULL, -- GOOGLE, FACEBOOK, APPLE
    provider_user_id VARCHAR(255) NOT NULL, -- Provider's unique ID
    email VARCHAR(255), -- Email from provider (may differ from primary)
    display_name VARCHAR(255),
    avatar_url VARCHAR(500),
    access_token_encrypted TEXT, -- Encrypted with app secret
    refresh_token_encrypted TEXT,
    token_expires_at TIMESTAMP,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE(provider, provider_user_id)
);

CREATE INDEX idx_oauth2_account_user_id ON oauth2_account(user_id);
CREATE INDEX idx_oauth2_account_provider_lookup ON oauth2_account(provider, provider_user_id);

COMMENT ON TABLE oauth2_account IS 'OAuth2 social login accounts linked to users';
COMMENT ON COLUMN oauth2_account.provider IS 'OAuth2 provider: GOOGLE, FACEBOOK, APPLE';
COMMENT ON COLUMN oauth2_account.access_token_encrypted IS 'Encrypted access token for API calls on behalf of user';
