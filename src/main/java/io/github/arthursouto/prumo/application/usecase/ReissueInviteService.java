package io.github.arthursouto.prumo.application.usecase;

import io.github.arthursouto.prumo.application.port.in.ReissueInviteUseCase;
import io.github.arthursouto.prumo.application.port.in.command.ReissueInviteCommand;
import io.github.arthursouto.prumo.application.port.in.result.IssuedInvite;
import io.github.arthursouto.prumo.application.port.out.InviteTokenCodecPort;
import io.github.arthursouto.prumo.application.port.out.WorkspaceInviteRepositoryPort;
import io.github.arthursouto.prumo.domain.exceptions.ConflictException;
import io.github.arthursouto.prumo.domain.model.workspace.WorkspaceInvite;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

public class ReissueInviteService implements ReissueInviteUseCase {

    private final InviteAccess invites;
    private final WorkspaceInviteRepositoryPort inviteRepository;
    private final InviteTokenCodecPort tokenCodec;
    private final InviteViews views;
    private final Clock clock;
    private final Duration ttl;

    public ReissueInviteService(InviteAccess invites,
                                WorkspaceInviteRepositoryPort inviteRepository,
                                InviteTokenCodecPort tokenCodec,
                                InviteViews views,
                                Clock clock,
                                Duration ttl) {
        this.invites = invites;
        this.inviteRepository = inviteRepository;
        this.tokenCodec = tokenCodec;
        this.views = views;
        this.clock = clock;
        this.ttl = ttl;
    }

    @Override
    public IssuedInvite execute(ReissueInviteCommand command) {
        WorkspaceInvite invite = invites.managed(command.userId(), command.workspaceId(), command.inviteId());
        Instant now = clock.instant();
        String token = tokenCodec.generate();

        invite.reissue(tokenCodec.hash(token), now.plus(ttl));

        if (!inviteRepository.reissue(invite)) {
            throw new ConflictException("The invite was accepted or revoked in the meantime");
        }

        return new IssuedInvite(views.view(invite, now), token);
    }
}
