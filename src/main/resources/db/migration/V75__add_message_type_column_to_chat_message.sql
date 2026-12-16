-- Add message_type column to chat_message table if it doesn't exist
-- This column was expected by V61 but not added in V35

DO $$
BEGIN
    -- First ensure the enum type exists
    IF NOT EXISTS (SELECT 1 FROM pg_type WHERE typname = 'message_type') THEN
        CREATE TYPE message_type AS ENUM (
            'TEXT',
            'IMAGE',
            'LOCATION',
            'LIVE_LOCATION',
            'HOSPITAL',
            'CONTACT',
            'SYSTEM'
        );
    END IF;

    -- Add message_type column if it doesn't exist
    IF NOT EXISTS (
        SELECT 1 FROM information_schema.columns
        WHERE table_name = 'chat_message' AND column_name = 'message_type'
    ) THEN
        ALTER TABLE chat_message ADD COLUMN message_type VARCHAR(20) NOT NULL DEFAULT 'TEXT';
    END IF;
END $$;

-- Create index if not exists
CREATE INDEX IF NOT EXISTS idx_chat_message_type ON chat_message(message_type);
