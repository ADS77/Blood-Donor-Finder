-- Badges are given automatically, based on the points history.

-- Set whenever points change, so the badges are checked again. Everyone is checked once.
ALTER TABLE reward_account ADD COLUMN badges_due BOOLEAN NOT NULL DEFAULT TRUE;
CREATE INDEX idx_reward_account_badges_due ON reward_account (updated_at) WHERE badges_due;

ALTER TABLE user_badge
    ALTER COLUMN awarded_at TYPE TIMESTAMP WITH TIME ZONE USING awarded_at AT TIME ZONE 'UTC',
    ALTER COLUMN revoked_at TYPE TIMESTAMP WITH TIME ZONE USING revoked_at AT TIME ZONE 'UTC';

-- Nothing reads this count, and the trigger locked the person's account row for it.
DROP TRIGGER trigger_update_badge_count ON user_badge;
DROP FUNCTION update_user_badge_count();
ALTER TABLE app_user DROP COLUMN badge_count;

-- A confirmed account and a checked blood report are shown on the profile already.
UPDATE badge_criteria SET is_auto_awarded = FALSE WHERE badge_type IN ('VERIFIED_USER', 'VERIFIED_DONOR');

INSERT INTO badge_criteria (badge_type, display_name, display_name_bn, description, description_bn, color_hex,
                            is_auto_awarded, display_order)
VALUES ('FIRST_DONATION', 'First Donation', 'প্রথম রক্তদান', 'Your first confirmed donation',
        'প্রথম নিশ্চিত রক্তদান', '#FB8C00', TRUE, 2);

UPDATE badge_criteria AS c
SET description = t.description, description_bn = t.description_bn, updated_at = NOW()
FROM (VALUES
    ('FREQUENT_DONOR', '5 confirmed donations', '৫টি নিশ্চিত রক্তদান'),
    ('LIFE_SAVER', '10 confirmed donations', '১০টি নিশ্চিত রক্তদান'),
    ('HERO_DONOR', '20 confirmed donations', '২০টি নিশ্চিত রক্তদান'),
    ('QUICK_RESPONDER', 'Accepted quickly and then donated, 3 times', 'দ্রুত সাড়া দিয়ে ৩ বার রক্তদান'),
    ('RELIABLE', '3 confirmed donations, and rarely withdrew after accepting',
     '৩টি নিশ্চিত রক্তদান, এবং রাজি হওয়ার পর খুব কমই সরে দাঁড়িয়েছেন'),
    ('TRUSTED_REQUESTER', '3 completed blood requests', '৩টি সম্পন্ন রক্তের অনুরোধ')
) AS t (badge_type, description, description_bn)
WHERE c.badge_type = t.badge_type;
