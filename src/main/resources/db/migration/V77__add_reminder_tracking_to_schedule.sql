-- V77: Add reminder tracking columns to request_schedule
-- Needed for DonationReminderWorker to prevent duplicate reminder notifications

ALTER TABLE request_schedule
ADD COLUMN IF NOT EXISTS reminder_sent BOOLEAN NOT NULL DEFAULT FALSE;

ALTER TABLE request_schedule
ADD COLUMN IF NOT EXISTS reminder_sent_at TIMESTAMP WITH TIME ZONE;

-- Index for the reminder worker query
CREATE INDEX IF NOT EXISTS idx_request_schedule_reminder
ON request_schedule(reminder_sent, scheduled_time)
WHERE reminder_sent = FALSE;

COMMENT ON COLUMN request_schedule.reminder_sent IS 'Whether the 24-hour reminder notification was sent';
COMMENT ON COLUMN request_schedule.reminder_sent_at IS 'When the reminder notification was sent';
