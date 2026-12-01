package io.github.arthursouto.prumo.application.usecase;

import io.github.arthursouto.prumo.application.port.in.GetInviteByTokenUseCase;
import io.github.arthursouto.prumo.application.port.in.command.GetInviteByTokenQuery;
import io.github.arthursouto.prumo.application.port.in.result.InvitePreview;
import io.github.arthursouto.prumo.application.port.out.WorkspaceRepositoryPort;
import io.github.arthursouto.prumo.domain.model.workspace.Workspace;
import io.github.arthursouto.prumo.domain.model.workspace.WorkspaceInvite;

import java.time.Clock;

public class GetInviteByTokenService implements GetInviteByTokenUseCase {

    private final InviteTokens tokens;
    private final WorkspaceRepositoryPort workspaceRepository;
    private final InviteViews views;
    private final Clock clock;

    public GetInviteByTokenService(InviteTokens tokens, WorkspaceRepositoryPort workspaceRepository, InviteViews views, Clock clock) {
        this.tokens = tokens;
        this.workspaceRepository = workspaceRepository;
        this.views = views;
        this.clock = clock;
    }

    @Override
    public InvitePreview execute(GetInviteByTokenQuery query) {
        WorkspaceInvite invite = tokens.find(query.token());
        Workspace workspace = workspaceRepository.findById(invite.getWorkspaceId()).orElseThrow(InviteTokens::notFound);

        return new InvitePreview(workspace.getName(), invite.getRole(), views.nameOf(invite.getInvitedBy()).orElse(null),
                invite.stateAt(clock.instant()), invite.getExpiresAt());
    }
}
