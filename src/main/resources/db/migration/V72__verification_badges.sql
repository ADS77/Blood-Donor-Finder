-- V72: User verification badges and trust indicators
-- Reward frequent donors and verified users with badges to build trust

CREATE TYPE badge_type AS ENUM (
    'VERIFIED_USER',           -- Email/phone verified
    'VERIFIED_DONOR',          -- Identity verified by admin
    'FREQUENT_DONOR',          -- 5+ verified donations
    'LIFE_SAVER',              -- 10+ verified donations
    'HERO_DONOR',              -- 20+ verified donations
    'QUICK_RESPONDER',         -- Responds to invitations within 1 hour
    'RELIABLE',                -- High acceptance rate and low cancellation
    'TRUSTED_REQUESTER',       -- Multiple successful requests without disputes
    'COMMUNITY_HELPER',        -- Active in helping others
    'ORGANIZATION_VERIFIED'    -- Verified organization representative
);

CREATE TABLE user_badge (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES app_user(id) ON DELETE CASCADE,
    badge_type badge_type NOT NULL,

    -- Badge details
    awarded_reason TEXT,
    evidence_data JSONB, -- Supporting data (e.g., donation count, response time)

    -- Award metadata
    awarded_by UUID REFERENCES app_user(id), -- Admin who awarded (null if auto-awarded)
    awarded_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,

    -- Revocation
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    revoked_by UUID REFERENCES app_user(id),
    revoked_at TIMESTAMP,
    revoked_reason TEXT,

    -- Display settings
    display_order INTEGER NOT NULL DEFAULT 0, -- For user to order their badges
    is_public BOOLEAN NOT NULL DEFAULT TRUE,

    -- Prevent duplicate badges
    UNIQUE(user_id, badge_type)
);

CREATE INDEX idx_user_badge_user_id ON user_badge(user_id);
CREATE INDEX idx_user_badge_type ON user_badge(badge_type);
CREATE INDEX idx_user_badge_active ON user_badge(user_id, is_active, is_public) WHERE is_active = TRUE;
CREATE INDEX idx_user_badge_awarded_at ON user_badge(awarded_at DESC);

-- Badge criteria configuration
CREATE TABLE badge_criteria (
    badge_type badge_type PRIMARY KEY,
    display_name VARCHAR(100) NOT NULL,
    display_name_bn VARCHAR(100),
    description TEXT NOT NULL,
    description_bn TEXT,
    icon_url VARCHAR(500),
    color_hex VARCHAR(7), -- Badge color (e.g., '#FFD700' for gold)

    -- Auto-award criteria
    is_auto_awarded BOOLEAN NOT NULL DEFAULT FALSE,
    min_donations INTEGER,
    min_acceptance_rate DECIMAL(5, 2), -- Percentage (0-100)
    max_avg_response_hours INTEGER,
    min_completed_requests INTEGER,

    -- Display
    display_order INTEGER NOT NULL DEFAULT 0,
    is_active BOOLEAN NOT NULL DEFAULT TRUE,

    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

-- Insert default badge criteria
INSERT INTO badge_criteria (badge_type, display_name, display_name_bn, description, description_bn, color_hex, is_auto_awarded, display_order) VALUES
('VERIFIED_USER', 'Verified User', 'যাচাইকৃত ব্যবহারকারী', 'Email and phone number verified', 'ইমেল এবং ফোন নম্বর যাচাই করা হয়েছে', '#1E88E5', TRUE, 1),
('VERIFIED_DONOR', 'Verified Donor', 'যাচাইকৃত দাতা', 'Identity verified by administrator', 'প্রশাসক দ্বারা পরিচয় যাচাই করা হয়েছে', '#43A047', FALSE, 2),
('FREQUENT_DONOR', 'Frequent Donor', 'নিয়মিত দাতা', 'Completed 5+ verified donations', '৫+ যাচাইকৃত রক্তদান সম্পন্ন', '#FF6F00', TRUE, 3),
('LIFE_SAVER', 'Life Saver', 'জীবনরক্ষাকারী', 'Completed 10+ verified donations', '১০+ যাচাইকৃত রক্তদান সম্পন্ন', '#D32F2F', TRUE, 4),
('HERO_DONOR', 'Hero Donor', 'বীর দাতা', 'Completed 20+ verified donations', '২০+ যাচাইকৃত রক্তদান সম্পন্ন', '#8E24AA', TRUE, 5),
('QUICK_RESPONDER', 'Quick Responder', 'দ্রুত সাড়াদানকারী', 'Responds to invitations quickly', 'আমন্ত্রণে দ্রুত সাড়া দেন', '#00ACC1', TRUE, 6),
('RELIABLE', 'Reliable', 'নির্ভরযোগ্য', 'High acceptance rate and low cancellation', 'উচ্চ গ্রহণযোগ্যতা হার এবং কম বাতিলকরণ', '#7CB342', TRUE, 7),
('TRUSTED_REQUESTER', 'Trusted Requester', 'বিশ্বস্ত অনুরোধকারী', 'Multiple successful requests without disputes', 'বিতর্ক ছাড়াই একাধিক সফল অনুরোধ', '#5E35B1', TRUE, 8),
('COMMUNITY_HELPER', 'Community Helper', 'সম্প্রদায় সহায়ক', 'Active in helping others', 'অন্যদের সাহায্যে সক্রিয়', '#FDD835', FALSE, 9),
('ORGANIZATION_VERIFIED', 'Organization Verified', 'সংগঠন যাচাইকৃত', 'Verified organization representative', 'যাচাইকৃত সংগঠনের প্রতিনিধি', '#3949AB', FALSE, 10);

-- Add badge counts to user table
ALTER TABLE app_user ADD COLUMN badge_count INTEGER NOT NULL DEFAULT 0;

-- Trigger to update user badge count
CREATE OR REPLACE FUNCTION update_user_badge_count()
RETURNS TRIGGER AS $$
BEGIN
    UPDATE app_user
    SET badge_count = (SELECT COUNT(*) FROM user_badge WHERE user_id = NEW.user_id AND is_active = TRUE)
    WHERE id = NEW.user_id;
    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trigger_update_badge_count
AFTER INSERT OR UPDATE OR DELETE ON user_badge
FOR EACH ROW
EXECUTE FUNCTION update_user_badge_count();

COMMENT ON TABLE user_badge IS 'Verification badges and achievement awards for users';
COMMENT ON TABLE badge_criteria IS 'Configuration and criteria for badge types';
COMMENT ON COLUMN badge_criteria.is_auto_awarded IS 'If true, badge is automatically awarded when criteria are met';
COMMENT ON COLUMN user_badge.evidence_data IS 'JSON data supporting badge award (e.g., donation count, stats)';
