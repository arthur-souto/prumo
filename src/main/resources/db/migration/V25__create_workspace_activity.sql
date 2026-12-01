-- The administrative history of a workspace, apart from the history of its stories (story_activity): for now only
-- role changes (MEMBER_ROLE_CHANGED, from and to are the roles). Only owners and admins read it. Deleting the
-- workspace deletes its history; deleting a user keeps the entries, with the actor or the target set to null.
CREATE TABLE workspace_activity (
    id             UUID PRIMARY KEY,
    workspace_id   UUID        NOT NULL REFERENCES workspaces (id) ON DELETE CASCADE,
    actor_id       UUID        REFERENCES users (id) ON DELETE SET NULL,
    target_user_id UUID        REFERENCES users (id) ON DELETE SET NULL,
    type           VARCHAR(30) NOT NULL,
    from_value     VARCHAR(300),
    to_value       VARCHAR(300),
    created_at     TIMESTAMPTZ NOT NULL
);

CREATE INDEX idx_workspace_activity_workspace ON workspace_activity (workspace_id, created_at DESC);
