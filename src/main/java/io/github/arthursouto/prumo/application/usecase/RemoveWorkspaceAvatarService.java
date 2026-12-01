package io.github.arthursouto.prumo.application.usecase;

import io.github.arthursouto.prumo.application.port.in.RemoveWorkspaceAvatarUseCase;
import io.github.arthursouto.prumo.application.port.in.command.RemoveWorkspaceAvatarCommand;
import io.github.arthursouto.prumo.application.port.out.WorkspaceRepositoryPort;
import io.github.arthursouto.prumo.domain.model.workspace.Workspace;

public class RemoveWorkspaceAvatarService implements RemoveWorkspaceAvatarUseCase {

    private final WorkspaceAccess access;
    private final WorkspaceRepositoryPort workspaceRepository;
    private final AvatarImages images;

    public RemoveWorkspaceAvatarService(WorkspaceAccess access, WorkspaceRepositoryPort workspaceRepository, AvatarImages images) {
        this.access = access;
        this.workspaceRepository = workspaceRepository;
        this.images = images;
    }

    @Override
    public Workspace execute(RemoveWorkspaceAvatarCommand command) {
        Workspace workspace = access.editor(command.userId(), command.workspaceId());
        String previous = workspace.getAvatarUrl();

        if (previous == null) {
            return workspace;
        }

        workspace.changeAvatarUrl(null);
        Workspace saved = workspaceRepository.save(workspace);
        images.discard(previous);

        return saved;
    }
}
