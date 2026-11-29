ALTER TABLE email_outbox
    ADD COLUMN event_key VARCHAR(100) CHARACTER SET ascii COLLATE ascii_bin NULL,
    ADD CONSTRAINT uk_email_outbox_event UNIQUE (event_key);
