-- V80: A request can have several donors, and each one talks to the requester
-- privately, so a chat is unique per request AND donor, not per request.

ALTER TABLE chat
    DROP CONSTRAINT IF EXISTS chat_request_id_key;

ALTER TABLE chat
    ADD CONSTRAINT uk_chat_request_donor UNIQUE (request_id, donor_id);
