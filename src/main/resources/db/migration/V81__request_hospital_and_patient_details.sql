-- V81: The request form asks for these, but they were never stored. All optional:
-- existing requests have none. Patient name and instructions are only shown to
-- the requester and donors who accepted.

ALTER TABLE blood_request
    ADD COLUMN hospital_name VARCHAR(200),
    ADD COLUMN patient_name  VARCHAR(100),
    ADD COLUMN instructions  VARCHAR(300);
