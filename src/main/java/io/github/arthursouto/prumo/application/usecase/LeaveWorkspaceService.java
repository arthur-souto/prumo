package io.github.arthursouto.prumo.application.usecase;

import io.github.arthursouto.prumo.application.port.in.LeaveWorkspaceUseCase;
import io.github.arthursouto.prumo.application.port.in.command.LeaveWorkspaceCommand;
import io.github.arthursouto.prumo.application.port.out.RealtimePublisherPort;
import io.github.arthursouto.prumo.application.port.out.WorkspaceRepositoryPort;
import io.github.arthursouto.prumo.domain.model.workspace.Workspace;
import io.github.arthursouto.prumo.domain.model.workspace.WorkspaceMember;

public class LeaveWorkspaceService implements LeaveWorkspaceUseCase {

    private final WorkspaceAccess access;
    private final WorkspaceRepositoryPort workspaceRepository;
    private final RealtimePublisherPort publisher;

    public LeaveWorkspaceService(WorkspaceAccess access, WorkspaceRepositoryPort workspaceRepository, RealtimePublisherPort publisher) {
        this.access = access;
        this.workspaceRepository = workspaceRepository;
        this.publisher = publisher;
    }

    @Override
    public void execute(LeaveWorkspaceCommand command) {
        Workspace workspace = access.member(command.userId(), command.workspaceId());
        WorkspaceMember left = workspace.leave(command.userId());

        MemberDeparture.record(workspaceRepository, publisher, workspace.getId(), left.getUserId(), command.userId());
    }
}
