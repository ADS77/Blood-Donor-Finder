-- V49 and V50 both created user_block with different column names. Where V49's
-- table won, its NOT NULL blocker_id/blocked_id stayed behind and every new
-- block failed, because the application writes blocker_user_id/blocked_user_id.
-- Works on either shape.

ALTER TABLE user_block ADD COLUMN IF NOT EXISTS blocker_user_id UUID;
ALTER TABLE user_block ADD COLUMN IF NOT EXISTS blocked_user_id UUID;

DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM information_schema.columns
               WHERE table_schema = current_schema()
                 AND table_name = 'user_block' AND column_name = 'blocker_id') THEN
        UPDATE user_block
        SET blocker_user_id = COALESCE(blocker_user_id, blocker_id),
            blocked_user_id = COALESCE(blocked_user_id, blocked_id);
        -- Dropping the columns also drops their indexes and constraints
        ALTER TABLE user_block DROP COLUMN blocker_id, DROP COLUMN blocked_id;
    END IF;
END $$;

ALTER TABLE user_block ALTER COLUMN blocker_user_id SET NOT NULL;
ALTER TABLE user_block ALTER COLUMN blocked_user_id SET NOT NULL;
ALTER TABLE user_block ALTER COLUMN reason TYPE VARCHAR(500);

CREATE UNIQUE INDEX IF NOT EXISTS uk_user_block_pair ON user_block (blocker_user_id, blocked_user_id);
CREATE INDEX IF NOT EXISTS idx_user_block_blocked_user ON user_block (blocked_user_id);
