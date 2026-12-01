-- Deleting the account of whoever connected a repository used to delete the repository too, and with it the links of
-- its pull requests to stories and subtasks. Now the repository stays without a connector: it stops syncing
-- (CONNECTOR_LEFT) until an owner or admin syncs it with their own token.
ALTER TABLE connected_repositories
    DROP CONSTRAINT connected_repositories_connected_by_fkey,
    ALTER COLUMN connected_by DROP NOT NULL,
    ADD CONSTRAINT fk_connected_repositories_connected_by
        FOREIGN KEY (connected_by) REFERENCES users (id) ON DELETE SET NULL;
