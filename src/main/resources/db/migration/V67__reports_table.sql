-- V67: Universal reporting system for users, requests, and content
-- Allows users to report inappropriate behavior, spam, or policy violations

CREATE TYPE report_entity_type AS ENUM ('USER', 'REQUEST', 'CHAT', 'COMMENT');

CREATE TYPE report_status AS ENUM ('PENDING', 'UNDER_REVIEW', 'RESOLVED', 'DISMISSED');

CREATE TYPE report_category AS ENUM (
    'SPAM',
    'HARASSMENT',
    'FAKE_REQUEST',
    'INAPPROPRIATE_CONTENT',
    'SCAM',
    'IMPERSONATION',
    'VIOLENT_CONTENT',
    'OTHER'
);

CREATE TABLE report (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    reporter_id UUID NOT NULL REFERENCES app_user(id) ON DELETE CASCADE,
    reported_entity_type report_entity_type NOT NULL,
    reported_entity_id UUID NOT NULL, -- Can reference user, request, chat, etc.
    reported_user_id UUID REFERENCES app_user(id), -- The user being reported (may be null for requests)
    category report_category NOT NULL,
    description TEXT,
    status report_status NOT NULL DEFAULT 'PENDING',
    priority INTEGER NOT NULL DEFAULT 1, -- 1=low, 2=medium, 3=high, 4=urgent

    -- Resolution fields
    reviewed_by UUID REFERENCES app_user(id),
    reviewed_at TIMESTAMP,
    resolution_notes TEXT,
    action_taken VARCHAR(100), -- 'WARNED', 'SUSPENDED', 'BANNED', 'CONTENT_REMOVED', 'NO_ACTION'

    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,

    -- Prevent duplicate reports from same user for same entity
    UNIQUE(reporter_id, reported_entity_type, reported_entity_id)
);

CREATE INDEX idx_report_reporter_id ON report(reporter_id);
CREATE INDEX idx_report_entity ON report(reported_entity_type, reported_entity_id);
CREATE INDEX idx_report_reported_user_id ON report(reported_user_id) WHERE reported_user_id IS NOT NULL;
CREATE INDEX idx_report_status ON report(status) WHERE status IN ('PENDING', 'UNDER_REVIEW');
CREATE INDEX idx_report_priority ON report(priority DESC, created_at ASC);
CREATE INDEX idx_report_created_at ON report(created_at DESC);

COMMENT ON TABLE report IS 'Universal reporting system for users, content, and requests';
COMMENT ON COLUMN report.reported_entity_type IS 'Type of entity being reported';
COMMENT ON COLUMN report.priority IS 'Report priority: 1=low, 2=medium, 3=high, 4=urgent';
