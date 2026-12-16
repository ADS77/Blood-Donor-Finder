-- The application writes these values as text. Existing databases already have
-- text columns; databases created by the migrations have native enums, where
-- every insert failed (registration included). Works on either shape.
DO $$
DECLARE
    col RECORD;
BEGIN
    FOR col IN
        SELECT c.table_name, c.column_name
        FROM information_schema.columns c
        JOIN (VALUES
            ('pii_tokens', 'pii_type'),
            ('chat_report', 'reason'),
            ('report', 'category'),
            ('report', 'reported_entity_type'),
            ('geo_place', 'place_type'),
            ('organization', 'type'),
            ('organization', 'verification_status'),
            ('organization_blood_stock', 'stock_level'),
            ('organization_stock_history', 'old_stock_level'),
            ('organization_stock_history', 'new_stock_level'),
            ('badge_criteria', 'badge_type'),
            ('user_badge', 'badge_type'),
            ('rate_limit_config', 'action_type'),
            ('rate_limit_tracker', 'action_type')
        ) AS stored_as_text (table_name, column_name) USING (table_name, column_name)
        WHERE c.table_schema = current_schema() AND c.data_type = 'USER-DEFINED'
    LOOP
        EXECUTE format('ALTER TABLE %I ALTER COLUMN %I DROP DEFAULT', col.table_name, col.column_name);
        EXECUTE format('ALTER TABLE %I ALTER COLUMN %I TYPE VARCHAR(255) USING %I::text',
                       col.table_name, col.column_name, col.column_name);
    END LOOP;
END $$;

ALTER TABLE organization ALTER COLUMN verification_status SET DEFAULT 'PENDING';
ALTER TABLE app_user ALTER COLUMN geo_last_error TYPE VARCHAR(500);
