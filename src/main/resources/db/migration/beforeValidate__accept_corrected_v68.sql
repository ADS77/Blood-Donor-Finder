-- V68 could not run on a new database: an index condition used the current time.
-- The condition was removed. This accepts the corrected file on databases that
-- recorded the old one; nothing else about the history changes.
DO $$
BEGIN
    IF to_regclass('flyway_schema_history') IS NOT NULL THEN
        UPDATE flyway_schema_history SET checksum = -448289615
        WHERE version = '68' AND checksum = -663537201;
    END IF;
END $$;
