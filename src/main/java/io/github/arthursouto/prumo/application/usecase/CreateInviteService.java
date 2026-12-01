package io.github.arthursouto.prumo.application.usecase;

import io.github.arthursouto.prumo.application.port.in.CreateInviteUseCase;
import io.github.arthursouto.prumo.application.port.in.command.CreateInviteCommand;
import io.github.arthursouto.prumo.application.port.in.result.IssuedInvite;
import io.github.arthursouto.prumo.application.port.out.InviteTokenCodecPort;
import io.github.arthursouto.prumo.application.port.out.UserRepositoryPort;
import io.github.arthursouto.prumo.application.port.out.WorkspaceInviteRepositoryPort;
import io.github.arthursouto.prumo.domain.exceptions.ConflictException;
import io.github.arthursouto.prumo.domain.model.workspace.Permission;
import io.github.arthursouto.prumo.domain.model.workspace.Workspace;
import io.github.arthursouto.prumo.domain.model.workspace.WorkspaceInvite;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;

public class CreateInviteService implements CreateInviteUseCase {

    private final WorkspaceAccess access;
    private final WorkspaceInviteRepositoryPort inviteRepository;
    private final UserRepositoryPort userRepository;
    private final InviteTokenCodecPort tokenCodec;
    private final InviteViews views;
    private final Clock clock;
    private final Duration ttl;

    public CreateInviteService(WorkspaceAccess access,
                               WorkspaceInviteRepositoryPort inviteRepository,
                               UserRepositoryPort userRepository,
                               InviteTokenCodecPort tokenCodec,
                               InviteViews views,
                               Clock clock,
                               Duration ttl) {
        this.access = access;
        this.inviteRepository = inviteRepository;
        this.userRepository = userRepository;
        this.tokenCodec = tokenCodec;
        this.views = views;
        this.clock = clock;
        this.ttl = ttl;
    }

    @Override
    public IssuedInvite execute(CreateInviteCommand command) {
        Workspace workspace = access.require(command.userId(), command.workspaceId(), Permission.MANAGE_MEMBERS);
        String email = normalize(command.email());

        if (email != null) {
            boolean member = userRepository.findByEmail(email).filter(user -> workspace.hasMember(user.getId())).isPresent();

            if (member) {
                throw new ConflictException("This e-mail already belongs to a member of the workspace");
            }
            if (inviteRepository.existsOpenForEmail(workspace.getId(), email)) {
                throw new ConflictException("This e-mail already has an open invite in the workspace");
            }
        }

        Instant now = clock.instant();
        String token = tokenCodec.generate();
        WorkspaceInvite invite = WorkspaceInvite.issue(workspace.getId(), email, command.role(), tokenCodec.hash(token),
                command.userId(), now, now.plus(ttl));

        return new IssuedInvite(views.view(inviteRepository.save(invite), now), token);
    }

    static String normalize(String email) {
        return email == null || email.isBlank() ? null : email.strip().toLowerCase(Locale.ROOT);
    }
}
