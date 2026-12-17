-- When the blood is needed, as the requester entered it. Until now only the expiry was kept,
-- which can be later. Older requests stay empty.
ALTER TABLE blood_request ADD COLUMN needed_by TIMESTAMP WITH TIME ZONE;
