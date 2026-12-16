-- Only runs on new databases. V49 creates user_block and data_export_request,
-- which V50 and V51 create again, so a new database stopped at V50. Databases
-- that are already past V49 skip this file (spring.flyway.ignore-migration-patterns).
DROP TABLE user_block;
DROP TABLE data_export_request;
