-- Only runs on new databases, like V49.1. V55 uses these for its distance and
-- name indexes but never installed them.
CREATE EXTENSION IF NOT EXISTS cube;
CREATE EXTENSION IF NOT EXISTS earthdistance;
CREATE EXTENSION IF NOT EXISTS pg_trgm;
