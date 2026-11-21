-- Request invitations: requester can invite specific donors to their blood request

CREATE TYPE invitation_status AS ENUM ('PENDING', 'ACCEPTED', 'DECLINED', 'WITHDRAWN', 'EXPIRED');

CREATE TABLE invitation (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    request_id UUID NOT NULL REFERENCES blood_request(id) ON DELETE CASCADE,
    donor_id UUID NOT NULL REFERENCES app_user(id) ON DELETE CASCADE,
    requester_id UUID NOT NULL REFERENCES app_user(id) ON DELETE CASCADE,
    status invitation_status NOT NULL DEFAULT 'PENDING',
    message TEXT, -- Personal message from requester
    decline_reason TEXT, -- Reason if donor declined
    invited_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    responded_at TIMESTAMP,
    expires_at TIMESTAMP, -- Auto-expire after 48 hours
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE(request_id, donor_id) -- One invitation per donor per request
);

CREATE INDEX idx_invitation_request ON invitation(request_id, status);
CREATE INDEX idx_invitation_donor ON invitation(donor_id, status);
CREATE INDEX idx_invitation_requester ON invitation(requester_id);
CREATE INDEX idx_invitation_pending ON invitation(status, expires_at) WHERE status = 'PENDING';

-- Rate limiting: track invitation sends per requester
CREATE TABLE invitation_rate_limit (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    requester_id UUID NOT NULL REFERENCES app_user(id) ON DELETE CASCADE,
    request_id UUID NOT NULL REFERENCES blood_request(id) ON DELETE CASCADE,
    invitations_sent INTEGER NOT NULL DEFAULT 0,
    window_start TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE(requester_id, request_id)
);

CREATE INDEX idx_invitation_rate_limit_window ON invitation_rate_limit(requester_id, window_start);

COMMENT ON TABLE invitation IS 'Targeted invitations from requesters to specific donors';
COMMENT ON COLUMN invitation.expires_at IS 'Auto-expire pending invitations after 48 hours';
COMMENT ON TABLE invitation_rate_limit IS 'Rate limit: 10 invitations per hour per request';
