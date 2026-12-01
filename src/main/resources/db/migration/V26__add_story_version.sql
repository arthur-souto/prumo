-- Optimistic-lock token of a story: every write to the row bumps it (JPA @Version). A client that edits a story sends
-- the version it saw, so a save from an outdated copy is detected instead of overwriting a colleague's change.
ALTER TABLE user_stories
    ADD COLUMN version BIGINT NOT NULL DEFAULT 0;
