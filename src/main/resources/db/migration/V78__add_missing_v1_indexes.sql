-- V78: Add missing indexes for V1 release performance
-- Based on code review findings

-- ============================================================================
-- HIGH: Index on donation_record.donor_id for donor history queries
-- ============================================================================
CREATE INDEX IF NOT EXISTS idx_donation_record_donor_id
ON donation_record(donor_id);

-- ============================================================================
-- HIGH: Index on invitation.expires_at for expiration worker queries
-- Only for PENDING invitations that need to be expired
-- ============================================================================
CREATE INDEX IF NOT EXISTS idx_invitation_expires_at_pending
ON invitation(expires_at)
WHERE status = 'PENDING';

-- ============================================================================
-- MEDIUM: Index on request_schedule for donation reminder queries
-- Schedule time range queries for the reminder worker
-- ============================================================================
CREATE INDEX IF NOT EXISTS idx_request_schedule_scheduled_time
ON request_schedule(scheduled_time)
WHERE reminder_sent = FALSE;

-- ============================================================================
-- MEDIUM: Composite index for DonorAcceptance lookup by request and status
-- Used frequently in multi-donor acceptance logic
-- ============================================================================
CREATE INDEX IF NOT EXISTS idx_donor_acceptance_request_status
ON donor_acceptance(request_id, status);

-- ============================================================================
-- MEDIUM: Index on invitation.donor_id for incoming invitations query
-- ============================================================================
CREATE INDEX IF NOT EXISTS idx_invitation_donor_id
ON invitation(donor_id);

-- ============================================================================
-- LOW: Index on blood_request.requester_id for user's own requests
-- ============================================================================
CREATE INDEX IF NOT EXISTS idx_blood_request_requester_id
ON blood_request(requester_id);

-- Comments for documentation
COMMENT ON INDEX idx_donation_record_donor_id IS 'Speeds up donor history/profile queries';
COMMENT ON INDEX idx_invitation_expires_at_pending IS 'Partial index for invitation expiration worker';
COMMENT ON INDEX idx_request_schedule_scheduled_time IS 'Partial index for donation reminder worker';
COMMENT ON INDEX idx_donor_acceptance_request_status IS 'Speeds up multi-donor acceptance checks';
COMMENT ON INDEX idx_invitation_donor_id IS 'Speeds up incoming invitations query for donors';
COMMENT ON INDEX idx_blood_request_requester_id IS 'Speeds up my requests query';
