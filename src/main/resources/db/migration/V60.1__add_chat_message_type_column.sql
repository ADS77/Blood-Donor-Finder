-- Only runs on new databases, like V49.1. V61 indexes this column, which was
-- only added by V75.
ALTER TABLE chat_message ADD COLUMN message_type VARCHAR(20) NOT NULL DEFAULT 'TEXT';
