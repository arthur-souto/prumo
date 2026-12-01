package io.github.arthursouto.prumo.application.usecase;

import io.github.arthursouto.prumo.application.port.in.LeaveWorkspaceUseCase;
import io.github.arthursouto.prumo.application.port.in.command.LeaveWorkspaceCommand;
import io.github.arthursouto.prumo.application.port.out.WorkspaceRepositoryPort;
import io.github.arthursouto.prumo.domain.model.workspace.Workspace;
import io.github.arthursouto.prumo.domain.model.workspace.WorkspaceMember;

public class LeaveWorkspaceService implements LeaveWorkspaceUseCase {

    private final WorkspaceAccess access;
    private final WorkspaceRepositoryPort workspaceRepository;

    public LeaveWorkspaceService(WorkspaceAccess access, WorkspaceRepositoryPort workspaceRepository) {
        this.access = access;
        this.workspaceRepository = workspaceRepository;
    }

    @Override
    public void execute(LeaveWorkspaceCommand command) {
        Workspace workspace = access.member(command.userId(), command.workspaceId());
        WorkspaceMember left = workspace.leave(command.userId());

        MemberDeparture.record(workspaceRepository, workspace.getId(), left.getUserId(), command.userId());
    }
}
