package io.github.arthursouto.prumo.application.usecase;

import io.github.arthursouto.prumo.application.exceptions.InviteRejection;
import io.github.arthursouto.prumo.application.exceptions.InviteUnavailableException;
import io.github.arthursouto.prumo.application.port.in.AcceptInviteUseCase;
import io.github.arthursouto.prumo.application.port.in.command.AcceptInviteCommand;
import io.github.arthursouto.prumo.application.port.in.result.AcceptedInvite;
import io.github.arthursouto.prumo.application.port.out.UserRepositoryPort;
import io.github.arthursouto.prumo.application.port.out.WorkspaceInviteRepositoryPort;
import io.github.arthursouto.prumo.application.port.out.WorkspaceRepositoryPort;
import io.github.arthursouto.prumo.domain.model.user.User;
import io.github.arthursouto.prumo.domain.model.workspace.InviteState;
import io.github.arthursouto.prumo.domain.model.workspace.Workspace;
import io.github.arthursouto.prumo.domain.model.workspace.WorkspaceInvite;
import io.github.arthursouto.prumo.domain.model.workspace.WorkspaceMember;

import java.time.Clock;
import java.time.Instant;

public class AcceptInviteService implements AcceptInviteUseCase {

    private final InviteTokens tokens;
    private final WorkspaceInviteRepositoryPort inviteRepository;
    private final WorkspaceRepositoryPort workspaceRepository;
    private final UserRepositoryPort userRepository;
    private final Clock clock;

    public AcceptInviteService(InviteTokens tokens,
                               WorkspaceInviteRepositoryPort inviteRepository,
                               WorkspaceRepositoryPort workspaceRepository,
                               UserRepositoryPort userRepository,
                               Clock clock) {
        this.tokens = tokens;
        this.inviteRepository = inviteRepository;
        this.workspaceRepository = workspaceRepository;
        this.userRepository = userRepository;
        this.clock = clock;
    }

    @Override
    public AcceptedInvite execute(AcceptInviteCommand command) {
        WorkspaceInvite invite = tokens.find(command.token());
        Instant now = clock.instant();

        requirePending(invite.stateAt(now));

        User user = userRepository.findById(command.userId()).orElseThrow(InviteTokens::notFound);

        if (!invite.admits(user.getEmail())) {
            throw new InviteUnavailableException(InviteRejection.EMAIL_MISMATCH, "The invite is for another e-mail");
        }

        Workspace workspace = workspaceRepository.findById(invite.getWorkspaceId()).orElseThrow(InviteTokens::notFound);

        if (workspace.hasMember(user.getId())) {
            return new AcceptedInvite(workspace.getId(), workspace.roleOf(user.getId()).orElseThrow(), true);
        }

        invite.accept(user.getId(), user.getEmail(), now);
        WorkspaceMember member = workspace.addMember(user.getId(), invite.getRole(), now);

        if (!inviteRepository.accept(invite, member)) {
            requirePending(tokens.find(command.token()).stateAt(now));
            throw unavailable(InviteRejection.ALREADY_USED);
        }

        return new AcceptedInvite(workspace.getId(), invite.getRole(), false);
    }

    private static void requirePending(InviteState state) {
        switch (state) {
            case PENDING -> {
            }
            case ACCEPTED -> throw unavailable(InviteRejection.ALREADY_USED);
            case REVOKED -> throw unavailable(InviteRejection.REVOKED);
            case EXPIRED -> throw unavailable(InviteRejection.EXPIRED);
        }
    }

    private static InviteUnavailableException unavailable(InviteRejection reason) {
        return new InviteUnavailableException(reason, switch (reason) {
            case ALREADY_USED -> "The invite was already used";
            case REVOKED -> "The invite was revoked";
            case EXPIRED -> "The invite has expired";
            case EMAIL_MISMATCH -> "The invite is for another e-mail";
        });
    }
}
