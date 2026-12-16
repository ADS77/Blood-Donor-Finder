-- Only runs on new databases, see V69.1.
ALTER TABLE organization_blood_stock ALTER COLUMN blood_group TYPE VARCHAR(255);
ALTER TABLE organization_stock_history ALTER COLUMN blood_group TYPE VARCHAR(255);
DROP DOMAIN blood_group;
