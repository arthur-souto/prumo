package io.github.arthursouto.prumo.application.usecase;

import io.github.arthursouto.prumo.application.port.in.UpdateWorkspaceUseCase;
import io.github.arthursouto.prumo.application.port.in.command.UpdateWorkspaceCommand;
import io.github.arthursouto.prumo.application.port.out.WorkspaceRepositoryPort;
import io.github.arthursouto.prumo.domain.exceptions.PermissionDeniedException;
import io.github.arthursouto.prumo.domain.exceptions.ResourceNotFoundException;
import io.github.arthursouto.prumo.domain.model.workspace.Permission;
import io.github.arthursouto.prumo.domain.model.workspace.Workspace;

public class UpdateWorkspaceService implements UpdateWorkspaceUseCase {

    private final WorkspaceRepositoryPort workspaceRepository;

    public UpdateWorkspaceService(WorkspaceRepositoryPort workspaceRepository) {
        this.workspaceRepository = workspaceRepository;
    }

    @Override
    public Workspace execute(UpdateWorkspaceCommand command) {
        Workspace workspace = workspaceRepository.findById(command.workspaceId())
                .filter(found -> found.hasMember(command.userId()))
                .orElseThrow(() -> new ResourceNotFoundException("Workspace not found"));

        if (!workspace.can(command.userId(), Permission.MANAGE_WORKSPACE)) {
            throw new PermissionDeniedException(Permission.MANAGE_WORKSPACE.name());
        }

        workspace.update(
                command.name().strip(),
                command.description() == null || command.description().isBlank()
                        ? null
                        : command.description().strip()
        );

        return workspaceRepository.save(workspace);
    }
}
