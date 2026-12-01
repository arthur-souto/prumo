package io.github.arthursouto.prumo.application.usecase;

import io.github.arthursouto.prumo.application.port.in.RemoveWorkspaceMemberUseCase;
import io.github.arthursouto.prumo.application.port.in.command.RemoveWorkspaceMemberCommand;
import io.github.arthursouto.prumo.application.port.out.WorkspaceRepositoryPort;
import io.github.arthursouto.prumo.domain.model.workspace.Workspace;
import io.github.arthursouto.prumo.domain.model.workspace.WorkspaceMember;

public class RemoveWorkspaceMemberService implements RemoveWorkspaceMemberUseCase {

    private final WorkspaceAccess access;
    private final WorkspaceRepositoryPort workspaceRepository;
    private final Presences presences;

    public RemoveWorkspaceMemberService(WorkspaceAccess access, WorkspaceRepositoryPort workspaceRepository, Presences presences) {
        this.access = access;
        this.workspaceRepository = workspaceRepository;
        this.presences = presences;
    }

    @Override
    public void execute(RemoveWorkspaceMemberCommand command) {
        Workspace workspace = access.member(command.userId(), command.workspaceId());
        WorkspaceMember removed = workspace.removeMember(command.userId(), command.memberId());

        MemberDeparture.record(workspaceRepository, presences, workspace.getId(), removed.getUserId(), command.userId());
    }
}
