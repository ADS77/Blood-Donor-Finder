-- Draft blood requests that can be saved and published later

CREATE TABLE request_draft (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES app_user(id) ON DELETE CASCADE,
    title VARCHAR(255),
    draft_data JSONB NOT NULL, -- Full request payload: blood group, location, urgency, etc.
    estimated_reach INTEGER, -- Projected donor count from preview
    last_previewed_at TIMESTAMP,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_request_draft_user ON request_draft(user_id);
CREATE INDEX idx_request_draft_updated ON request_draft(user_id, updated_at DESC);

-- Limit: 5 drafts per user (enforced in application layer)
-- Auto-delete drafts older than 30 days via scheduled job

COMMENT ON TABLE request_draft IS 'Unpublished blood requests that users can refine before posting';
COMMENT ON COLUMN request_draft.draft_data IS 'JSONB: Complete CreateBloodRequestDto payload';
COMMENT ON COLUMN request_draft.estimated_reach IS 'Number of eligible donors from last preview (cached)';
