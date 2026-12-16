-- V76: Multi-donor acceptance support
-- Allows multiple donors to accept a blood request (one unit per donor)
-- until the required quantity is met.

-- Create donor_acceptance table to track individual acceptances
CREATE TABLE donor_acceptance (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    request_id UUID NOT NULL REFERENCES blood_request(id) ON DELETE CASCADE,
    donor_id UUID NOT NULL REFERENCES app_user(id) ON DELETE CASCADE,
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    accepted_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    donated_at TIMESTAMP WITH TIME ZONE,
    withdrawn_at TIMESTAMP WITH TIME ZONE,
    withdrawal_reason VARCHAR(500),
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    version BIGINT NOT NULL DEFAULT 0,

    -- Each donor can only accept a request once
    CONSTRAINT uk_donor_acceptance_request_donor UNIQUE (request_id, donor_id),

    -- Status must be one of the valid values
    CONSTRAINT chk_donor_acceptance_status CHECK (status IN ('ACTIVE', 'DONATED', 'WITHDRAWN'))
);

-- Add computed count column to blood_request for efficient queries
ALTER TABLE blood_request
ADD COLUMN IF NOT EXISTS active_accepted_count INTEGER NOT NULL DEFAULT 0;

-- Create indexes for common queries
CREATE INDEX idx_donor_acceptance_request_id ON donor_acceptance(request_id);
CREATE INDEX idx_donor_acceptance_donor_id ON donor_acceptance(donor_id);
CREATE INDEX idx_donor_acceptance_status ON donor_acceptance(status);
CREATE INDEX idx_donor_acceptance_request_status ON donor_acceptance(request_id, status);

-- Comments for documentation
COMMENT ON TABLE donor_acceptance IS 'Tracks individual donor acceptances for blood requests. Each donor can accept at most 1 unit per request.';
COMMENT ON COLUMN donor_acceptance.status IS 'ACTIVE = committed to donate, DONATED = completed, WITHDRAWN = cancelled';
COMMENT ON COLUMN blood_request.active_accepted_count IS 'Count of ACTIVE acceptances. Updated on each acceptance change for query efficiency.';
