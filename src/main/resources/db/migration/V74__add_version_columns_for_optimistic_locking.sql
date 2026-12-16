-- Add version columns for optimistic locking to entities that were missing them
-- This prevents lost updates in concurrent modification scenarios

-- Add version column to blood_request table
ALTER TABLE blood_request ADD COLUMN IF NOT EXISTS version BIGINT DEFAULT 0;

-- Add version column to invitation table
ALTER TABLE invitation ADD COLUMN IF NOT EXISTS version BIGINT DEFAULT 0;

-- Add version column to chat table
ALTER TABLE chat ADD COLUMN IF NOT EXISTS version BIGINT DEFAULT 0;
