-- Live location tracking sessions for real-time donor location sharing

CREATE TABLE live_location_session (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    chat_id UUID NOT NULL REFERENCES chat(id) ON DELETE CASCADE,
    sender_id UUID NOT NULL REFERENCES app_user(id) ON DELETE CASCADE,
    recipient_id UUID NOT NULL REFERENCES app_user(id) ON DELETE CASCADE,
    is_active BOOLEAN NOT NULL DEFAULT true,
    update_interval_seconds INTEGER NOT NULL DEFAULT 5, -- How often to send updates
    last_latitude DECIMAL(10, 8),
    last_longitude DECIMAL(11, 8),
    last_updated_at TIMESTAMP,
    started_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    stopped_at TIMESTAMP,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE(chat_id, sender_id) -- One active session per sender per chat
);

CREATE INDEX idx_live_location_chat ON live_location_session(chat_id, is_active);
CREATE INDEX idx_live_location_sender ON live_location_session(sender_id, is_active);
CREATE INDEX idx_live_location_active ON live_location_session(is_active, last_updated_at) WHERE is_active = true;

COMMENT ON TABLE live_location_session IS 'Real-time location sharing sessions in chats';
COMMENT ON COLUMN live_location_session.update_interval_seconds IS 'GPS update frequency (1-5 seconds)';
COMMENT ON COLUMN live_location_session.is_active IS 'False when user stops sharing';
