-- Images attached to a story. storage_key is the relative, opaque key of the file in the evidence storage
-- (never a URL or an absolute path). criterion_id points at a story_checklist_items row without a foreign key:
-- the items are rewritten on every story save, so the link is kept by the use cases instead.
CREATE TABLE story_evidences (
    id           UUID PRIMARY KEY,
    workspace_id UUID         NOT NULL REFERENCES workspaces (id) ON DELETE CASCADE,
    story_id     UUID         NOT NULL REFERENCES user_stories (id) ON DELETE CASCADE,
    criterion_id UUID,
    storage_key  VARCHAR(200) NOT NULL UNIQUE,
    content_type VARCHAR(100) NOT NULL,
    size_bytes   BIGINT       NOT NULL,
    sha256       VARCHAR(64)  NOT NULL,
    author_id    UUID         REFERENCES users (id) ON DELETE SET NULL,
    created_at   TIMESTAMPTZ  NOT NULL
);

CREATE INDEX idx_story_evidences_story ON story_evidences (story_id, created_at);
