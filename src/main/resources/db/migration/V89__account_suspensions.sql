-- Admins can suspend an account and lift that again. Every suspension is kept.
ALTER TABLE app_user ADD COLUMN suspended BOOLEAN NOT NULL DEFAULT FALSE;

CREATE TABLE account_suspension (
    id           UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id      UUID NOT NULL REFERENCES app_user (id) ON DELETE CASCADE,
    reason       VARCHAR(300) NOT NULL,
    suspended_by UUID NOT NULL REFERENCES app_user (id),
    suspended_at TIMESTAMP WITH TIME ZONE NOT NULL,
    lift_reason  VARCHAR(300),
    lifted_by    UUID REFERENCES app_user (id),
    lifted_at    TIMESTAMP WITH TIME ZONE
);

CREATE INDEX idx_account_suspension_user ON account_suspension (user_id, suspended_at DESC);
CREATE UNIQUE INDEX uk_account_suspension_open ON account_suspension (user_id) WHERE lifted_at IS NULL;
