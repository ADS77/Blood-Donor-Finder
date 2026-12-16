-- V79: A request that needs several units is fulfilled by several donors, so a
-- donation is unique per request AND donor, not per request.

ALTER TABLE donation_record
    DROP CONSTRAINT IF EXISTS donation_record_blood_request_id_key;

ALTER TABLE donation_record
    ADD CONSTRAINT uk_donation_record_request_donor UNIQUE (blood_request_id, donor_id);

-- Approvals did not mark the acceptance as donated before this version.
UPDATE donor_acceptance da
SET status = 'DONATED',
    donated_at = dr.donated_at
FROM donation_record dr
WHERE dr.blood_request_id = da.request_id
  AND dr.donor_id = da.donor_id
  AND da.status = 'ACTIVE';

-- Withdrawing used to leave accepted_donor_id on the donor who withdrew.
UPDATE blood_request br
SET (accepted_donor_id, accepted_at) = (
        SELECT next_da.donor_id, next_da.accepted_at
        FROM donor_acceptance next_da
        WHERE next_da.request_id = br.id
          AND next_da.status = 'ACTIVE'
        ORDER BY next_da.accepted_at
        LIMIT 1)
FROM donor_acceptance withdrawn
WHERE withdrawn.request_id = br.id
  AND withdrawn.donor_id = br.accepted_donor_id
  AND withdrawn.status = 'WITHDRAWN'
  AND br.status IN ('PENDING', 'ACCEPTED');

COMMENT ON COLUMN blood_request.active_accepted_count IS
    'Units covered: ACTIVE plus DONATED acceptances. Drops only when a donor withdraws.';
