-- V68: Rate limiting infrastructure to prevent abuse
-- Tracks user actions and enforces limits (e.g., 10 invitations/hour, 1 renotify/30min)

CREATE TYPE rate_limit_action AS ENUM (
    'SEND_INVITATION',
    'RENOTIFY_DONORS',
    'CREATE_REQUEST',
    'REPORT_USER',
    'SEND_MESSAGE',
    'EXPORT_DATA'
);

CREATE TABLE rate_limit_tracker (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES app_user(id) ON DELETE CASCADE,
    action_type rate_limit_action NOT NULL,
    action_count INTEGER NOT NULL DEFAULT 1,
    window_start TIMESTAMP NOT NULL, -- Start of the current time window
    window_end TIMESTAMP NOT NULL, -- End of the current time window
    last_action_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,

    -- Composite unique to track one window per user+action
    UNIQUE(user_id, action_type, window_start)
);

CREATE INDEX idx_rate_limit_user_action ON rate_limit_tracker(user_id, action_type);
CREATE INDEX idx_rate_limit_window_end ON rate_limit_tracker(window_end);
CREATE INDEX idx_rate_limit_active_window ON rate_limit_tracker(user_id, action_type, window_end) WHERE window_end > CURRENT_TIMESTAMP;

-- Table to store rate limit configurations
CREATE TABLE rate_limit_config (
    action_type rate_limit_action PRIMARY KEY,
    max_count INTEGER NOT NULL, -- Maximum actions allowed
    window_minutes INTEGER NOT NULL, -- Time window in minutes
    description TEXT,
    is_enabled BOOLEAN NOT NULL DEFAULT TRUE,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

-- Insert default rate limit configurations
INSERT INTO rate_limit_config (action_type, max_count, window_minutes, description) VALUES
('SEND_INVITATION', 10, 60, 'Maximum 10 invitations per hour to prevent spam'),
('RENOTIFY_DONORS', 1, 30, 'Renotify donors once every 30 minutes'),
('CREATE_REQUEST', 5, 1440, 'Maximum 5 blood requests per day'),
('REPORT_USER', 10, 1440, 'Maximum 10 reports per day to prevent abuse'),
('SEND_MESSAGE', 100, 60, 'Maximum 100 messages per hour'),
('EXPORT_DATA', 1, 1440, 'One data export request per day');

COMMENT ON TABLE rate_limit_tracker IS 'Tracks user actions for rate limiting enforcement';
COMMENT ON TABLE rate_limit_config IS 'Configurable rate limits for different actions';
COMMENT ON COLUMN rate_limit_tracker.window_start IS 'Start timestamp of the rate limit window';
COMMENT ON COLUMN rate_limit_tracker.window_end IS 'End timestamp when the rate limit resets';
