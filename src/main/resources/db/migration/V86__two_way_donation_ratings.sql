-- Donor and requester rate each other. A rating stays hidden until both have
-- rated or the time to rate is over, so nobody can answer a bad rating with one.
CREATE TABLE donation_rating (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    donation_id UUID NOT NULL REFERENCES donation_record (id) ON DELETE CASCADE,
    rater_id    UUID NOT NULL REFERENCES app_user (id) ON DELETE CASCADE,
    ratee_id    UUID NOT NULL REFERENCES app_user (id) ON DELETE CASCADE,
    stars       INTEGER NOT NULL CHECK (stars BETWEEN 1 AND 5),
    comment     VARCHAR(500),
    created_at  TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    revealed_at TIMESTAMP WITH TIME ZONE,
    CONSTRAINT uk_donation_rating_once UNIQUE (donation_id, rater_id)
);

CREATE INDEX idx_donation_rating_ratee ON donation_rating (ratee_id);
CREATE INDEX idx_donation_rating_hidden ON donation_rating (donation_id) WHERE revealed_at IS NULL;

-- Ratings given before this version were visible at once and are in the averages.
INSERT INTO donation_rating (donation_id, rater_id, ratee_id, stars, comment, created_at, revealed_at)
SELECT id, requester_id, donor_id, rating, review, created_at, created_at
FROM donation_record
WHERE rating IS NOT NULL;
