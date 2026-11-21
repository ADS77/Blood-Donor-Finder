-- Expand chat message types to support rich content sharing

-- Add new message types to existing enum (if enum exists, otherwise create it)
-- Note: PostgreSQL doesn't support ALTER TYPE ADD VALUE in transaction, so we create new type
DO $$
BEGIN
    -- Check if message_type enum exists
    IF EXISTS (SELECT 1 FROM pg_type WHERE typname = 'message_type') THEN
        -- Create new type with additional values
        CREATE TYPE message_type_new AS ENUM (
            'TEXT',
            'IMAGE',
            'LOCATION',           -- Static pin location
            'LIVE_LOCATION',      -- Real-time location tracking
            'HOSPITAL',           -- Hospital/blood bank info card
            'CONTACT',            -- Phone number reveal
            'SYSTEM'
        );

        -- Update existing column to use new type
        ALTER TABLE chat_message ALTER COLUMN message_type TYPE message_type_new
            USING message_type::text::message_type_new;

        -- Drop old type and rename new type
        DROP TYPE message_type;
        ALTER TYPE message_type_new RENAME TO message_type;
    ELSE
        -- Create enum if it doesn't exist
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
END $$;

-- Add metadata column for rich content (if not exists)
DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM information_schema.columns
        WHERE table_name = 'chat_message' AND column_name = 'metadata'
    ) THEN
        ALTER TABLE chat_message ADD COLUMN metadata JSONB;
    END IF;
END $$;

CREATE INDEX IF NOT EXISTS idx_chat_message_type ON chat_message(message_type);
CREATE INDEX IF NOT EXISTS idx_chat_message_metadata ON chat_message USING gin (metadata);

COMMENT ON COLUMN chat_message.metadata IS 'JSONB: location coords, hospital details, contact info, etc.';
