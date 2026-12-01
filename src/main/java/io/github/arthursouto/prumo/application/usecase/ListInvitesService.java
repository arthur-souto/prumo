package io.github.arthursouto.prumo.application.usecase;

import io.github.arthursouto.prumo.application.port.in.ListInvitesUseCase;
import io.github.arthursouto.prumo.application.port.in.command.ListInvitesQuery;
import io.github.arthursouto.prumo.application.port.in.result.InviteView;
import io.github.arthursouto.prumo.application.port.out.WorkspaceInviteRepositoryPort;
import io.github.arthursouto.prumo.domain.model.workspace.Permission;

import java.time.Clock;
import java.util.List;

public class ListInvitesService implements ListInvitesUseCase {

    private final WorkspaceAccess access;
    private final WorkspaceInviteRepositoryPort inviteRepository;
    private final InviteViews views;
    private final Clock clock;

    public ListInvitesService(WorkspaceAccess access, WorkspaceInviteRepositoryPort inviteRepository, InviteViews views, Clock clock) {
        this.access = access;
        this.inviteRepository = inviteRepository;
        this.views = views;
        this.clock = clock;
    }

    @Override
    public List<InviteView> execute(ListInvitesQuery query) {
        access.require(query.userId(), query.workspaceId(), Permission.MANAGE_MEMBERS);

        return views.views(inviteRepository.findOpenByWorkspaceId(query.workspaceId()), clock.instant());
    }
}
