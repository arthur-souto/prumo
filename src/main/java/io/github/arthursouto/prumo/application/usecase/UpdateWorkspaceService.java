package io.github.arthursouto.prumo.application.usecase;

import io.github.arthursouto.prumo.application.port.in.UpdateWorkspaceUseCase;
import io.github.arthursouto.prumo.application.port.in.command.UpdateWorkspaceCommand;
import io.github.arthursouto.prumo.application.port.out.WorkspaceRepositoryPort;
import io.github.arthursouto.prumo.domain.model.workspace.Permission;
import io.github.arthursouto.prumo.domain.model.workspace.Workspace;

public class UpdateWorkspaceService implements UpdateWorkspaceUseCase {

    private final WorkspaceAccess access;
    private final WorkspaceRepositoryPort workspaceRepository;

    public UpdateWorkspaceService(WorkspaceAccess access, WorkspaceRepositoryPort workspaceRepository) {
        this.access = access;
        this.workspaceRepository = workspaceRepository;
    }

    @Override
    public Workspace execute(UpdateWorkspaceCommand command) {
        Workspace workspace = access.require(command.userId(), command.workspaceId(), Permission.MANAGE_WORKSPACE);

        workspace.update(
                command.name().strip(),
                command.description() == null || command.description().isBlank()
                        ? null
                        : command.description().strip()
        );

        return workspaceRepository.save(workspace);
    }
}
