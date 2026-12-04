-- Which AI agents connected to the MCP server with each personal access token: one row per token and client.
CREATE TABLE agent_connections (
    token_id          UUID         NOT NULL REFERENCES personal_access_tokens (id) ON DELETE CASCADE,
    client_name       VARCHAR(100) NOT NULL,
    client_version    VARCHAR(50),
    last_connected_at TIMESTAMPTZ  NOT NULL,
    PRIMARY KEY (token_id, client_name)
);
