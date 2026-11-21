-- V71: Allow users to follow organizations for stock updates
-- Users receive notifications when their followed blood banks have stock availability

CREATE TABLE organization_follow (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES app_user(id) ON DELETE CASCADE,
    organization_id UUID NOT NULL REFERENCES organization(id) ON DELETE CASCADE,
    notify_on_stock_update BOOLEAN NOT NULL DEFAULT TRUE,
    notify_blood_groups JSONB, -- Array of blood groups user is interested in
    followed_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,

    -- Prevent duplicate follows
    UNIQUE(user_id, organization_id)
);

CREATE INDEX idx_org_follow_user_id ON organization_follow(user_id);
CREATE INDEX idx_org_follow_organization_id ON organization_follow(organization_id);
CREATE INDEX idx_org_follow_notifications ON organization_follow(organization_id, notify_on_stock_update)
    WHERE notify_on_stock_update = TRUE;

-- Organization reviews and ratings
CREATE TABLE organization_review (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id UUID NOT NULL REFERENCES organization(id) ON DELETE CASCADE,
    reviewer_id UUID NOT NULL REFERENCES app_user(id) ON DELETE CASCADE,
    rating INTEGER NOT NULL CHECK (rating >= 1 AND rating <= 5),
    comment TEXT,
    is_verified_visit BOOLEAN NOT NULL DEFAULT FALSE, -- User actually visited/donated
    helpful_count INTEGER NOT NULL DEFAULT 0,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,

    -- One review per user per organization
    UNIQUE(organization_id, reviewer_id)
);

CREATE INDEX idx_org_review_organization_id ON organization_review(organization_id);
CREATE INDEX idx_org_review_reviewer_id ON organization_review(reviewer_id);
CREATE INDEX idx_org_review_rating ON organization_review(rating DESC);
CREATE INDEX idx_org_review_created_at ON organization_review(created_at DESC);

-- Trigger to update organization rating and counts
CREATE OR REPLACE FUNCTION update_organization_stats()
RETURNS TRIGGER AS $$
BEGIN
    UPDATE organization
    SET rating = (SELECT AVG(rating)::DECIMAL(3,2) FROM organization_review WHERE organization_id = NEW.organization_id),
        review_count = (SELECT COUNT(*) FROM organization_review WHERE organization_id = NEW.organization_id),
        updated_at = CURRENT_TIMESTAMP
    WHERE id = NEW.organization_id;
    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trigger_update_org_stats_after_review
AFTER INSERT OR UPDATE OR DELETE ON organization_review
FOR EACH ROW
EXECUTE FUNCTION update_organization_stats();

COMMENT ON TABLE organization_follow IS 'Users following organizations for blood stock updates';
COMMENT ON TABLE organization_review IS 'User reviews and ratings for organizations';
COMMENT ON COLUMN organization_follow.notify_blood_groups IS 'Array of blood groups to receive notifications for';
