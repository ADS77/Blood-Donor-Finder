-- V73: Add missing indexes and audit columns for V1 release
-- This migration addresses database review findings

-- ============================================================================
-- CRITICAL: Add missing foreign key indexes on app_user table
-- These are needed for efficient PII token lookups
-- ============================================================================

CREATE INDEX IF NOT EXISTS idx_app_user_phone_token ON app_user(phone_token_id);
CREATE INDEX IF NOT EXISTS idx_app_user_email_token ON app_user(email_token_id);

-- ============================================================================
-- MEDIUM: Add composite index for BloodRequest search queries
-- Covers common filtering on status + blood_group + urgency
-- ============================================================================

CREATE INDEX IF NOT EXISTS idx_blood_request_search
ON blood_request(status, blood_group, urgency)
WHERE status NOT IN ('FULFILLED', 'CANCELLED', 'EXPIRED');

-- ============================================================================
-- MEDIUM: Add missing index on chat_message sender for moderation queries
-- ============================================================================

CREATE INDEX IF NOT EXISTS idx_chat_message_sender ON chat_message(sender_id);

-- ============================================================================
-- HIGH: Add missing updated_at columns for audit compliance
-- ============================================================================

-- Add updated_at to donation_record if not exists
DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM information_schema.columns
        WHERE table_name = 'donation_record' AND column_name = 'updated_at'
    ) THEN
        ALTER TABLE donation_record
        ADD COLUMN updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP;
    END IF;
END $$;

-- Add updated_at to donation_evidence if not exists
DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM information_schema.columns
        WHERE table_name = 'donation_evidence' AND column_name = 'updated_at'
    ) THEN
        ALTER TABLE donation_evidence
        ADD COLUMN updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP;
    END IF;
END $$;

-- ============================================================================
-- Create trigger function for auto-updating updated_at columns
-- ============================================================================

CREATE OR REPLACE FUNCTION update_updated_at_column()
RETURNS TRIGGER AS $$
BEGIN
    NEW.updated_at = CURRENT_TIMESTAMP;
    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

-- Apply trigger to donation_record
DROP TRIGGER IF EXISTS trigger_donation_record_updated_at ON donation_record;
CREATE TRIGGER trigger_donation_record_updated_at
    BEFORE UPDATE ON donation_record
    FOR EACH ROW
    EXECUTE FUNCTION update_updated_at_column();

-- Apply trigger to donation_evidence
DROP TRIGGER IF EXISTS trigger_donation_evidence_updated_at ON donation_evidence;
CREATE TRIGGER trigger_donation_evidence_updated_at
    BEFORE UPDATE ON donation_evidence
    FOR EACH ROW
    EXECUTE FUNCTION update_updated_at_column();
