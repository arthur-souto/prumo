package io.github.arthursouto.prumo.application.usecase;

import io.github.arthursouto.prumo.application.port.in.RevokeInviteUseCase;
import io.github.arthursouto.prumo.application.port.in.command.RevokeInviteCommand;
import io.github.arthursouto.prumo.application.port.out.WorkspaceInviteRepositoryPort;
import io.github.arthursouto.prumo.domain.exceptions.ConflictException;
import io.github.arthursouto.prumo.domain.model.workspace.WorkspaceInvite;

import java.time.Clock;

public class RevokeInviteService implements RevokeInviteUseCase {

    private final InviteAccess invites;
    private final WorkspaceInviteRepositoryPort inviteRepository;
    private final Clock clock;

    public RevokeInviteService(InviteAccess invites, WorkspaceInviteRepositoryPort inviteRepository, Clock clock) {
        this.invites = invites;
        this.inviteRepository = inviteRepository;
        this.clock = clock;
    }

    @Override
    public void execute(RevokeInviteCommand command) {
        WorkspaceInvite invite = invites.managed(command.userId(), command.workspaceId(), command.inviteId());

        invite.revoke(clock.instant());

        if (!inviteRepository.revoke(invite)) {
            throw new ConflictException("The invite was accepted or revoked in the meantime");
        }
    }
}
