-- User's saved donor search criteria for quick re-searching

CREATE TABLE saved_search (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES app_user(id) ON DELETE CASCADE,
    name VARCHAR(100) NOT NULL, -- User-provided label "Emergency O+ in Dhaka"
    search_criteria JSONB NOT NULL, -- Stores blood group, location, radius, etc.
    result_count INTEGER, -- Last known result count (can be stale)
    last_searched_at TIMESTAMP,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_saved_search_user ON saved_search(user_id);
CREATE INDEX idx_saved_search_created ON saved_search(user_id, created_at DESC);

-- Limit: 10 saved searches per user (enforced in application layer)
COMMENT ON TABLE saved_search IS 'Users can save frequently used donor search criteria';
COMMENT ON COLUMN saved_search.search_criteria IS 'JSONB: {bloodGroup, latitude, longitude, radius, filters}';
