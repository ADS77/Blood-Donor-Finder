-- Only runs on new databases, see V66.1.
DROP INDEX idx_chat_report_pending;
ALTER TABLE chat_report ALTER COLUMN status DROP DEFAULT;
ALTER TABLE chat_report ALTER COLUMN status TYPE report_status USING status::text::report_status;
ALTER TABLE chat_report ALTER COLUMN status SET DEFAULT 'PENDING';
CREATE INDEX idx_chat_report_pending ON chat_report (status) WHERE status = 'PENDING';
DROP TYPE chat_report_status;
