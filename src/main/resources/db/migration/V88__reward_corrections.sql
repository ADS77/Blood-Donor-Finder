-- Admins can add, take away or reverse points. They add an entry like every
-- other change; the note is shown to the person whose points changed.
ALTER TABLE reward_entry
    ADD COLUMN note       VARCHAR(300),
    ADD COLUMN created_by UUID;
