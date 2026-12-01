-- Profile pictures of people and workspaces, uploaded in the app. They are small (the upload is capped), so they live in
-- the database and go with its backups. users.avatar_url and workspaces.avatar_url point to /api/v1/avatars/{id}; a
-- GitHub avatar stays an external URL in users.avatar_url. A replaced or removed picture is deleted with it.
CREATE TABLE avatars (
    id           UUID PRIMARY KEY,
    content      BYTEA        NOT NULL,
    content_type VARCHAR(50)  NOT NULL,
    created_at   TIMESTAMPTZ  NOT NULL
);

ALTER TABLE workspaces ADD COLUMN avatar_url VARCHAR(500);
