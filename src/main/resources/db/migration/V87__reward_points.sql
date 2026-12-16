-- Points for donors and requesters. They are recognition only and are kept
-- apart from the star ratings.

-- Who confirmed the donation. NULL for donations from before this version.
ALTER TABLE donation_record ADD COLUMN confirmation VARCHAR(20);

-- What happened, saved together with the action and turned into points later.
CREATE TABLE reward_event (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    type            VARCHAR(40) NOT NULL,
    source_id       UUID NOT NULL,
    started_at      TIMESTAMP WITH TIME ZONE,
    occurred_at     TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    attempts        INTEGER NOT NULL DEFAULT 0,
    next_attempt_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    processed_at    TIMESTAMP WITH TIME ZONE,
    last_error      VARCHAR(500)
);

CREATE INDEX idx_reward_event_due ON reward_event (next_attempt_at) WHERE processed_at IS NULL;

-- Every edit adds a version, so an old entry can be traced to the rule it used.
CREATE TABLE reward_rule (
    id            UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    code          VARCHAR(40) NOT NULL,
    rule_version  INTEGER NOT NULL,
    points        INTEGER NOT NULL CHECK (points >= 0),
    limit_minutes INTEGER CHECK (limit_minutes > 0),
    enabled       BOOLEAN NOT NULL DEFAULT TRUE,
    created_by    UUID,
    created_at    TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    CONSTRAINT uk_reward_rule_version UNIQUE (code, rule_version)
);

INSERT INTO reward_rule (code, rule_version, points, limit_minutes) VALUES
    ('DONATION_CONFIRMED',   1, 100, NULL),
    ('ACCEPTED_VERY_FAST',   1,  30, 15),
    ('ACCEPTED_FAST',        1,  20, 60),
    ('ACCEPTED_SOON',        1,  10, 360),
    ('URGENT_REQUEST',       1,  20, NULL),
    ('CRITICAL_REQUEST',     1,  40, NULL),
    ('RARE_BLOOD_GROUP',     1,  20, NULL),
    ('CHECKED_BLOOD_REPORT', 1,  15, NULL),
    ('FIRST_DONATION',       1,  50, NULL),
    ('FIVE_STARS',           1,  20, NULL),
    ('FOUR_STARS',           1,  10, NULL),
    ('REQUEST_COMPLETED',    1,  20, NULL),
    ('CLAIM_ANSWERED',       1,  10, 1440),
    ('DONOR_RATED',          1,   5, NULL),
    ('GOOD_REQUESTER',       1,   5, NULL),
    ('BLOOD_REPORT_APPROVED',1, 150, NULL),
    ('PROFILE_COMPLETED',    1,  20, NULL);

-- The ledger. Rows are only ever added.
CREATE TABLE reward_entry (
    id           UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id      UUID NOT NULL REFERENCES app_user (id) ON DELETE CASCADE,
    code         VARCHAR(40) NOT NULL,
    source_id    UUID NOT NULL,
    points       INTEGER NOT NULL,
    rule_version INTEGER NOT NULL,
    created_at   TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    CONSTRAINT uk_reward_entry_once UNIQUE (user_id, code, source_id)
);

CREATE INDEX idx_reward_entry_user_created ON reward_entry (user_id, created_at DESC);

CREATE TABLE reward_account (
    user_id    UUID PRIMARY KEY REFERENCES app_user (id) ON DELETE CASCADE,
    points     BIGINT NOT NULL DEFAULT 0,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW()
);

-- Earlier donations earn the base points, approved blood reports their bonus.
INSERT INTO reward_event (type, source_id, occurred_at)
SELECT 'DONATION_CONFIRMED', id, created_at FROM donation_record;

INSERT INTO reward_event (type, source_id)
SELECT 'BLOOD_REPORT_APPROVED', id FROM app_user WHERE document_verified;
