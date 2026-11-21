-- V51: Data export requests table for GDPR compliance
-- Users can request a complete export of their personal data

CREATE TYPE export_status AS ENUM ('PENDING', 'PROCESSING', 'COMPLETED', 'FAILED');

CREATE TABLE data_export_request (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES app_user(id) ON DELETE CASCADE,
    status export_status NOT NULL DEFAULT 'PENDING',
    request_ip VARCHAR(45),
    requested_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    started_at TIMESTAMP,
    completed_at TIMESTAMP,
    expires_at TIMESTAMP,
    download_url TEXT,
    file_size_bytes BIGINT,
    error_message TEXT,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_data_export_user ON data_export_request(user_id);
CREATE INDEX idx_data_export_status ON data_export_request(status);
CREATE INDEX idx_data_export_expires ON data_export_request(expires_at);

COMMENT ON TABLE data_export_request IS 'GDPR data export requests';
COMMENT ON COLUMN data_export_request.download_url IS 'Presigned URL to download export file (expires after 7 days)';
COMMENT ON COLUMN data_export_request.expires_at IS 'When the download URL expires';
