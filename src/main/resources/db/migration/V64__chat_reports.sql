-- Chat reports: users can report inappropriate conversations

CREATE TYPE report_reason AS ENUM (
    'SPAM',
    'HARASSMENT',
    'INAPPROPRIATE_CONTENT',
    'FAKE_REQUEST',
    'SCAM',
    'OTHER'
);

CREATE TYPE report_status AS ENUM ('PENDING', 'UNDER_REVIEW', 'RESOLVED', 'DISMISSED');

CREATE TABLE chat_report (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    chat_id UUID NOT NULL REFERENCES chat(id) ON DELETE CASCADE,
    reporter_id UUID NOT NULL REFERENCES app_user(id) ON DELETE CASCADE,
    reported_user_id UUID NOT NULL REFERENCES app_user(id) ON DELETE CASCADE,
    reason report_reason NOT NULL,
    description TEXT,
    status report_status NOT NULL DEFAULT 'PENDING',
    resolved_by UUID REFERENCES app_user(id), -- Admin who handled it
    resolved_at TIMESTAMP,
    resolution_notes TEXT,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_chat_report_chat ON chat_report(chat_id);
CREATE INDEX idx_chat_report_reporter ON chat_report(reporter_id);
CREATE INDEX idx_chat_report_reported_user ON chat_report(reported_user_id);
CREATE INDEX idx_chat_report_status ON chat_report(status, created_at);
CREATE INDEX idx_chat_report_pending ON chat_report(status) WHERE status = 'PENDING';

COMMENT ON TABLE chat_report IS 'User reports for inappropriate chat conversations';
COMMENT ON COLUMN chat_report.resolved_by IS 'Admin/moderator who resolved the report';
