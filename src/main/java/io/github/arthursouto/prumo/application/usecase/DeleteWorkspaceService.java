package io.github.arthursouto.prumo.application.usecase;

import io.github.arthursouto.prumo.application.port.in.DeleteWorkspaceUseCase;
import io.github.arthursouto.prumo.application.port.in.command.DeleteWorkspaceCommand;
import io.github.arthursouto.prumo.application.port.out.EvidenceRepositoryPort;
import io.github.arthursouto.prumo.application.port.out.EvidenceStoragePort;
import io.github.arthursouto.prumo.application.port.out.WorkspaceRepositoryPort;
import io.github.arthursouto.prumo.domain.model.workspace.Permission;
import io.github.arthursouto.prumo.domain.model.workspace.Workspace;

import java.util.List;

/**
 * The database drops everything in the workspace with it; the evidence files are removed here, after the workspace is
 * gone, and so is its picture. A file that cannot be removed does not fail the request: the orphan cleanup removes it
 * later.
 */
public class DeleteWorkspaceService implements DeleteWorkspaceUseCase {

    private final WorkspaceAccess access;
    private final WorkspaceRepositoryPort workspaceRepository;
    private final EvidenceRepositoryPort evidenceRepository;
    private final EvidenceStoragePort storage;
    private final AvatarImages images;

    public DeleteWorkspaceService(WorkspaceAccess access, WorkspaceRepositoryPort workspaceRepository, EvidenceRepositoryPort evidenceRepository, EvidenceStoragePort storage,
                                  AvatarImages images) {
        this.access = access;
        this.workspaceRepository = workspaceRepository;
        this.evidenceRepository = evidenceRepository;
        this.storage = storage;
        this.images = images;
    }

    @Override
    public void execute(DeleteWorkspaceCommand command) {
        Workspace workspace = access.require(command.userId(), command.workspaceId(), Permission.DELETE_WORKSPACE);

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
