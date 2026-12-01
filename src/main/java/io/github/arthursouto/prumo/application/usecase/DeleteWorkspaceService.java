package io.github.arthursouto.prumo.application.usecase;

import io.github.arthursouto.prumo.application.port.in.DeleteWorkspaceUseCase;
import io.github.arthursouto.prumo.application.port.in.command.DeleteWorkspaceCommand;
import io.github.arthursouto.prumo.application.port.out.EvidenceRepositoryPort;
import io.github.arthursouto.prumo.application.port.out.EvidenceStoragePort;
import io.github.arthursouto.prumo.application.port.out.WorkspaceRepositoryPort;
import io.github.arthursouto.prumo.domain.exceptions.PermissionDeniedException;
import io.github.arthursouto.prumo.domain.exceptions.ResourceNotFoundException;
import io.github.arthursouto.prumo.domain.model.workspace.Permission;
import io.github.arthursouto.prumo.domain.model.workspace.Workspace;

import java.util.List;

/**
 * The database drops everything in the workspace with it; the evidence files are removed here, after the workspace is
 * gone, and so is its picture. A file that cannot be removed does not fail the request: the orphan cleanup removes it
 * later.
 */
public class DeleteWorkspaceService implements DeleteWorkspaceUseCase {

    private final WorkspaceRepositoryPort workspaceRepository;
    private final EvidenceRepositoryPort evidenceRepository;
    private final EvidenceStoragePort storage;
    private final AvatarImages images;

    public DeleteWorkspaceService(WorkspaceRepositoryPort workspaceRepository, EvidenceRepositoryPort evidenceRepository, EvidenceStoragePort storage,
                                  AvatarImages images) {
        this.workspaceRepository = workspaceRepository;
        this.evidenceRepository = evidenceRepository;
        this.storage = storage;
        this.images = images;
    }

    @Override
    public void execute(DeleteWorkspaceCommand command) {
        Workspace workspace = workspaceRepository.findById(command.workspaceId())
                .filter(found -> found.hasMember(command.userId()))
                .orElseThrow(() -> new ResourceNotFoundException("Workspace not found"));

        if (!workspace.can(command.userId(), Permission.DELETE_WORKSPACE)) {
            throw new PermissionDeniedException(Permission.DELETE_WORKSPACE.name());
        }

        List<String> keys = evidenceRepository.findKeysOfWorkspace(workspace.getId());

        workspaceRepository.deleteById(workspace.getId());
        images.discard(workspace.getAvatarUrl());

        for (String key : keys) {
            try {
                storage.delete(key);
            } catch (RuntimeException ignored) {
            }
        }
    }
}
