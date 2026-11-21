-- V65: Add evidence upload capability for donation verification
-- Allows donors to submit photos of receipts/slips as proof of donation

CREATE TABLE donation_evidence (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    donation_id UUID NOT NULL REFERENCES blood_request(id) ON DELETE CASCADE,
    uploader_id UUID NOT NULL REFERENCES app_user(id) ON DELETE CASCADE,
    file_url VARCHAR(500) NOT NULL,
    file_type VARCHAR(50) NOT NULL, -- 'RECEIPT', 'SLIP', 'PHOTO', 'DOCUMENT'
    file_size_bytes BIGINT,
    mime_type VARCHAR(100),
    description TEXT,
    is_verified BOOLEAN NOT NULL DEFAULT FALSE,
    verified_by UUID REFERENCES app_user(id),
    verified_at TIMESTAMP,
    rejection_reason TEXT,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_donation_evidence_donation_id ON donation_evidence(donation_id);
CREATE INDEX idx_donation_evidence_uploader_id ON donation_evidence(uploader_id);
CREATE INDEX idx_donation_evidence_created_at ON donation_evidence(created_at DESC);
CREATE INDEX idx_donation_evidence_is_verified ON donation_evidence(is_verified) WHERE is_verified = FALSE;

COMMENT ON TABLE donation_evidence IS 'Photos and documents uploaded as proof of blood donation';
COMMENT ON COLUMN donation_evidence.file_type IS 'Type of evidence: RECEIPT, SLIP, PHOTO, DOCUMENT';
COMMENT ON COLUMN donation_evidence.is_verified IS 'Admin verification status';
