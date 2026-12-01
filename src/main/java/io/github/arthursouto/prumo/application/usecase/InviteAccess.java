package io.github.arthursouto.prumo.application.usecase;

import io.github.arthursouto.prumo.application.port.out.WorkspaceInviteRepositoryPort;
import io.github.arthursouto.prumo.domain.exceptions.ResourceNotFoundException;
import io.github.arthursouto.prumo.domain.model.workspace.Permission;
import io.github.arthursouto.prumo.domain.model.workspace.WorkspaceInvite;

import java.util.UUID;

/** Finds an invite for someone who manages its workspace. An invite of another workspace is just not found. */
public class InviteAccess {

    private final WorkspaceAccess access;
    private final WorkspaceInviteRepositoryPort inviteRepository;

    public InviteAccess(WorkspaceAccess access, WorkspaceInviteRepositoryPort inviteRepository) {
        this.access = access;
        this.inviteRepository = inviteRepository;
    }

    public WorkspaceInvite managed(UUID userId, UUID workspaceId, UUID inviteId) {
        access.require(userId, workspaceId, Permission.MANAGE_MEMBERS);

        return inviteRepository.findById(inviteId)
                .filter(invite -> invite.getWorkspaceId().equals(workspaceId))
                .orElseThrow(() -> new ResourceNotFoundException("Invite not found"));
    }
}
