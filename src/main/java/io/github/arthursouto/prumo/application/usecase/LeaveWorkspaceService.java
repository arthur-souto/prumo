package io.github.arthursouto.prumo.application.usecase;

import io.github.arthursouto.prumo.application.port.in.LeaveWorkspaceUseCase;
import io.github.arthursouto.prumo.application.port.in.command.LeaveWorkspaceCommand;
import io.github.arthursouto.prumo.application.port.out.WorkspaceRepositoryPort;
import io.github.arthursouto.prumo.domain.model.workspace.Workspace;
import io.github.arthursouto.prumo.domain.model.workspace.WorkspaceMember;

public class LeaveWorkspaceService implements LeaveWorkspaceUseCase {

    private final WorkspaceAccess access;
    private final WorkspaceRepositoryPort workspaceRepository;
    private final Presences presences;
    private final WorkspaceEvents events;

    public LeaveWorkspaceService(WorkspaceAccess access, WorkspaceRepositoryPort workspaceRepository, Presences presences, WorkspaceEvents events) {
        this.access = access;
        this.workspaceRepository = workspaceRepository;
        this.presences = presences;
        this.events = events;
    }

    @Override
    public void execute(LeaveWorkspaceCommand command) {
        access.requireWritable();

        Workspace workspace = access.member(command.userId(), command.workspaceId());
        WorkspaceMember left = workspace.leave(command.userId());

        MemberDeparture.record(workspaceRepository, presences, events, workspace.getId(), left.getUserId(), command.userId());
    }
}
