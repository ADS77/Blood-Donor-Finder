-- V53: Self-reported donation history
-- Users can manually add their past donations for record-keeping

CREATE TABLE self_reported_donation (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES app_user(id) ON DELETE CASCADE,
    donation_date DATE NOT NULL,
    location VARCHAR(500),
    hospital_name VARCHAR(255),
    blood_group VARCHAR(10),
    units DECIMAL(4,2),
    notes TEXT,
    verified BOOLEAN NOT NULL DEFAULT false,
    verified_by UUID REFERENCES app_user(id),
    verified_at TIMESTAMP,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_self_donation_user ON self_reported_donation(user_id);
CREATE INDEX idx_self_donation_date ON self_reported_donation(donation_date DESC);
CREATE INDEX idx_self_donation_verified ON self_reported_donation(verified);

COMMENT ON TABLE self_reported_donation IS 'User-submitted donation history (not from app requests)';
COMMENT ON COLUMN self_reported_donation.verified IS 'Whether donation was verified by admin/moderator';
COMMENT ON COLUMN self_reported_donation.units IS 'Blood units donated (typically 1 or 2)';
