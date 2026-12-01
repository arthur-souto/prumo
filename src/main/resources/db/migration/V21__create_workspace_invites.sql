-- Invitations to join a workspace through a link. Only the SHA-256 of the link's token is stored (token_hash), never
-- the token itself. email is optional and lower case: when set, only the account with that e-mail can accept.
-- The state is not a column: an invite is accepted (accepted_at), revoked (revoked_at), expired (expires_at in the
-- past) or pending. accepted_at and revoked_at are set by conditional updates, so a token is used at most once.
CREATE TABLE workspace_invites (
    id           UUID PRIMARY KEY,
    workspace_id UUID         NOT NULL REFERENCES workspaces (id) ON DELETE CASCADE,
    email        VARCHAR(255),
    role         VARCHAR(20)  NOT NULL,
    token_hash   VARCHAR(64)  NOT NULL,
    invited_by   UUID         REFERENCES users (id) ON DELETE SET NULL,
    created_at   TIMESTAMPTZ  NOT NULL,
    expires_at   TIMESTAMPTZ  NOT NULL,
    accepted_at  TIMESTAMPTZ,
    accepted_by  UUID         REFERENCES users (id) ON DELETE SET NULL,
    revoked_at   TIMESTAMPTZ,
    CONSTRAINT uq_workspace_invites_token_hash UNIQUE (token_hash),
    CONSTRAINT ck_workspace_invites_role CHECK (role IN ('ADMIN', 'MEMBER'))
);

CREATE INDEX idx_workspace_invites_workspace ON workspace_invites (workspace_id, created_at);
CREATE INDEX idx_workspace_invites_email ON workspace_invites (email);

-- At most one open invite per e-mail in a workspace, even when two admins invite the same address at once.
CREATE UNIQUE INDEX uq_workspace_invites_open_email ON workspace_invites (workspace_id, email)
    WHERE email IS NOT NULL AND accepted_at IS NULL AND revoked_at IS NULL;
