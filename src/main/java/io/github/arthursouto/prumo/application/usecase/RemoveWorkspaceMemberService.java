package io.github.arthursouto.prumo.application.usecase;

import io.github.arthursouto.prumo.application.port.in.RemoveWorkspaceMemberUseCase;
import io.github.arthursouto.prumo.application.port.in.command.RemoveWorkspaceMemberCommand;
import io.github.arthursouto.prumo.application.port.out.RealtimePublisherPort;
import io.github.arthursouto.prumo.application.port.out.WorkspaceRepositoryPort;
import io.github.arthursouto.prumo.domain.model.workspace.Workspace;
import io.github.arthursouto.prumo.domain.model.workspace.WorkspaceMember;

public class RemoveWorkspaceMemberService implements RemoveWorkspaceMemberUseCase {

    private final WorkspaceAccess access;
    private final WorkspaceRepositoryPort workspaceRepository;
    private final RealtimePublisherPort publisher;

    public RemoveWorkspaceMemberService(WorkspaceAccess access, WorkspaceRepositoryPort workspaceRepository, RealtimePublisherPort publisher) {
        this.access = access;
        this.workspaceRepository = workspaceRepository;
        this.publisher = publisher;
    }

    @Override
    public void execute(RemoveWorkspaceMemberCommand command) {
        Workspace workspace = access.member(command.userId(), command.workspaceId());
        WorkspaceMember removed = workspace.removeMember(command.userId(), command.memberId());

        MemberDeparture.record(workspaceRepository, publisher, workspace.getId(), removed.getUserId(), command.userId());
    }
}
