package io.github.arthursouto.prumo.application.usecase;

import io.github.arthursouto.prumo.application.port.in.ChangeWorkspaceAvatarUseCase;
import io.github.arthursouto.prumo.application.port.in.command.ChangeWorkspaceAvatarCommand;
import io.github.arthursouto.prumo.application.port.out.WorkspaceRepositoryPort;
import io.github.arthursouto.prumo.domain.model.workspace.Workspace;

public class ChangeWorkspaceAvatarService implements ChangeWorkspaceAvatarUseCase {

    private final WorkspaceAccess access;
    private final WorkspaceRepositoryPort workspaceRepository;
    private final AvatarImages images;

    public ChangeWorkspaceAvatarService(WorkspaceAccess access, WorkspaceRepositoryPort workspaceRepository, AvatarImages images) {
        this.access = access;
        this.workspaceRepository = workspaceRepository;
        this.images = images;
    }

    @Override
    public Workspace execute(ChangeWorkspaceAvatarCommand command) {
        Workspace workspace = access.editor(command.userId(), command.workspaceId());
        String previous = workspace.getAvatarUrl();
        String url = images.store(command.content());
        Workspace saved;

        workspace.changeAvatarUrl(url);

        try {
            saved = workspaceRepository.save(workspace);
        } catch (RuntimeException exception) {
            images.discard(url);
            throw exception;
        }

        images.discard(previous);

        return saved;
    }
}
