-- Workspaces gain the VIEWER role (read-only). workspace_members.role has no check constraint, so members need no
-- change and every existing role is kept as it is. Invites restricted their role to ADMIN and MEMBER, so the check now
-- also allows VIEWER; OWNER is still refused, because a workspace has a single owner.
ALTER TABLE workspace_invites
    DROP CONSTRAINT ck_workspace_invites_role,
    ADD CONSTRAINT ck_workspace_invites_role CHECK (role IN ('ADMIN', 'MEMBER', 'VIEWER'));
