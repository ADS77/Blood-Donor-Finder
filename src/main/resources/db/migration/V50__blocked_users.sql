-- V50: Blocked users table for privacy controls
-- Users can block other users to prevent them from seeing their profile or contacting them

CREATE TABLE user_block (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    blocker_user_id UUID NOT NULL REFERENCES app_user(id) ON DELETE CASCADE,
    blocked_user_id UUID NOT NULL REFERENCES app_user(id) ON DELETE CASCADE,
    reason VARCHAR(500),
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE(blocker_user_id, blocked_user_id),
    CHECK (blocker_user_id != blocked_user_id)
);

CREATE INDEX idx_user_block_blocker ON user_block(blocker_user_id);
CREATE INDEX idx_user_block_blocked ON user_block(blocked_user_id);

COMMENT ON TABLE user_block IS 'User blocking relationships for privacy and safety';
COMMENT ON COLUMN user_block.blocker_user_id IS 'User who initiated the block';
COMMENT ON COLUMN user_block.blocked_user_id IS 'User who is blocked';
COMMENT ON COLUMN user_block.reason IS 'Optional reason for blocking (not visible to blocked user)';
