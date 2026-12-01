package io.github.arthursouto.prumo.application.usecase;

import io.github.arthursouto.prumo.application.port.out.EvidenceRepositoryPort;
import io.github.arthursouto.prumo.domain.exceptions.ForbiddenException;
import io.github.arthursouto.prumo.domain.exceptions.ResourceNotFoundException;
import io.github.arthursouto.prumo.domain.model.evidence.Evidence;
import io.github.arthursouto.prumo.domain.model.workspace.Permission;
import io.github.arthursouto.prumo.domain.model.workspace.Workspace;

import java.util.UUID;

/** Finds an evidence for a member of its workspace, and checks who can remove it: its author or an owner or admin of the workspace. */
public class EvidenceAccess {

    private final WorkspaceAccess access;
    private final EvidenceRepositoryPort evidenceRepository;

    public EvidenceAccess(WorkspaceAccess access, EvidenceRepositoryPort evidenceRepository) {
        this.access = access;
        this.evidenceRepository = evidenceRepository;
    }

    public Evidence visibleTo(UUID userId, UUID workspaceId, UUID evidenceId) {
        access.member(userId, workspaceId);

        return find(workspaceId, evidenceId);
    }

    public Evidence editableBy(UUID userId, UUID workspaceId, UUID evidenceId) {
        access.require(userId, workspaceId, Permission.EDIT_STORIES);

        return find(workspaceId, evidenceId);
    }

    public Evidence removableBy(UUID userId, UUID workspaceId, UUID evidenceId) {
        Workspace workspace = access.require(userId, workspaceId, Permission.EDIT_STORIES);
        Evidence evidence = find(workspaceId, evidenceId);

        if (!evidence.isUploadedBy(userId) && !workspace.can(userId, Permission.MANAGE_WORKSPACE)) {
            throw new ForbiddenException("Only the author or a workspace owner or admin can remove this evidence");
        }

        return evidence;
    }

    private Evidence find(UUID workspaceId, UUID evidenceId) {
        return evidenceRepository.findById(evidenceId)
                .filter(found -> found.getWorkspaceId().equals(workspaceId))
                .orElseThrow(() -> new ResourceNotFoundException("Evidence not found"));
    }
}
