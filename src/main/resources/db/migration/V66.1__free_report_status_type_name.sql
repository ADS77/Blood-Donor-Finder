-- Only runs on new databases, like V49.1. V64 and V67 both create the type
-- report_status. V67.1 puts chat_report back on the shared type.
ALTER TYPE report_status RENAME TO chat_report_status;
