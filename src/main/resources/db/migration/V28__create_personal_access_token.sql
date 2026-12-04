CREATE TABLE personal_access_tokens (
                                        id           UUID        PRIMARY KEY,
                                        user_id      UUID        NOT NULL REFERENCES users (id) ON DELETE CASCADE,
                                        name         VARCHAR(80) NOT NULL,
                                        token_hash   VARCHAR(64) NOT NULL,
                                        token_hint   VARCHAR(8)  NOT NULL,
                                        scope        VARCHAR(10) NOT NULL,
                                        created_at   TIMESTAMPTZ NOT NULL,
                                        expires_at   TIMESTAMPTZ,
                                        last_used_at TIMESTAMPTZ,
                                        revoked_at   TIMESTAMPTZ,
                                        CONSTRAINT uq_personal_access_tokens_token_hash UNIQUE (token_hash),
                                        CONSTRAINT ck_personal_access_tokens_scope CHECK (scope IN ('READ', 'WRITE'))
);

CREATE INDEX idx_personal_access_tokens_user_id ON personal_access_tokens (user_id);