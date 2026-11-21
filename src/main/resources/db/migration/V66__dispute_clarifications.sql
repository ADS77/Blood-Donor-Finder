-- V66: Add clarification thread for donation disputes
-- Allows both parties to provide additional information during dispute resolution

CREATE TABLE dispute_clarification (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    request_id UUID NOT NULL REFERENCES blood_request(id) ON DELETE CASCADE,
    author_id UUID NOT NULL REFERENCES app_user(id) ON DELETE CASCADE,
    author_role VARCHAR(20) NOT NULL, -- 'DONOR', 'REQUESTER', 'ADMIN'
    message TEXT NOT NULL,
    attachments JSONB, -- Array of file URLs
    is_visible_to_other_party BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_dispute_clarification_request_id ON dispute_clarification(request_id);
CREATE INDEX idx_dispute_clarification_author_id ON dispute_clarification(author_id);
CREATE INDEX idx_dispute_clarification_created_at ON dispute_clarification(created_at ASC);

-- Add a flag to track if dispute has clarifications
ALTER TABLE blood_request ADD COLUMN dispute_has_clarifications BOOLEAN DEFAULT FALSE;

COMMENT ON TABLE dispute_clarification IS 'Thread of messages for resolving donation disputes';
COMMENT ON COLUMN dispute_clarification.author_role IS 'Role of the person adding clarification: DONOR, REQUESTER, ADMIN';
COMMENT ON COLUMN dispute_clarification.is_visible_to_other_party IS 'If false, only visible to admins (for internal notes)';
