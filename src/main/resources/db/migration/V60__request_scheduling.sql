-- Scheduled donation appointments: track agreed time/location for donation

CREATE TABLE request_schedule (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    request_id UUID NOT NULL REFERENCES blood_request(id) ON DELETE CASCADE,
    donor_id UUID NOT NULL REFERENCES app_user(id) ON DELETE CASCADE,
    requester_id UUID NOT NULL REFERENCES app_user(id) ON DELETE CASCADE,
    scheduled_time TIMESTAMP NOT NULL,
    location_name VARCHAR(255), -- Hospital/blood bank name
    location_address TEXT,
    location_latitude DECIMAL(10, 8),
    location_longitude DECIMAL(11, 8),
    notes TEXT, -- Additional instructions
    is_confirmed BOOLEAN NOT NULL DEFAULT false,
    confirmed_at TIMESTAMP,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_request_schedule_request ON request_schedule(request_id);
CREATE INDEX idx_request_schedule_donor ON request_schedule(donor_id);
CREATE INDEX idx_request_schedule_time ON request_schedule(scheduled_time);
CREATE INDEX idx_request_schedule_pending ON request_schedule(is_confirmed, scheduled_time) WHERE is_confirmed = false;

COMMENT ON TABLE request_schedule IS 'Agreed donation appointments with time and location';
COMMENT ON COLUMN request_schedule.is_confirmed IS 'Both parties have confirmed the appointment';
